import { useCallback, useEffect, useMemo, useState } from 'react'
import { ChevronLeft, ChevronRight, ImageOff, Play, X } from 'lucide-react'
import { Button } from '@/components/ui/button'

function SafePostImage({
  item,
  className = '',
  imageClassName = 'h-full w-full object-cover transition-transform duration-200 group-hover:scale-[1.02]',
  onClick,
  overlayText,
}) {
  const [failed, setFailed] = useState(false)

  if (!item?.url || failed) {
    return (
      <div
        className={`flex min-h-[160px] flex-col items-center justify-center gap-1.5 bg-muted/60 text-muted-foreground ${className}`}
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
      className={`group relative block w-full cursor-pointer overflow-hidden bg-muted/50 focus:outline-none focus-visible:ring-2 focus-visible:ring-ring ${className}`}
    >
      <img
        src={item.url}
        alt="Ảnh bài viết"
        loading="lazy"
        onError={() => setFailed(true)}
        className={imageClassName}
      />
      {overlayText && (
        <div className="absolute inset-0 flex items-center justify-center bg-black/55">
          <span className="text-2xl font-bold text-white">{overlayText}</span>
        </div>
      )}
    </button>
  )
}

function ImageGroupBlock({ images, onImageClick }) {
  if (images.length === 1) {
    return (
      <div className="mt-2.5 flex justify-center overflow-hidden bg-slate-50 md:mx-4 md:rounded-xl md:border md:border-slate-100">
        <SafePostImage
          item={images[0]}
          onClick={onImageClick}
          className="flex justify-center bg-slate-50"
          imageClassName="max-h-[560px] w-auto max-w-full cursor-zoom-in object-contain"
        />
      </div>
    )
  }

  if (images.length === 2) {
    return (
      <div className="mt-2.5 grid grid-cols-2 gap-0.5 overflow-hidden bg-muted/40 md:mx-4 md:gap-1 md:rounded-xl">
        {images.map((img) => (
          <SafePostImage
            key={img.mediaId}
            item={img}
            onClick={onImageClick}
            className="aspect-square"
          />
        ))}
      </div>
    )
  }

  if (images.length === 3) {
    return (
      <div className="mt-2.5 grid grid-cols-2 gap-0.5 overflow-hidden bg-slate-100 md:mx-4 md:gap-1 md:rounded-xl md:border md:border-slate-100">
        <SafePostImage
          item={images[0]}
          onClick={onImageClick}
          className="col-span-2 flex justify-center bg-slate-50"
          imageClassName="max-h-[460px] w-auto max-w-full cursor-zoom-in object-contain"
        />
        {images.slice(1, 3).map((img) => (
          <SafePostImage
            key={img.mediaId}
            item={img}
            onClick={onImageClick}
            className="aspect-square bg-slate-200"
            imageClassName="h-full w-full cursor-zoom-in object-cover transition-transform duration-200 group-hover:scale-[1.02]"
          />
        ))}
      </div>
    )
  }

  return (
    <div className="mt-2.5 grid grid-cols-2 gap-0.5 overflow-hidden bg-muted/40 md:mx-4 md:gap-1 md:rounded-xl">
      {images.slice(0, 4).map((img, idx) => (
        <SafePostImage
          key={img.mediaId}
          item={img}
          onClick={onImageClick}
          className="aspect-square"
          overlayText={idx === 3 && images.length > 4 ? `+${images.length - 4}` : null}
        />
      ))}
    </div>
  )
}

export function SocialPostMediaGrid({ media = [] }) {
  const [lightboxIndex, setLightboxIndex] = useState(null)

  const orderedMedia = useMemo(
    () =>
      [...(media || [])].sort(
        (a, b) => Number(a?.displayOrder ?? 0) - Number(b?.displayOrder ?? 0),
      ),
    [media],
  )

  const orderedImages = useMemo(
    () => orderedMedia.filter((m) => m.mediaType !== 'VIDEO'),
    [orderedMedia],
  )

  const blocks = useMemo(() => {
    const result = []
    let imageBuffer = []

    const flushImages = () => {
      if (imageBuffer.length > 0) {
        result.push({
          type: 'IMAGES',
          key: `imgs-${imageBuffer.map((i) => i.mediaId).join('-')}`,
          items: imageBuffer,
        })
        imageBuffer = []
      }
    }

    for (const item of orderedMedia) {
      if (item.mediaType === 'VIDEO') {
        flushImages()
        result.push({
          type: 'VIDEO',
          key: `vid-${item.mediaId}`,
          item,
        })
      } else {
        imageBuffer.push(item)
      }
    }
    flushImages()
    return result
  }, [orderedMedia])

  const handleOpenImage = useCallback(
    (clickedItem) => {
      const idx = orderedImages.findIndex(
        (img) => String(img.mediaId) === String(clickedItem.mediaId),
      )
      setLightboxIndex(idx >= 0 ? idx : 0)
    },
    [orderedImages],
  )

  const handleCloseLightbox = useCallback(() => {
    setLightboxIndex(null)
  }, [])

  const handlePrevImage = useCallback(() => {
    setLightboxIndex((prev) => {
      if (prev === null || orderedImages.length === 0) return null
      return (prev - 1 + orderedImages.length) % orderedImages.length
    })
  }, [orderedImages.length])

  const handleNextImage = useCallback(() => {
    setLightboxIndex((prev) => {
      if (prev === null || orderedImages.length === 0) return null
      return (prev + 1) % orderedImages.length
    })
  }, [orderedImages.length])

  useEffect(() => {
    if (lightboxIndex === null) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        handleCloseLightbox()
      } else if (event.key === 'ArrowLeft' && orderedImages.length > 1) {
        handlePrevImage()
      } else if (event.key === 'ArrowRight' && orderedImages.length > 1) {
        handleNextImage()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [lightboxIndex, orderedImages.length, handleCloseLightbox, handlePrevImage, handleNextImage])

  if (orderedMedia.length === 0) return null

  const activeLightboxItem =
    lightboxIndex !== null && orderedImages[lightboxIndex]
      ? orderedImages[lightboxIndex]
      : null

  return (
    <div>
      {blocks.map((block) =>
        block.type === 'VIDEO' ? (
          <div
            key={block.key}
            className="mt-2.5 overflow-hidden bg-slate-950 md:mx-4 md:rounded-xl"
          >
            {block.item.url ? (
              <video
                src={block.item.url}
                controls
                preload="metadata"
                playsInline
                className="max-h-[560px] w-full object-contain"
              />
            ) : (
              <div className="flex h-48 items-center justify-center gap-2 text-sm text-slate-300">
                <Play className="size-5" aria-hidden="true" />
                Video không khả dụng
              </div>
            )}
          </div>
        ) : (
          <ImageGroupBlock
            key={block.key}
            images={block.items}
            onImageClick={handleOpenImage}
          />
        ),
      )}

      {activeLightboxItem && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Xem ảnh bài viết"
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-4"
          onClick={handleCloseLightbox}
        >
          <div className="absolute top-4 right-4 flex items-center gap-2">
            {orderedImages.length > 1 && (
              <span className="rounded-full bg-white/15 px-3 py-1 text-xs font-semibold text-white">
                {lightboxIndex + 1} / {orderedImages.length}
              </span>
            )}
            <Button
              type="button"
              variant="ghost"
              size="icon"
              aria-label="Đóng ảnh"
              onClick={handleCloseLightbox}
              className="size-10 cursor-pointer rounded-full bg-white/15 text-white hover:bg-white/25 hover:text-white"
            >
              <X className="size-5" aria-hidden="true" />
            </Button>
          </div>

          {orderedImages.length > 1 && (
            <Button
              type="button"
              variant="ghost"
              size="icon"
              aria-label="Ảnh trước"
              onClick={(e) => {
                e.stopPropagation()
                handlePrevImage()
              }}
              className="absolute left-3 size-11 cursor-pointer rounded-full bg-white/15 text-white hover:bg-white/25 hover:text-white sm:left-5"
            >
              <ChevronLeft className="size-6" aria-hidden="true" />
            </Button>
          )}

          <img
            src={activeLightboxItem.url}
            alt={`Ảnh ${lightboxIndex + 1} của bài viết`}
            onClick={(e) => e.stopPropagation()}
            className="max-h-[88dvh] max-w-[94vw] rounded-xl object-contain"
          />

          {orderedImages.length > 1 && (
            <Button
              type="button"
              variant="ghost"
              size="icon"
              aria-label="Ảnh tiếp theo"
              onClick={(e) => {
                e.stopPropagation()
                handleNextImage()
              }}
              className="absolute right-3 size-11 cursor-pointer rounded-full bg-white/15 text-white hover:bg-white/25 hover:text-white sm:right-5"
            >
              <ChevronRight className="size-6" aria-hidden="true" />
            </Button>
          )}
        </div>
      )}
    </div>
  )
}
