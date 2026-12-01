import { useEffect, useState } from 'react'
import {
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  Film,
  Image as ImageIcon,
  Play,
  RefreshCw,
  X,
} from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { useMediaAccessUrlQuery } from '@/features/media/hooks/useMediaAccessUrl'

function formatFileSize(bytes) {
  if (typeof bytes !== 'number' || Number.isNaN(bytes) || bytes < 0) return '—'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`
}

function EvidenceThumbnailCard({ item, index, onOpen }) {
  const accessQuery = useMediaAccessUrlQuery(item?.mediaId)
  const [renderFailed, setRenderFailed] = useState(false)
  const signedUrl = accessQuery.data?.signedUrl
  const isVideo = item?.mediaType === 'VIDEO'
  const orderNumber = (typeof item?.displayOrder === 'number' ? item.displayOrder : index) + 1

  const handleRefreshUrl = (e) => {
    e.stopPropagation()
    setRenderFailed(false)
    accessQuery.refetch()
  }

  return (
    <div className="group flex flex-col overflow-hidden rounded-xl border border-border/70 bg-card transition-colors hover:border-primary/40">
      <div className="relative aspect-4/3 w-full overflow-hidden bg-muted/40">
        {accessQuery.isPending ? (
          <Skeleton className="h-full w-full rounded-none" />
        ) : accessQuery.isError || !signedUrl || renderFailed ? (
          <div className="flex h-full w-full flex-col items-center justify-center gap-2 p-3 text-center">
            <AlertCircle className="size-5 text-destructive" aria-hidden="true" />
            <p className="text-xs text-muted-foreground">
              {renderFailed ? 'Không thể tải tệp hoặc liên kết đã hết hạn' : 'Không lấy được liên kết xem'}
            </p>
            <Button
              type="button"
              size="sm"
              variant="outline"
              className="h-8 gap-1 text-xs"
              onClick={handleRefreshUrl}
              disabled={accessQuery.isFetching}
            >
              <RefreshCw
                className={`size-3.5 ${accessQuery.isFetching ? 'animate-spin' : ''}`}
                aria-hidden="true"
              />
              Thử lại
            </Button>
          </div>
        ) : isVideo ? (
          <button
            type="button"
            onClick={() => onOpen(item)}
            className="relative flex h-full w-full cursor-pointer flex-col items-center justify-center bg-slate-900/90 text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
            aria-label={`Xem video ${item.originalFilename || 'bằng chứng'}`}
          >
            <span className="flex size-12 items-center justify-center rounded-full bg-white/20 backdrop-blur-xs transition-transform group-hover:scale-105">
              <Play className="size-6 fill-white text-white" aria-hidden="true" />
            </span>
            <span className="mt-2 inline-flex items-center gap-1 rounded-full bg-black/50 px-2.5 py-0.5 text-[11px] font-medium">
              <Film className="size-3" aria-hidden="true" />
              Video
            </span>
          </button>
        ) : (
          <button
            type="button"
            onClick={() => onOpen(item)}
            className="h-full w-full cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
            aria-label={`Xem ảnh ${item.originalFilename || 'bằng chứng'}`}
          >
            <img
              src={signedUrl}
              alt={item.originalFilename || `Ảnh bằng chứng #${orderNumber}`}
              loading="lazy"
              onError={() => setRenderFailed(true)}
              className="h-full w-full object-cover transition-transform duration-200 group-hover:scale-[1.02]"
            />
          </button>
        )}

        <span className="pointer-events-none absolute top-2 left-2 rounded-md bg-black/65 px-1.5 py-0.5 text-[10px] font-semibold text-white">
          #{orderNumber}
        </span>
      </div>

      <div className="flex flex-col gap-1 p-2.5 text-xs">
        <p className="truncate font-medium text-foreground" title={item.originalFilename}>
          {item.originalFilename || 'Tệp đính kèm'}
        </p>
        <div className="flex items-center justify-between text-[11px] text-muted-foreground">
          <span className="inline-flex items-center gap-1">
            {isVideo ? (
              <Film className="size-3" aria-hidden="true" />
            ) : (
              <ImageIcon className="size-3" aria-hidden="true" />
            )}
            {isVideo ? 'Video' : 'Ảnh'}
          </span>
          <span>{formatFileSize(item.sizeBytes)}</span>
        </div>
      </div>
    </div>
  )
}

function EvidencePreviewModal({ item, imageItems, onClose, onSelectItem }) {
  const accessQuery = useMediaAccessUrlQuery(item?.mediaId, Boolean(item))
  const [mediaLoadError, setMediaLoadError] = useState(false)

  useEffect(() => {
    if (!item) return undefined
    const handleKeyDown = (e) => {
      if (e.key === 'Escape') {
        onClose()
      } else if (item.mediaType === 'IMAGE' && imageItems.length > 1) {
        const currentIdx = imageItems.findIndex((x) => x.mediaId === item.mediaId)
        if (currentIdx === -1) return
        if (e.key === 'ArrowLeft') {
          const prevIdx = (currentIdx - 1 + imageItems.length) % imageItems.length
          onSelectItem(imageItems[prevIdx])
        } else if (e.key === 'ArrowRight') {
          const nextIdx = (currentIdx + 1) % imageItems.length
          onSelectItem(imageItems[nextIdx])
        }
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [item, imageItems, onClose, onSelectItem])

  if (!item) return null

  const signedUrl = accessQuery.data?.signedUrl
  const isVideo = item.mediaType === 'VIDEO'
  const currentImageIdx = !isVideo ? imageItems.findIndex((x) => x.mediaId === item.mediaId) : -1
  const canNavigateImages = !isVideo && imageItems.length > 1 && currentImageIdx !== -1

  const handleRetryUrl = () => {
    setMediaLoadError(false)
    accessQuery.refetch()
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/80 p-4 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      aria-label={item.originalFilename || 'Xem bằng chứng trả hàng'}
      onClick={onClose}
    >
      <div
        className="relative flex w-full max-w-4xl flex-col overflow-hidden rounded-2xl border border-border bg-background shadow-2xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-center justify-between gap-3 border-b border-border px-4 py-3">
          <div className="min-w-0">
            <p className="truncate text-sm font-semibold text-foreground">
              {item.originalFilename || 'Bằng chứng trả hàng'}
            </p>
            <p className="text-xs text-muted-foreground">
              {isVideo ? 'Video' : 'Ảnh'} • {formatFileSize(item.sizeBytes)}
            </p>
          </div>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            onClick={onClose}
            className="size-11 shrink-0"
            aria-label="Đóng cửa sổ xem trước"
          >
            <X className="size-5" aria-hidden="true" />
          </Button>
        </div>

        <div className="relative flex min-h-[300px] items-center justify-center bg-black/95 p-4 sm:min-h-[420px]">
          {accessQuery.isPending ? (
            <div className="flex flex-col items-center gap-2 text-white/80">
              <RefreshCw className="size-6 animate-spin" aria-hidden="true" />
              <p className="text-xs">Đang tạo liên kết truy cập an toàn...</p>
            </div>
          ) : accessQuery.isError || !signedUrl || mediaLoadError ? (
            <div className="flex flex-col items-center gap-3 text-center text-white">
              <AlertCircle className="size-7 text-red-400" aria-hidden="true" />
              <p className="text-sm">
                {mediaLoadError
                  ? 'Không thể phát hoặc hiển thị tệp (liên kết có thể đã hết hạn).'
                  : 'Không thể lấy liên kết truy cập tệp này.'}
              </p>
              <Button
                type="button"
                variant="secondary"
                size="sm"
                onClick={handleRetryUrl}
                disabled={accessQuery.isFetching}
                className="gap-1.5"
              >
                <RefreshCw
                  className={`size-4 ${accessQuery.isFetching ? 'animate-spin' : ''}`}
                  aria-hidden="true"
                />
                Lấy liên kết mới
              </Button>
            </div>
          ) : isVideo ? (
            <video
              key={signedUrl}
              src={signedUrl}
              controls
              playsInline
              preload="metadata"
              onError={() => setMediaLoadError(true)}
              className="max-h-[75vh] w-full rounded-lg bg-black"
            />
          ) : (
            <img
              src={signedUrl}
              alt={item.originalFilename || 'Ảnh bằng chứng trả hàng'}
              onError={() => setMediaLoadError(true)}
              className="max-h-[75vh] max-w-full rounded-lg object-contain"
            />
          )}

          {canNavigateImages ? (
            <>
              <Button
                type="button"
                variant="secondary"
                size="icon"
                onClick={() => {
                  const prevIdx = (currentImageIdx - 1 + imageItems.length) % imageItems.length
                  onSelectItem(imageItems[prevIdx])
                }}
                className="absolute left-3 top-1/2 size-11 -translate-y-1/2 rounded-full bg-black/60 text-white hover:bg-black/80"
                aria-label="Ảnh trước"
              >
                <ChevronLeft className="size-5" aria-hidden="true" />
              </Button>
              <Button
                type="button"
                variant="secondary"
                size="icon"
                onClick={() => {
                  const nextIdx = (currentImageIdx + 1) % imageItems.length
                  onSelectItem(imageItems[nextIdx])
                }}
                className="absolute right-3 top-1/2 size-11 -translate-y-1/2 rounded-full bg-black/60 text-white hover:bg-black/80"
                aria-label="Ảnh tiếp theo"
              >
                <ChevronRight className="size-5" aria-hidden="true" />
              </Button>
            </>
          ) : null}
        </div>
      </div>
    </div>
  )
}

export function ReturnEvidenceGallery({
  title = 'Bằng chứng đính kèm',
  items = [],
  isLoading = false,
  isError = false,
  onRetry,
}) {
  const [selectedItem, setSelectedItem] = useState(null)

  const mediaList = Array.isArray(items) ? items : []
  const imageItems = mediaList.filter((item) => item?.mediaType === 'IMAGE')

  return (
    <div className="space-y-2.5">
      <div className="flex items-center justify-between gap-2">
        <p className="text-xs font-medium text-muted-foreground">{title}</p>
        {mediaList.length > 0 ? (
          <span className="text-[11px] text-muted-foreground">{mediaList.length} tệp</span>
        ) : null}
      </div>

      {isLoading ? (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
          {[0, 1, 2].map((idx) => (
            <div key={idx} className="overflow-hidden rounded-xl border border-border/60">
              <Skeleton className="aspect-4/3 w-full rounded-none" />
              <div className="space-y-1.5 p-2.5">
                <Skeleton className="h-3.5 w-3/4" />
                <Skeleton className="h-3 w-1/2" />
              </div>
            </div>
          ))}
        </div>
      ) : isError ? (
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-destructive/30 bg-destructive/5 p-3 text-xs text-destructive">
          <span className="inline-flex items-center gap-1.5">
            <AlertCircle className="size-4 shrink-0" aria-hidden="true" />
            Không thể tải danh sách bằng chứng trả hàng.
          </span>
          {onRetry ? (
            <Button type="button" size="sm" variant="outline" onClick={onRetry} className="h-8 gap-1 text-xs">
              <RefreshCw className="size-3.5" aria-hidden="true" />
              Thử lại
            </Button>
          ) : null}
        </div>
      ) : mediaList.length === 0 ? (
        <div className="rounded-xl border border-dashed border-border/80 bg-muted/20 px-3 py-4 text-center text-xs text-muted-foreground">
          Khách hàng chưa đính kèm bằng chứng
        </div>
      ) : (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
          {mediaList.map((media, idx) => (
            <EvidenceThumbnailCard
              key={media.mediaId}
              item={media}
              index={idx}
              onOpen={setSelectedItem}
            />
          ))}
        </div>
      )}

      {selectedItem ? (
        <EvidencePreviewModal
          key={selectedItem.mediaId}
          item={selectedItem}
          imageItems={imageItems}
          onClose={() => setSelectedItem(null)}
          onSelectItem={setSelectedItem}
        />
      ) : null}
    </div>
  )
}
