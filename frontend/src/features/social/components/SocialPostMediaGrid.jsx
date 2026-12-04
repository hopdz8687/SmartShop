import { useEffect, useState } from 'react'
import { ImageOff, Play, X } from 'lucide-react'
import { Button } from '@/components/ui/button'

function SafePostImage({ item, className, onClick, overlayText }) {
  const [failed, setFailed] = useState(false)

  if (!item?.url || failed) {
    return (
      <div
        className={`flex flex-col items-center justify-center gap-1.5 bg-muted text-muted-foreground ${className}`}
      >
        <ImageOff className="size-6" aria-hidden="true" />
        <span className="text-xs">Không tải được ảnh</span>
      </div>
    )
  }

  return (
    <button
      type="button"
      onClick={() => onClick?.(item)}
      className={`group relative block w-full cursor-pointer overflow-hidden bg-muted focus:outline-none focus-visible:ring-2 focus-visible:ring-ring ${className}`}
    >
      <img
        src={item.url}
        alt="Ảnh bài viết"
        loading="lazy"
        onError={() => setFailed(true)}
        className="size-full object-cover transition-transform duration-300 group-hover:scale-[1.02]"
      />
      {overlayText && (
        <div className="absolute inset-0 flex items-center justify-center bg-slate-950/55 text-xl font-bold text-white backdrop-blur-[1px]">
          {overlayText}
        </div>
      )}
    </button>
  )
}

export function SocialPostMediaGrid({ media = [] }) {
  const [lightboxItem, setLightboxItem] = useState(null)

  useEffect(() => {
    if (!lightboxItem) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setLightboxItem(null)
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [lightboxItem])

  if (!media || media.length === 0) return null

  const images = media.filter((m) => m.mediaType !== 'VIDEO')
  const videos = media.filter((m) => m.mediaType === 'VIDEO')

  return (
    <div className="mt-3 space-y-2.5">
      {videos.map((video) => (
        <div
          key={video.mediaId}
          className="relative overflow-hidden rounded-xl border border-border bg-slate-950"
        >
          {video.url ? (
            <video
              src={video.url}
              controls
              preload="metadata"
              playsInline
              className="max-h-[480px] w-full object-contain"
            />
          ) : (
            <div className="flex h-48 items-center justify-center gap-2 text-sm text-slate-300">
              <Play className="size-5" aria-hidden="true" />
              Video không khả dụng
            </div>
          )}
        </div>
      ))}

      {images.length === 1 && (
        <div className="overflow-hidden rounded-xl border border-border">
          <SafePostImage
            item={images[0]}
            onClick={setLightboxItem}
            className="max-h-[480px] aspect-[4/3] sm:aspect-[16/10]"
          />
        </div>
      )}

      {images.length === 2 && (
        <div className="grid grid-cols-2 gap-1.5 overflow-hidden rounded-xl border border-border">
          {images.map((img) => (
            <SafePostImage
              key={img.mediaId}
              item={img}
              onClick={setLightboxItem}
              className="aspect-square"
            />
          ))}
        </div>
      )}

      {images.length === 3 && (
        <div className="grid grid-cols-2 gap-1.5 overflow-hidden rounded-xl border border-border">
          <SafePostImage
            item={images[0]}
            onClick={setLightboxItem}
            className="row-span-2 aspect-[3/4] h-full"
          />
          <SafePostImage
            item={images[1]}
            onClick={setLightboxItem}
            className="aspect-square"
          />
          <SafePostImage
            item={images[2]}
            onClick={setLightboxItem}
            className="aspect-square"
          />
        </div>
      )}

      {images.length >= 4 && (
        <div className="grid grid-cols-2 gap-1.5 overflow-hidden rounded-xl border border-border">
          {images.slice(0, 4).map((img, idx) => (
            <SafePostImage
              key={img.mediaId}
              item={img}
              onClick={setLightboxItem}
              className="aspect-square"
              overlayText={idx === 3 && images.length > 4 ? `+${images.length - 4}` : null}
            />
          ))}
        </div>
      )}

      {lightboxItem && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Xem ảnh bài viết"
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/85 p-4 backdrop-blur-xs"
          onClick={() => setLightboxItem(null)}
        >
          <Button
            type="button"
            variant="ghost"
            size="icon"
            aria-label="Đóng ảnh"
            onClick={() => setLightboxItem(null)}
            className="absolute top-4 right-4 size-10 cursor-pointer rounded-full bg-white/10 text-white hover:bg-white/20 hover:text-white"
          >
            <X className="size-5" aria-hidden="true" />
          </Button>
          <img
            src={lightboxItem.url}
            alt="Ảnh phóng to"
            onClick={(e) => e.stopPropagation()}
            className="max-h-[88dvh] max-w-full rounded-xl object-contain shadow-2xl"
          />
        </div>
      )}
    </div>
  )
}
