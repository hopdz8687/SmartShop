import { useEffect, useId, useRef, useState } from 'react'
import {
  AlertCircle,
  CheckCircle2,
  Film,
  Image as ImageIcon,
  Loader2,
  Lock,
  RefreshCw,
  Upload,
  X,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { useMediaUpload } from '@/features/media/hooks/useMediaUpload'
import {
  formatMediaFileSize,
  getDefaultAcceptForPurpose,
  purposeSupportsVideo,
} from '@/features/media/utils/mediaValidation'

export function MediaUploader({
  purpose,
  accept,
  multiple = false,
  maxFiles = 1,
  onUploadSuccess,
  onUploadError,
  onStatusChange,
  disabled = false,
  label = 'Tải tệp phương tiện lên',
  helperText,
  className = '',
}) {
  const inputId = useId()
  const fileInputRef = useRef(null)
  const [isDragging, setIsDragging] = useState(false)

  const effectiveMaxFiles = multiple ? Math.max(1, Number(maxFiles) || 1) : 1
  const resolvedAccept = accept || getDefaultAcceptForPurpose(purpose)
  const supportsVideo = purposeSupportsVideo(purpose)

  const {
    items,
    isUploading,
    validationError,
    uploadFiles,
    retryItem,
    removeItem,
  } = useMediaUpload({
    purpose,
    maxFiles: effectiveMaxFiles,
    onUploadSuccess,
    onUploadError,
  })

  const activeCount = items.filter(
    (item) => item.status === 'success' || item.status === 'uploading',
  ).length
  const hasErrors = items.some((item) => item.status === 'error')
  const isAtLimit = activeCount >= effectiveMaxFiles
  const isInteractiveDisabled = disabled || isUploading || isAtLimit

  useEffect(() => {
    onStatusChange?.({ isUploading, hasErrors, items })
  }, [isUploading, hasErrors, items, onStatusChange])

  const handleOpenPicker = () => {
    if (isInteractiveDisabled) return
    fileInputRef.current?.click()
  }

  const handleInputChange = async (event) => {
    const selectedFiles = event.target.files
    if (selectedFiles && selectedFiles.length > 0) {
      await uploadFiles(selectedFiles)
    }
    event.target.value = ''
  }

  const handleDragOver = (event) => {
    event.preventDefault()
    if (isInteractiveDisabled) return
    setIsDragging(true)
  }

  const handleDragLeave = (event) => {
    event.preventDefault()
    setIsDragging(false)
  }

  const handleDrop = async (event) => {
    event.preventDefault()
    setIsDragging(false)
    if (isInteractiveDisabled) return
    const droppedFiles = event.dataTransfer?.files
    if (droppedFiles && droppedFiles.length > 0) {
      await uploadFiles(droppedFiles)
    }
  }

  const defaultHelper = supportsVideo
    ? `Ảnh JPG, PNG, WebP (tối đa 5 MB) hoặc video MP4, WebM (tối đa 50 MB). Tối đa ${effectiveMaxFiles} tệp.`
    : `Chỉ hỗ trợ ảnh JPG, PNG, WebP (tối đa 5 MB/ảnh). Tối đa ${effectiveMaxFiles} tệp.`

  return (
    <div className={`space-y-3 ${className}`}>
      {label ? (
        <div className="flex items-center justify-between gap-2">
          <label htmlFor={inputId} className="text-sm font-medium text-foreground">
            {label}
          </label>
          <span className="text-xs text-muted-foreground">
            {activeCount}/{effectiveMaxFiles} tệp
          </span>
        </div>
      ) : null}

      <input
        id={inputId}
        ref={fileInputRef}
        type="file"
        accept={resolvedAccept}
        multiple={multiple && effectiveMaxFiles > 1}
        disabled={isInteractiveDisabled}
        onChange={handleInputChange}
        className="sr-only"
      />

      <div
        onDragOver={handleDragOver}
        onDragLeave={handleDragLeave}
        onDrop={handleDrop}
        className={`flex flex-col items-center justify-center gap-2 rounded-xl border-2 border-dashed px-4 py-6 text-center transition-colors ${
          isInteractiveDisabled
            ? 'cursor-not-allowed border-border/60 bg-muted/30 opacity-70'
            : isDragging
              ? 'border-primary bg-primary/5'
              : 'border-border/80 bg-muted/15 hover:border-primary/50 hover:bg-muted/30'
        }`}
      >
        <div className="flex size-10 items-center justify-center rounded-full bg-primary/10 text-primary">
          {isUploading ? (
            <Loader2 className="size-5 animate-spin" aria-hidden="true" />
          ) : (
            <Upload className="size-5" aria-hidden="true" />
          )}
        </div>

        <div className="space-y-1">
          <p className="text-sm font-medium text-foreground">
            {isUploading
              ? 'Đang tải tệp lên...'
              : isAtLimit
                ? `Đã đạt giới hạn ${effectiveMaxFiles} tệp`
                : 'Kéo thả tệp vào đây hoặc chọn từ thiết bị'}
          </p>
          <p className="text-xs text-muted-foreground">{helperText || defaultHelper}</p>
        </div>

        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={handleOpenPicker}
          disabled={isInteractiveDisabled}
          className="mt-1 h-9 gap-1.5"
        >
          <Upload className="size-4" aria-hidden="true" />
          Chọn tệp
        </Button>
      </div>

      {validationError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription>{validationError}</AlertDescription>
        </Alert>
      ) : null}

      {items.length > 0 ? (
        <ul className="space-y-2">
          {items.map((item) => {
            const isVideo =
              item.result?.mediaType === 'VIDEO' || item.mediaType === 'VIDEO'
            const isPublicImage =
              item.status === 'success' &&
              item.result?.visibility === 'PUBLIC' &&
              !isVideo &&
              Boolean(item.result?.publicUrl)
            const isPrivate = item.result?.visibility === 'PRIVATE'

            return (
              <li
                key={item.id}
                className="flex items-center gap-3 rounded-xl border border-border/70 bg-card p-2.5 text-xs"
              >
                <div className="flex size-12 shrink-0 items-center justify-center overflow-hidden rounded-lg border border-border/60 bg-muted/40">
                  {isPublicImage ? (
                    <img
                      src={item.result.publicUrl}
                      alt={item.result.originalFilename || item.filename}
                      className="h-full w-full object-cover"
                    />
                  ) : isVideo ? (
                    <Film className="size-5 text-muted-foreground" aria-hidden="true" />
                  ) : (
                    <ImageIcon className="size-5 text-muted-foreground" aria-hidden="true" />
                  )}
                </div>

                <div className="min-w-0 flex-1 space-y-1">
                  <div className="flex items-center justify-between gap-2">
                    <p
                      className="truncate font-medium text-foreground"
                      title={item.result?.originalFilename || item.filename}
                    >
                      {item.result?.originalFilename || item.filename}
                    </p>
                    <span className="shrink-0 text-[11px] text-muted-foreground">
                      {formatMediaFileSize(item.result?.sizeBytes ?? item.sizeBytes)}
                    </span>
                  </div>

                  {item.status === 'uploading' ? (
                    <div className="space-y-1">
                      <div className="h-1.5 w-full overflow-hidden rounded-full bg-muted">
                        <div
                          className="h-full bg-primary transition-all duration-150"
                          style={{ width: `${item.progress}%` }}
                        />
                      </div>
                      <p className="text-[11px] text-muted-foreground">
                        Đang tải lên ({item.progress}%)...
                      </p>
                    </div>
                  ) : null}

                  {item.status === 'success' ? (
                    <div className="flex flex-wrap items-center gap-2 text-[11px] text-emerald-700">
                      <span className="inline-flex items-center gap-1 font-medium">
                        <CheckCircle2 className="size-3.5" aria-hidden="true" />
                        Tải lên thành công
                      </span>
                      <span className="rounded bg-muted px-1.5 py-0.5 text-[10px] font-medium text-muted-foreground">
                        {item.result?.status || 'PENDING_ATTACH'}
                      </span>
                      {isPrivate ? (
                        <span className="inline-flex items-center gap-1 rounded bg-amber-50 px-1.5 py-0.5 text-[10px] font-medium text-amber-800">
                          <Lock className="size-3" aria-hidden="true" />
                          Riêng tư
                        </span>
                      ) : null}
                    </div>
                  ) : null}

                  {item.status === 'error' ? (
                    <p className="text-[11px] text-destructive">{item.error}</p>
                  ) : null}
                </div>

                <div className="flex shrink-0 items-center gap-1">
                  {item.status === 'error' ? (
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => retryItem(item.id)}
                      disabled={disabled || isUploading}
                      className="h-8 gap-1 px-2 text-xs"
                      aria-label={`Thử lại tải ${item.filename}`}
                    >
                      <RefreshCw className="size-3.5" aria-hidden="true" />
                      Thử lại
                    </Button>
                  ) : null}

                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    onClick={() => removeItem(item.id)}
                    disabled={disabled || item.status === 'uploading'}
                    className="size-8 text-muted-foreground hover:text-foreground"
                    aria-label={`Bỏ ${item.filename} khỏi danh sách`}
                  >
                    <X className="size-4" aria-hidden="true" />
                  </Button>
                </div>
              </li>
            )
          })}
        </ul>
      ) : null}
    </div>
  )
}
