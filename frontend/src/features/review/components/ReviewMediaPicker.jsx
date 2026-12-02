import { useCallback, useEffect, useId, useRef, useState } from 'react'
import {
  AlertCircle,
  Film,
  Loader2,
  RefreshCw,
  Upload,
  X,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { mediaApi } from '@/features/media/api/mediaApi'
import {
  formatMediaFileSize,
  getDefaultAcceptForPurpose,
  mapMediaUploadErrorMessage,
  validateMediaFile,
} from '@/features/media/utils/mediaValidation'

const MAX_IMAGES = 5
const MAX_VIDEOS = 1

function createEntryId() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return `rev-media-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`
}

function mapInitialMedia(initialMedia = []) {
  if (!Array.isArray(initialMedia)) return []
  return initialMedia
    .filter((m) => m?.mediaId != null)
    .map((m) => ({
      id: `existing-${m.mediaId}`,
      mediaId: m.mediaId,
      mediaType: m.mediaType || 'IMAGE',
      previewUrl: m.url || '',
      originalFilename: m.originalFilename || `media-${m.mediaId}`,
      sizeBytes: m.sizeBytes ?? null,
      status: 'success',
      progress: 100,
      error: null,
      file: null,
      isObjectUrl: false,
    }))
}

export function ReviewMediaPicker({
  purpose = 'PRODUCT_REVIEW',
  initialMedia = [],
  disabled = false,
  onChange,
}) {
  const inputId = useId()
  const fileInputRef = useRef(null)
  const [entries, setEntries] = useState(() => mapInitialMedia(initialMedia))
  const [limitError, setLimitError] = useState(null)
  const entriesRef = useRef(entries)

  useEffect(() => {
    entriesRef.current = entries
  }, [entries])

  // Cleanup any created object URLs on unmount
  useEffect(() => {
    return () => {
      for (const item of entriesRef.current) {
        if (item.isObjectUrl && item.previewUrl) {
          URL.revokeObjectURL(item.previewUrl)
        }
      }
    }
  }, [])

  useEffect(() => {
    const mediaIds = entries
      .filter((e) => e.status === 'success' && e.mediaId != null)
      .map((e) => e.mediaId)
    const isUploading = entries.some((e) => e.status === 'uploading')
    const hasErrors = entries.some((e) => e.status === 'error')
    onChange?.({ mediaIds, isUploading, hasErrors })
  }, [entries, onChange])

  const uploadSingleEntry = useCallback(
    async (entryId, file) => {
      setEntries((prev) =>
        prev.map((e) =>
          e.id === entryId ? { ...e, status: 'uploading', progress: 0, error: null } : e,
        ),
      )
      try {
        const res = await mediaApi.uploadMedia(file, purpose, {
          onUploadProgress: (event) => {
            if (!event?.total) return
            const pct = Math.min(100, Math.max(0, Math.round((event.loaded * 100) / event.total)))
            setEntries((prev) =>
              prev.map((e) =>
                e.id === entryId && e.status === 'uploading' ? { ...e, progress: pct } : e,
              ),
            )
          },
        })
        const payload = res?.data
        if (!payload?.mediaId) {
          throw { message: 'Máy chủ không trả về mã phương tiện hợp lệ.' }
        }
        setEntries((prev) =>
          prev.map((e) =>
            e.id === entryId
              ? {
                  ...e,
                  mediaId: payload.mediaId,
                  mediaType: payload.mediaType || e.mediaType,
                  status: 'success',
                  progress: 100,
                  error: null,
                }
              : e,
          ),
        )
      } catch (err) {
        const message = mapMediaUploadErrorMessage(err)
        setEntries((prev) =>
          prev.map((e) =>
            e.id === entryId ? { ...e, status: 'error', progress: 0, error: message } : e,
          ),
        )
      }
    },
    [purpose],
  )

  const handleFilesSelected = async (fileList) => {
    setLimitError(null)
    const files = Array.from(fileList || [])
    if (files.length === 0) return

    let currentImages = entries.filter(
      (e) => e.status !== 'error' && e.mediaType === 'IMAGE',
    ).length
    let currentVideos = entries.filter(
      (e) => e.status !== 'error' && e.mediaType === 'VIDEO',
    ).length

    const accepted = []
    for (const file of files) {
      const check = validateMediaFile(file, purpose)
      if (!check.valid) {
        setLimitError(check.message)
        continue
      }
      if (check.mediaType === 'IMAGE') {
        if (currentImages >= MAX_IMAGES) {
          setLimitError(`Chỉ được đính kèm tối đa ${MAX_IMAGES} hình ảnh.`)
          continue
        }
        currentImages += 1
      } else if (check.mediaType === 'VIDEO') {
        if (currentVideos >= MAX_VIDEOS) {
          setLimitError(`Chỉ được đính kèm tối đa ${MAX_VIDEOS} video.`)
          continue
        }
        currentVideos += 1
      }

      const previewUrl = URL.createObjectURL(file)
      accepted.push({
        id: createEntryId(),
        mediaId: null,
        mediaType: check.mediaType,
        previewUrl,
        originalFilename: file.name,
        sizeBytes: file.size,
        status: 'uploading',
        progress: 0,
        error: null,
        file,
        isObjectUrl: true,
      })
    }

    if (accepted.length === 0) return

    setEntries((prev) => [...prev, ...accepted])
    await Promise.all(accepted.map((entry) => uploadSingleEntry(entry.id, entry.file)))
  }

  const handleRemove = (entryId) => {
    setLimitError(null)
    setEntries((prev) => {
      const target = prev.find((e) => e.id === entryId)
      if (target?.isObjectUrl && target.previewUrl) {
        URL.revokeObjectURL(target.previewUrl)
      }
      return prev.filter((e) => e.id !== entryId)
    })
  }

  const imageCount = entries.filter((e) => e.mediaType === 'IMAGE').length
  const videoCount = entries.filter((e) => e.mediaType === 'VIDEO').length
  const atTotalLimit = imageCount >= MAX_IMAGES && videoCount >= MAX_VIDEOS

  return (
    <div className="space-y-2.5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <label htmlFor={inputId} className="text-sm font-medium text-foreground">
          Hình ảnh / Video đính kèm (tùy chọn)
        </label>
        <span className="text-xs text-muted-foreground tabular-nums">
          Ảnh {imageCount}/{MAX_IMAGES} · Video {videoCount}/{MAX_VIDEOS}
        </span>
      </div>

      <input
        id={inputId}
        ref={fileInputRef}
        type="file"
        multiple
        accept={getDefaultAcceptForPurpose(purpose)}
        className="sr-only"
        disabled={disabled || atTotalLimit}
        onChange={async (e) => {
          await handleFilesSelected(e.target.files)
          e.target.value = ''
        }}
      />

      <Button
        type="button"
        variant="outline"
        className="min-h-11 w-full justify-center gap-2 border-dashed"
        disabled={disabled || atTotalLimit}
        onClick={() => fileInputRef.current?.click()}
      >
        <Upload className="size-4" aria-hidden="true" />
        <span>Chọn ảnh (JPG/PNG/WebP ≤ 5MB) hoặc video (MP4/WebM ≤ 50MB)</span>
      </Button>

      {limitError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="text-xs">{limitError}</AlertDescription>
        </Alert>
      )}

      {entries.length > 0 && (
        <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3">
          {entries.map((entry) => (
            <div
              key={entry.id}
              className="relative flex flex-col overflow-hidden rounded-lg border border-border bg-muted/30"
            >
              <div className="relative aspect-square w-full overflow-hidden bg-muted">
                {entry.mediaType === 'VIDEO' ? (
                  entry.previewUrl ? (
                    <video
                      src={entry.previewUrl}
                      preload="metadata"
                      muted
                      playsInline
                      className="h-full w-full object-cover"
                    />
                  ) : (
                    <div className="flex h-full w-full items-center justify-center text-muted-foreground">
                      <Film className="size-6" aria-hidden="true" />
                    </div>
                  )
                ) : (
                  <img
                    src={entry.previewUrl}
                    alt={entry.originalFilename}
                    className="h-full w-full object-cover"
                  />
                )}

                {entry.status === 'uploading' && (
                  <div className="absolute inset-0 flex flex-col items-center justify-center gap-1 bg-foreground/60 text-background">
                    <Loader2 className="size-5 animate-spin" aria-hidden="true" />
                    <span className="text-xs font-medium tabular-nums">
                      {entry.progress}%
                    </span>
                  </div>
                )}

                <button
                  type="button"
                  onClick={() => handleRemove(entry.id)}
                  aria-label={`Xóa tệp ${entry.originalFilename}`}
                  className="absolute top-1 right-1 flex size-8 items-center justify-center rounded-full bg-foreground/75 text-background transition-colors hover:bg-destructive focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
                >
                  <X className="size-4" aria-hidden="true" />
                </button>
              </div>

              <div className="flex items-center justify-between gap-1 px-2 py-1.5 text-[11px] text-muted-foreground">
                <span className="truncate">{entry.originalFilename}</span>
                {entry.sizeBytes != null && (
                  <span className="shrink-0 tabular-nums">
                    {formatMediaFileSize(entry.sizeBytes)}
                  </span>
                )}
              </div>

              {entry.status === 'error' && (
                <div className="space-y-1.5 border-t border-destructive/20 bg-destructive/5 p-2">
                  <p className="text-[11px] text-destructive">{entry.error}</p>
                  {entry.file && (
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      className="h-8 w-full gap-1 text-xs"
                      onClick={() => uploadSingleEntry(entry.id, entry.file)}
                    >
                      <RefreshCw className="size-3" aria-hidden="true" />
                      Thử lại
                    </Button>
                  )}
                </div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  )
}
