import { useCallback, useEffect, useId, useRef, useState } from 'react'
import {
  AlertCircle,
  ArrowDown,
  ArrowUp,
  Film,
  ImagePlus,
  Loader2,
  RefreshCw,
  Trash2,
  UploadCloud,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { mediaApi } from '@/features/media/api/mediaApi'
import {
  formatMediaFileSize,
  mapMediaUploadErrorMessage,
  validateMediaFile,
} from '@/features/media/utils/mediaValidation'
import { cn } from '@/lib/utils'

const MAX_MEDIA_ITEMS = 5
const MAX_VIDEO_ITEMS = 1
const SOCIAL_MEDIA_ACCEPT = 'image/jpeg,image/png,image/webp,video/mp4,video/webm'

function createLocalId() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `social-media-${Date.now()}-${Math.random().toString(36).slice(2, 9)}`
}

export function SocialPostMediaField({
  items,
  onItemsChange,
  onUserMutate,
  disabled = false,
}) {
  const inputId = useId()
  const inputRef = useRef(null)
  const itemsRef = useRef(items)
  const inFlightIdsRef = useRef(new Set())
  const objectUrlsRef = useRef(new Set())
  const [validationError, setValidationError] = useState(null)
  const [isDragging, setIsDragging] = useState(false)

  useEffect(() => {
    itemsRef.current = items
  }, [items])

  useEffect(() => {
    const urls = objectUrlsRef.current
    return () => {
      for (const url of urls) {
        URL.revokeObjectURL(url)
      }
      urls.clear()
    }
  }, [])

  const applyItemsUpdate = useCallback(
    (updater) => {
      const next = typeof updater === 'function' ? updater(itemsRef.current) : updater
      itemsRef.current = next
      onItemsChange(next)
    },
    [onItemsChange],
  )

  const executeUpload = useCallback(
    async (localId, file) => {
      if (inFlightIdsRef.current.has(localId)) return
      inFlightIdsRef.current.add(localId)

      applyItemsUpdate((prev) =>
        prev.map((entry) =>
          entry.localId === localId
            ? { ...entry, status: 'uploading', progress: 0, error: null }
            : entry,
        ),
      )

      try {
        const res = await mediaApi.uploadMedia(file, 'SOCIAL_POST', {
          onUploadProgress: (event) => {
            if (!event?.total) return
            const percent = Math.min(
              100,
              Math.max(0, Math.round((event.loaded * 100) / event.total)),
            )
            applyItemsUpdate((prev) =>
              prev.map((entry) =>
                entry.localId === localId && entry.status === 'uploading'
                  ? { ...entry, progress: percent }
                  : entry,
              ),
            )
          },
        })

        const payload = res?.data
        if (!payload?.mediaId) {
          throw {
            status: 500,
            errorCode: 'INVALID_UPLOAD_RESPONSE',
            message: 'Phản hồi từ máy chủ không chứa mã media hợp lệ.',
          }
        }

        applyItemsUpdate((prev) =>
          prev.map((entry) =>
            entry.localId === localId
              ? {
                  ...entry,
                  mediaId: payload.mediaId,
                  mediaType: payload.mediaType || entry.mediaType,
                  mimeType: payload.mimeType || entry.mimeType,
                  url: payload.publicUrl || entry.url,
                  status: 'uploaded',
                  progress: 100,
                  error: null,
                }
              : entry,
          ),
        )
        onUserMutate?.()
      } catch (err) {
        const message = mapMediaUploadErrorMessage(err)
        applyItemsUpdate((prev) =>
          prev.map((entry) =>
            entry.localId === localId
              ? { ...entry, status: 'error', progress: 0, error: message }
              : entry,
          ),
        )
      } finally {
        inFlightIdsRef.current.delete(localId)
      }
    },
    [applyItemsUpdate, onUserMutate],
  )

  const handleFilesSelected = useCallback(
    async (fileList) => {
      if (disabled) return
      const files = Array.from(fileList || [])
      if (files.length === 0) return

      setValidationError(null)
      const current = itemsRef.current
      let totalCount = current.length
      let videoCount = current.filter((item) => item.mediaType === 'VIDEO').length

      const errors = []
      const queued = []

      for (const file of files) {
        if (totalCount >= MAX_MEDIA_ITEMS) {
          errors.push(`Mỗi bài viết chỉ được đính kèm tối đa ${MAX_MEDIA_ITEMS} media.`)
          break
        }

        const check = validateMediaFile(file, 'SOCIAL_POST')
        if (!check.valid) {
          errors.push(`${file.name}: ${check.message}`)
          continue
        }

        if (check.mediaType === 'VIDEO') {
          if (videoCount >= MAX_VIDEO_ITEMS) {
            errors.push(`${file.name}: Mỗi bài viết chỉ được đính kèm tối đa 1 video.`)
            continue
          }
          videoCount += 1
        }

        totalCount += 1
        const previewUrl = URL.createObjectURL(file)
        objectUrlsRef.current.add(previewUrl)

        queued.push({
          localId: createLocalId(),
          mediaId: null,
          mediaType: check.mediaType,
          mimeType: file.type || null,
          url: previewUrl,
          filename: file.name || 'media',
          sizeBytes: file.size || 0,
          status: 'uploading',
          progress: 0,
          error: null,
          file,
          isObjectUrl: true,
        })
      }

      if (errors.length > 0) {
        setValidationError(errors.join(' '))
      }

      if (queued.length === 0) return

      applyItemsUpdate((prev) => [...prev, ...queued])
      onUserMutate?.()

      for (const item of queued) {
        await executeUpload(item.localId, item.file)
      }
    },
    [applyItemsUpdate, disabled, executeUpload, onUserMutate],
  )

  const handleInputChange = (event) => {
    handleFilesSelected(event.target.files)
    event.target.value = ''
  }

  const handleDrop = (event) => {
    event.preventDefault()
    setIsDragging(false)
    if (disabled) return
    handleFilesSelected(event.dataTransfer?.files)
  }

  const handleRemove = (localId) => {
    if (disabled || inFlightIdsRef.current.has(localId)) return
    const target = itemsRef.current.find((entry) => entry.localId === localId)
    if (target?.isObjectUrl && target.url) {
      URL.revokeObjectURL(target.url)
      objectUrlsRef.current.delete(target.url)
    }
    setValidationError(null)
    applyItemsUpdate((prev) => prev.filter((entry) => entry.localId !== localId))
    onUserMutate?.()
  }

  const handleMove = (index, direction) => {
    if (disabled) return
    const targetIndex = index + direction
    if (targetIndex < 0 || targetIndex >= items.length) return
    const next = [...items]
    const [moved] = next.splice(index, 1)
    next.splice(targetIndex, 0, moved)
    applyItemsUpdate(next)
    onUserMutate?.()
  }

  const handleRetry = (item) => {
    if (disabled || !item.file || item.status !== 'error') return
    setValidationError(null)
    executeUpload(item.localId, item.file)
  }

  const remainingSlots = Math.max(0, MAX_MEDIA_ITEMS - items.length)
  const hasVideo = items.some((entry) => entry.mediaType === 'VIDEO')

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <label
            htmlFor={inputId}
            className="text-sm font-semibold text-foreground"
          >
            Ảnh &amp; Video đính kèm
          </label>
          <p className="text-xs text-muted-foreground">
            Tối đa 5 media (tối đa 5 ảnh JPG/PNG/WebP ≤ 5MB, tối đa 1 video MP4/WebM ≤ 50MB).
          </p>
        </div>
        <Badge variant="outline" className="tabular-nums">
          {items.length}/{MAX_MEDIA_ITEMS} media
        </Badge>
      </div>

      <div
        onDragOver={(event) => {
          event.preventDefault()
          if (!disabled && remainingSlots > 0) setIsDragging(true)
        }}
        onDragLeave={() => setIsDragging(false)}
        onDrop={handleDrop}
        className={cn(
          'flex flex-col items-center justify-center rounded-xl border-2 border-dashed px-4 py-6 text-center transition-colors',
          isDragging
            ? 'border-primary bg-primary/5'
            : 'border-border/80 bg-muted/20 hover:border-primary/50',
          (disabled || remainingSlots === 0) && 'cursor-not-allowed opacity-60',
        )}
      >
        <input
          ref={inputRef}
          id={inputId}
          type="file"
          multiple
          accept={SOCIAL_MEDIA_ACCEPT}
          disabled={disabled || remainingSlots === 0}
          onChange={handleInputChange}
          className="sr-only"
        />
        <UploadCloud className="size-8 text-primary" aria-hidden="true" />
        <p className="mt-2 text-sm font-medium text-foreground">
          {remainingSlots === 0
            ? 'Đã đạt giới hạn 5 media cho bài viết'
            : 'Kéo thả ảnh hoặc video vào đây, hoặc chọn từ thiết bị'}
        </p>
        <p className="mt-1 text-xs text-muted-foreground">
          {hasVideo
            ? 'Đã có 1 video — bạn có thể thêm ảnh nếu còn slot trống.'
            : 'Hỗ trợ chọn nhiều tệp cùng lúc.'}
        </p>
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={disabled || remainingSlots === 0}
          onClick={() => inputRef.current?.click()}
          className="mt-3 cursor-pointer"
        >
          <ImagePlus className="size-4" aria-hidden="true" />
          Chọn ảnh / video
        </Button>
      </div>

      {validationError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription>{validationError}</AlertDescription>
        </Alert>
      )}

      {items.length > 0 && (
        <ul
          className={cn(
            'grid gap-3',
            items.length === 1 ? 'grid-cols-1' : 'grid-cols-1 sm:grid-cols-2',
          )}
        >
          {items.map((item, index) => {
            const isUploading = item.status === 'uploading'
            const isError = item.status === 'error'
            const isSingleImage = items.length === 1 && item.mediaType !== 'VIDEO'
            return (
              <li
                key={item.localId}
                className={cn(
                  'flex flex-col overflow-hidden rounded-xl border bg-card shadow-xs',
                  isError ? 'border-destructive/60' : 'border-border',
                )}
              >
                <div
                  className={cn(
                    'relative w-full overflow-hidden',
                    item.mediaType === 'VIDEO'
                      ? 'aspect-video bg-black'
                      : isSingleImage
                        ? 'flex min-h-[200px] max-h-[420px] items-center justify-center bg-muted/60'
                        : 'flex h-52 items-center justify-center bg-muted/60',
                  )}
                >
                  {item.mediaType === 'VIDEO' ? (
                    <video
                      src={item.url}
                      controls
                      preload="metadata"
                      className="h-full w-full object-contain"
                    />
                  ) : (
                    <img
                      src={item.url}
                      alt={item.filename}
                      className={cn(
                        'w-full object-contain',
                        isSingleImage ? 'max-h-[420px]' : 'h-full',
                      )}
                    />
                  )}

                  <div className="pointer-events-none absolute top-2 left-2 flex items-center gap-1.5">
                    <Badge variant="secondary" className="bg-background/85 text-foreground backdrop-blur-xs">
                      #{index + 1}
                    </Badge>
                    {item.mediaType === 'VIDEO' && (
                      <Badge variant="secondary" className="bg-background/85 text-foreground backdrop-blur-xs">
                        <Film className="mr-1 size-3" aria-hidden="true" />
                        Video
                      </Badge>
                    )}
                  </div>

                  {isUploading && (
                    <div className="absolute inset-0 flex flex-col items-center justify-center bg-background/75 px-4 text-center backdrop-blur-xs">
                      <Loader2 className="size-5 animate-spin text-primary" aria-hidden="true" />
                      <p className="mt-1.5 text-xs font-medium text-foreground tabular-nums">
                        Đang tải lên... {item.progress}%
                      </p>
                      <div className="mt-2 h-1.5 w-full max-w-[160px] overflow-hidden rounded-full bg-muted">
                        <div
                          className="h-full bg-primary transition-[width] duration-150"
                          style={{ width: `${item.progress}%` }}
                        />
                      </div>
                    </div>
                  )}
                </div>

                <div className="flex items-center justify-between gap-2 p-2.5">
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-xs font-medium text-foreground">
                      {item.filename}
                    </p>
                    <p className="text-[11px] text-muted-foreground">
                      {item.status === 'existing'
                        ? 'Đã lưu trên bài viết'
                        : item.status === 'uploaded'
                          ? `Đã tải lên${item.sizeBytes ? ` · ${formatMediaFileSize(item.sizeBytes)}` : ''}`
                          : item.status === 'uploading'
                            ? 'Đang tải lên...'
                            : 'Tải lên thất bại'}
                    </p>
                  </div>

                  <div className="flex shrink-0 items-center gap-1">
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon-xs"
                      disabled={disabled || index === 0}
                      onClick={() => handleMove(index, -1)}
                      aria-label={`Di chuyển media ${index + 1} lên trước`}
                      title="Đưa lên trước"
                      className="cursor-pointer"
                    >
                      <ArrowUp className="size-3.5" aria-hidden="true" />
                    </Button>
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon-xs"
                      disabled={disabled || index === items.length - 1}
                      onClick={() => handleMove(index, 1)}
                      aria-label={`Di chuyển media ${index + 1} xuống sau`}
                      title="Đưa xuống sau"
                      className="cursor-pointer"
                    >
                      <ArrowDown className="size-3.5" aria-hidden="true" />
                    </Button>
                    {isError && (
                      <Button
                        type="button"
                        variant="outline"
                        size="icon-xs"
                        disabled={disabled}
                        onClick={() => handleRetry(item)}
                        aria-label="Thử tải lên lại"
                        title="Thử lại"
                        className="cursor-pointer"
                      >
                        <RefreshCw className="size-3.5" aria-hidden="true" />
                      </Button>
                    )}
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon-xs"
                      disabled={disabled || isUploading}
                      onClick={() => handleRemove(item.localId)}
                      aria-label={`Gỡ media ${index + 1} khỏi bài viết`}
                      title="Gỡ khỏi bài viết"
                      className="cursor-pointer text-muted-foreground hover:text-destructive"
                    >
                      <Trash2 className="size-3.5" aria-hidden="true" />
                    </Button>
                  </div>
                </div>

                {isError && item.error && (
                  <p className="border-t border-destructive/30 bg-destructive/5 px-2.5 py-1.5 text-[11px] text-destructive">
                    {item.error}
                  </p>
                )}
              </li>
            )
          })}
        </ul>
      )}
    </div>
  )
}
