import { useEffect, useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { ChevronLeft, ChevronRight, Play, X } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function ReviewMediaGallery({ media = [], authorName = 'Khách hàng' }) {
  const [activeIndex, setActiveIndex] = useState(null)

  const items = Array.isArray(media) ? media.filter((m) => m?.url) : []
  const isOpen = activeIndex !== null && items[activeIndex] != null
  const activeItem = isOpen ? items[activeIndex] : null

  useEffect(() => {
    if (!isOpen) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setActiveIndex(null)
      } else if (event.key === 'ArrowLeft' && items.length > 1) {
        setActiveIndex((prev) => (prev - 1 + items.length) % items.length)
      } else if (event.key === 'ArrowRight' && items.length > 1) {
        setActiveIndex((prev) => (prev + 1) % items.length)
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [isOpen, items.length])

  if (items.length === 0) return null

  return (
    <>
      <div className="mt-3 flex flex-wrap gap-2">
        {items.map((item, idx) => {
          const isVideo = item.mediaType === 'VIDEO'
          return (
            <button
              key={item.mediaId ?? `${item.url}-${idx}`}
              type="button"
              onClick={() => setActiveIndex(idx)}
              aria-label={
                isVideo
                  ? `Xem video đánh giá ${idx + 1} của ${authorName}`
                  : `Xem ảnh đánh giá ${idx + 1} của ${authorName}`
              }
              className="group relative size-20 overflow-hidden rounded-lg border border-border/80 bg-muted transition-colors hover:border-primary/60 focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              {isVideo ? (
                <>
                  <video
                    src={item.url}
                    preload="metadata"
                    muted
                    playsInline
                    className="h-full w-full object-cover"
                  />
                  <span className="absolute inset-0 flex items-center justify-center bg-foreground/30 text-background transition-colors group-hover:bg-foreground/40">
                    <Play className="size-5 fill-current" aria-hidden="true" />
                  </span>
                </>
              ) : (
                <img
                  src={item.url}
                  alt={item.originalFilename || `Ảnh đánh giá ${idx + 1} của ${authorName}`}
                  loading="lazy"
                  className="h-full w-full object-cover transition-transform duration-200 group-hover:scale-105"
                />
              )}
            </button>
          )
        })}
      </div>

      <AnimatePresence>
        {isOpen && activeItem && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            role="dialog"
            aria-modal="true"
            aria-label="Xem chi tiết phương tiện đánh giá"
            className="fixed inset-0 z-50 flex items-center justify-center bg-foreground/80 p-4 backdrop-blur-xs"
            onClick={() => setActiveIndex(null)}
          >
            <div
              className="relative flex max-h-[90vh] w-full max-w-3xl flex-col items-center justify-center gap-3"
              onClick={(e) => e.stopPropagation()}
            >
              <div className="flex w-full items-center justify-between text-background">
                <span className="text-xs font-medium tabular-nums">
                  {activeIndex + 1} / {items.length}
                </span>
                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  className="size-11 rounded-full bg-background/15 text-background hover:bg-background/25 hover:text-background"
                  aria-label="Đóng xem trước"
                  onClick={() => setActiveIndex(null)}
                >
                  <X className="size-5" aria-hidden="true" />
                </Button>
              </div>

              <div className="relative flex max-h-[75vh] w-full items-center justify-center overflow-hidden rounded-xl bg-background/10">
                {activeItem.mediaType === 'VIDEO' ? (
                  <video
                    src={activeItem.url}
                    controls
                    autoPlay
                    className="max-h-[75vh] w-full rounded-xl object-contain"
                  />
                ) : (
                  <img
                    src={activeItem.url}
                    alt={
                      activeItem.originalFilename ||
                      `Ảnh đánh giá ${activeIndex + 1} của ${authorName}`
                    }
                    className="max-h-[75vh] w-auto max-w-full rounded-xl object-contain"
                  />
                )}
              </div>

              {items.length > 1 && (
                <div className="flex items-center gap-3">
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="size-11 rounded-full bg-background/15 text-background hover:bg-background/25 hover:text-background"
                    aria-label="Phương tiện trước"
                    onClick={() =>
                      setActiveIndex((prev) => (prev - 1 + items.length) % items.length)
                    }
                  >
                    <ChevronLeft className="size-5" aria-hidden="true" />
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon"
                    className="size-11 rounded-full bg-background/15 text-background hover:bg-background/25 hover:text-background"
                    aria-label="Phương tiện tiếp theo"
                    onClick={() => setActiveIndex((prev) => (prev + 1) % items.length)}
                  >
                    <ChevronRight className="size-5" aria-hidden="true" />
                  </Button>
                </div>
              )}
            </div>
          </motion.div>
        )}
      </AnimatePresence>
    </>
  )
}
