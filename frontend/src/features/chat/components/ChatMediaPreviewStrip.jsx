import { useEffect, useMemo } from 'react'
import { AlertCircle, CheckCircle2, Film, Loader2, RefreshCw, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { formatMediaFileSize } from '@/features/media/utils/mediaValidation'

function ImageFilePreview({ file, filename }) {
  const objectUrl = useMemo(() => {
    if (!file) return null
    return URL.createObjectURL(file)
  }, [file])

  useEffect(() => {
    return () => {
      if (objectUrl) {
        URL.revokeObjectURL(objectUrl)
      }
    }
  }, [objectUrl])

  if (!objectUrl) return null

  return (
    <img
      src={objectUrl}
      alt={filename || 'Ảnh đính kèm'}
      className="h-full w-full object-cover"
    />
  )
}

export function ChatMediaPreviewStrip({
  items,
  validationError,
  onClearValidationError,
  onRemove,
  onRetry,
  disabled = false,
}) {
  if (items.length === 0 && !validationError) {
    return null
  }

  return (
    <div className="mb-2.5 space-y-2">
      {validationError && (
        <Alert
          variant="destructive"
          className="border-red-200 bg-red-50 py-2 text-red-800"
        >
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="flex items-center justify-between gap-2 text-xs text-current/90">
            <span>{validationError}</span>
            {onClearValidationError && (
              <button
                type="button"
                onClick={onClearValidationError}
                aria-label="Đóng thông báo lỗi tệp"
                className="shrink-0 cursor-pointer rounded p-0.5 hover:bg-red-100"
              >
                <X className="size-3.5" aria-hidden="true" />
              </button>
            )}
          </AlertDescription>
        </Alert>
      )}

      {items.length > 0 && (
        <div className="flex gap-2 overflow-x-auto pb-1">
          {items.map((item) => {
            const isVideo = item.mediaType === 'VIDEO'
            const isUploading = item.status === 'uploading'
            const isError = item.status === 'error'
            const isSuccess = item.status === 'success'

            return (
              <div
                key={item.id}
                className={`relative flex w-28 shrink-0 flex-col overflow-hidden rounded-xl border bg-muted/30 sm:w-32 ${
                  isError ? 'border-destructive/70 bg-red-50/40' : 'border-border/80'
                }`}
              >
                <div className="relative h-20 w-full overflow-hidden bg-muted">
                  {isVideo ? (
                    <div className="flex h-full w-full flex-col items-center justify-center gap-1 bg-slate-900/90 px-1.5 text-white">
                      <Film className="size-5 text-white/90" aria-hidden="true" />
                      <span className="rounded bg-black/50 px-1.5 py-0.5 text-[10px] font-medium">
                        Video
                      </span>
                    </div>
                  ) : (
                    <ImageFilePreview file={item.file} filename={item.filename} />
                  )}

                  {isUploading && (
                    <div className="absolute inset-0 flex flex-col items-center justify-center bg-slate-950/55 text-white">
                      <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                      <span className="mt-1 text-[11px] font-semibold tabular-nums">
                        {item.progress}%
                      </span>
                    </div>
                  )}

                  {isSuccess && (
                    <span
                      className="absolute bottom-1.5 left-1.5 inline-flex items-center gap-0.5 rounded-full bg-emerald-600/90 px-1.5 py-0.5 text-[10px] font-medium text-white shadow-xs"
                      title="Đã tải lên"
                    >
                      <CheckCircle2 className="size-2.5" aria-hidden="true" />
                      Sẵn sàng
                    </span>
                  )}

                  {!isUploading && (
                    <button
                      type="button"
                      disabled={disabled}
                      onClick={() => onRemove?.(item.id)}
                      aria-label={`Xóa ${item.filename}`}
                      className="absolute top-1 right-1 flex size-5 cursor-pointer items-center justify-center rounded-full bg-slate-950/70 text-white transition-colors hover:bg-slate-950 disabled:cursor-not-allowed disabled:opacity-50"
                    >
                      <X className="size-3" aria-hidden="true" />
                    </button>
                  )}
                </div>

                <div className="space-y-1 p-1.5">
                  <p className="truncate text-[11px] font-medium text-foreground" title={item.filename}>
                    {item.filename}
                  </p>
                  <div className="flex items-center justify-between gap-1 text-[10px] text-muted-foreground tabular-nums">
                    <span>{formatMediaFileSize(item.sizeBytes)}</span>
                    {isUploading && <span>{item.progress}%</span>}
                  </div>

                  {isUploading && (
                    <div className="h-1 w-full overflow-hidden rounded-full bg-muted">
                      <div
                        className="h-full bg-primary transition-all duration-150"
                        style={{ width: `${item.progress}%` }}
                      />
                    </div>
                  )}

                  {isError && (
                    <div className="space-y-1">
                      <p className="line-clamp-2 text-[10px] leading-tight text-destructive">
                        {item.error || 'Tải lên thất bại'}
                      </p>
                      <Button
                        type="button"
                        size="sm"
                        variant="outline"
                        disabled={disabled}
                        onClick={() => onRetry?.(item.id)}
                        className="h-6 w-full cursor-pointer gap-1 px-1.5 text-[10px]"
                      >
                        <RefreshCw className="size-2.5" aria-hidden="true" />
                        Thử lại
                      </Button>
                    </div>
                  )}
                </div>
              </div>
            )
          })}
        </div>
      )}
    </div>
  )
}
