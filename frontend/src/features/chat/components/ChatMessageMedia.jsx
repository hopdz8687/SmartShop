import { useEffect, useMemo, useState } from 'react'
import {
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  Film,
  RefreshCw,
  X,
} from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { useMediaAccessUrlQuery } from '@/features/media/hooks/useMediaAccessUrl'
import { formatMediaFileSize } from '@/features/media/utils/mediaValidation'

function ChatImageTile({ item, onOpen, isOwn }) {
  const accessQuery = useMediaAccessUrlQuery(item?.mediaId)
  const [failedUrl, setFailedUrl] = useState(null)
  const signedUrl = accessQuery.data?.signedUrl
  const hasLoadError = Boolean(signedUrl) && failedUrl === signedUrl

  const handleRetry = (e) => {
    e.stopPropagation()
    setFailedUrl(null)
    accessQuery.refetch()
  }

  return (
    <div
      className={`relative aspect-square w-full overflow-hidden rounded-xl border ${
        isOwn ? 'border-primary-foreground/20 bg-primary-foreground/10' : 'border-border/70 bg-muted/40'
      }`}
    >
      {accessQuery.isPending ? (
        <Skeleton className="h-full w-full rounded-none" />
      ) : accessQuery.isError || !signedUrl || hasLoadError ? (
        <div className="flex h-full w-full flex-col items-center justify-center gap-1.5 p-2 text-center">
          <AlertCircle className="size-4 text-destructive" aria-hidden="true" />
          <p className="text-[11px] leading-tight text-muted-foreground">
            {hasLoadError ? 'Liên kết ảnh đã hết hạn' : 'Không tải được ảnh'}
          </p>
          <Button
            type="button"
            size="sm"
            variant="outline"
            disabled={accessQuery.isFetching}
            onClick={handleRetry}
            className="h-6 cursor-pointer gap-1 bg-background px-2 text-[10px] text-foreground"
          >
            <RefreshCw
              className={`size-2.5 ${accessQuery.isFetching ? 'animate-spin' : ''}`}
              aria-hidden="true"
            />
            Thử lại
          </Button>
        </div>
      ) : (
        <button
          type="button"
          onClick={() => onOpen?.(item)}
          aria-label={`Xem ảnh ${item.originalFilename || 'trong tin nhắn'}`}
          className="h-full w-full cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          <img
            src={signedUrl}
            alt={item.originalFilename || 'Ảnh trong tin nhắn'}
            loading="lazy"
            onError={() => setFailedUrl(signedUrl)}
            className="h-full w-full object-cover transition-transform duration-200 hover:scale-[1.02]"
          />
        </button>
      )}
    </div>
  )
}

function ChatVideoCard({ item, isOwn }) {
  const accessQuery = useMediaAccessUrlQuery(item?.mediaId)
  const [failedUrl, setFailedUrl] = useState(null)
  const signedUrl = accessQuery.data?.signedUrl
  const hasLoadError = Boolean(signedUrl) && failedUrl === signedUrl

  const handleRetry = () => {
    setFailedUrl(null)
    accessQuery.refetch()
  }

  return (
    <div
      className={`overflow-hidden rounded-xl border ${
        isOwn ? 'border-primary-foreground/20 bg-slate-950/90' : 'border-border/80 bg-slate-950/90'
      }`}
    >
      {accessQuery.isPending ? (
        <Skeleton className="h-44 w-full rounded-none" />
      ) : accessQuery.isError || !signedUrl || hasLoadError ? (
        <div className="flex h-40 w-full flex-col items-center justify-center gap-2 bg-muted/30 p-3 text-center">
          <AlertCircle className="size-5 text-destructive" aria-hidden="true" />
          <p className="text-xs text-muted-foreground">
            {hasLoadError ? 'Liên kết video đã hết hạn' : 'Không tải được video'}
          </p>
          <Button
            type="button"
            size="sm"
            variant="outline"
            disabled={accessQuery.isFetching}
            onClick={handleRetry}
            className="h-7 cursor-pointer gap-1 bg-background px-2.5 text-xs text-foreground"
          >
            <RefreshCw
              className={`size-3 ${accessQuery.isFetching ? 'animate-spin' : ''}`}
              aria-hidden="true"
            />
            Lấy lại liên kết
          </Button>
        </div>
      ) : (
        <video
          controls
          playsInline
          preload="metadata"
          src={signedUrl}
          onError={() => setFailedUrl(signedUrl)}
          className="max-h-72 w-full bg-black object-contain"
        />
      )}

      <div className="flex items-center justify-between gap-2 bg-slate-950/80 px-2.5 py-1.5 text-[11px] text-slate-200">
        <span className="inline-flex min-w-0 items-center gap-1.5">
          <Film className="size-3 shrink-0" aria-hidden="true" />
          <span className="truncate">{item.originalFilename || 'Video'}</span>
        </span>
        <span className="shrink-0 text-slate-400 tabular-nums">
          {formatMediaFileSize(item.sizeBytes)}
        </span>
      </div>
    </div>
  )
}

function ChatImageLightbox({ item, imageItems, onClose, onSelectItem }) {
  const accessQuery = useMediaAccessUrlQuery(item?.mediaId, Boolean(item))
  const [failedUrl, setFailedUrl] = useState(null)

  useEffect(() => {
    if (!item) return undefined
    const handleKeyDown = (e) => {
      if (e.key === 'Escape') {
        onClose()
      } else if (imageItems.length > 1) {
        const currentIdx = imageItems.findIndex((x) => x.mediaId === item.mediaId)
        if (currentIdx === -1) return
        if (e.key === 'ArrowLeft') {
          onSelectItem(imageItems[(currentIdx - 1 + imageItems.length) % imageItems.length])
        } else if (e.key === 'ArrowRight') {
          onSelectItem(imageItems[(currentIdx + 1) % imageItems.length])
        }
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [item, imageItems, onClose, onSelectItem])

  if (!item) return null

  const signedUrl = accessQuery.data?.signedUrl
  const hasLoadError = Boolean(signedUrl) && failedUrl === signedUrl
  const currentIdx = imageItems.findIndex((x) => x.mediaId === item.mediaId)
  const canNavigate = imageItems.length > 1 && currentIdx !== -1

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-label={item.originalFilename || 'Xem ảnh'}
      onClick={onClose}
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-3 backdrop-blur-xs sm:p-6"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="relative flex max-h-[92dvh] w-full max-w-4xl flex-col overflow-hidden rounded-2xl border border-border/60 bg-background shadow-2xl"
      >
        <div className="flex items-center justify-between gap-3 border-b border-border px-4 py-2.5">
          <div className="min-w-0">
            <p className="truncate text-sm font-semibold text-foreground">
              {item.originalFilename || 'Hình ảnh'}
            </p>
            <p className="text-xs text-muted-foreground tabular-nums">
              {formatMediaFileSize(item.sizeBytes)}
              {canNavigate ? ` • ${currentIdx + 1}/${imageItems.length}` : ''}
            </p>
          </div>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            onClick={onClose}
            aria-label="Đóng xem ảnh"
            className="size-8 cursor-pointer rounded-full"
          >
            <X className="size-4" aria-hidden="true" />
          </Button>
        </div>

        <div className="relative flex min-h-[260px] flex-1 items-center justify-center bg-slate-950 p-2 sm:p-4">
          {accessQuery.isPending ? (
            <Skeleton className="h-72 w-72 rounded-xl bg-slate-800" />
          ) : accessQuery.isError || !signedUrl || hasLoadError ? (
            <div className="flex flex-col items-center gap-2 text-center text-white">
              <AlertCircle className="size-6 text-red-400" aria-hidden="true" />
              <p className="text-sm">Không thể tải ảnh hoặc liên kết đã hết hạn.</p>
              <Button
                type="button"
                size="sm"
                variant="secondary"
                disabled={accessQuery.isFetching}
                onClick={() => {
                  setFailedUrl(null)
                  accessQuery.refetch()
                }}
                className="cursor-pointer gap-1.5"
              >
                <RefreshCw
                  className={`size-3.5 ${accessQuery.isFetching ? 'animate-spin' : ''}`}
                  aria-hidden="true"
                />
                Lấy lại liên kết
              </Button>
            </div>
          ) : (
            <img
              src={signedUrl}
              alt={item.originalFilename || 'Ảnh phóng to'}
              onError={() => setFailedUrl(signedUrl)}
              className="max-h-[75dvh] max-w-full rounded-lg object-contain"
            />
          )}

          {canNavigate && (
            <>
              <Button
                type="button"
                size="icon"
                variant="secondary"
                aria-label="Ảnh trước"
                onClick={() =>
                  onSelectItem(imageItems[(currentIdx - 1 + imageItems.length) % imageItems.length])
                }
                className="absolute top-1/2 left-2 size-9 -translate-y-1/2 cursor-pointer rounded-full bg-black/60 text-white hover:bg-black/80"
              >
                <ChevronLeft className="size-5" aria-hidden="true" />
              </Button>
              <Button
                type="button"
                size="icon"
                variant="secondary"
                aria-label="Ảnh tiếp theo"
                onClick={() => onSelectItem(imageItems[(currentIdx + 1) % imageItems.length])}
                className="absolute top-1/2 right-2 size-9 -translate-y-1/2 cursor-pointer rounded-full bg-black/60 text-white hover:bg-black/80"
              >
                <ChevronRight className="size-5" aria-hidden="true" />
              </Button>
            </>
          )}
        </div>
      </div>
    </div>
  )
}

export function ChatMessageMedia({ media, isOwn }) {
  const [lightboxItem, setLightboxItem] = useState(null)

  const sortedMedia = useMemo(() => {
    if (!Array.isArray(media) || media.length === 0) return []
    return [...media].sort((a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0))
  }, [media])

  const imageItems = useMemo(
    () => sortedMedia.filter((item) => item.mediaType === 'IMAGE'),
    [sortedMedia],
  )
  const videoItems = useMemo(
    () => sortedMedia.filter((item) => item.mediaType === 'VIDEO'),
    [sortedMedia],
  )

  if (sortedMedia.length === 0) {
    return null
  }

  return (
    <>
      <div className="space-y-2">
        {imageItems.length > 0 && (
          <div
            className={`grid gap-1.5 ${
              imageItems.length === 1
                ? 'w-52 max-w-full grid-cols-1 sm:w-64'
                : 'w-60 max-w-full grid-cols-2 sm:w-72'
            }`}
          >
            {imageItems.map((item) => (
              <ChatImageTile
                key={item.mediaId}
                item={item}
                isOwn={isOwn}
                onOpen={setLightboxItem}
              />
            ))}
          </div>
        )}

        {videoItems.map((item) => (
          <div key={item.mediaId} className="w-64 max-w-full sm:w-72">
            <ChatVideoCard item={item} isOwn={isOwn} />
          </div>
        ))}
      </div>

      <ChatImageLightbox
        item={lightboxItem}
        imageItems={imageItems}
        onClose={() => setLightboxItem(null)}
        onSelectItem={setLightboxItem}
      />
    </>
  )
}
