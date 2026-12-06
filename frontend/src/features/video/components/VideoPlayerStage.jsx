import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  ExternalLink,
  Heart,
  Loader2,
  Maximize2,
  MessageCircle,
  Minimize2,
  Play,
  RefreshCw,
  ShoppingBag,
  Trash2,
  Volume2,
  VolumeX,
} from 'lucide-react'
import { Button } from '@/components/ui/button'
import {
  formatCompactCount,
  formatRelativeTime,
  formatVideoPrice,
  getPublisherInitials,
} from '@/features/video/utils/videoFormatters'

export function VideoPlayerStage({
  video,
  isActive,
  shouldLoadMedia = true,
  isMuted,
  autoplayMutedFallback = false,
  onToggleMute,
  onAutoplayBlocked,
  onLike,
  onDoubleTapLike,
  onOpenComments,
  onRequestDelete,
  isOwner = false,
  showDetailLink = true,
}) {
  const stageRef = useRef(null)
  const videoRef = useRef(null)
  const tapTimerRef = useRef(null)
  const lastTapRef = useRef({ time: 0, x: 0, y: 0 })
  const burstTimersRef = useRef([])
  const [userPaused, setUserPaused] = useState(false)
  const [isBuffering, setIsBuffering] = useState(false)
  const [hasError, setHasError] = useState(false)
  const [isPlaying, setIsPlaying] = useState(false)
  const [isFullscreen, setIsFullscreen] = useState(false)
  const [isLandscape, setIsLandscape] = useState(false)
  const [heartBursts, setHeartBursts] = useState([])

  const mediaUrl = video?.media?.url

  useEffect(() => {
    const el = videoRef.current
    if (!el) return
    el.muted = isMuted
  }, [isMuted])

  useEffect(() => {
    const el = videoRef.current
    if (!el || !mediaUrl || !shouldLoadMedia) return

    if (isActive && !userPaused) {
      el.muted = isMuted
      const playPromise = el.play()
      if (playPromise && typeof playPromise.catch === 'function') {
        playPromise.catch(() => {
          if (!el.muted) {
            el.muted = true
            onAutoplayBlocked?.()
            el.play().catch(() => {
              setIsPlaying(false)
            })
          } else {
            setIsPlaying(false)
          }
        })
      }
    } else {
      el.pause()
    }
  }, [isActive, userPaused, mediaUrl, shouldLoadMedia, isMuted, onAutoplayBlocked])

  useEffect(() => {
    const timers = burstTimersRef.current
    return () => {
      if (tapTimerRef.current) {
        clearTimeout(tapTimerRef.current)
      }
      for (const timerId of timers) {
        clearTimeout(timerId)
      }
    }
  }, [])

  useEffect(() => {
    const unlockOrientationSafely = () => {
      try {
        window.screen?.orientation?.unlock?.()
      } catch {
        // Ignore if Orientation API unlock is unsupported
      }
    }

    const handleFullscreenChange = () => {
      const fsEl = document.fullscreenElement || document.webkitFullscreenElement || null
      const activeHere = Boolean(stageRef.current && fsEl === stageRef.current)
      setIsFullscreen(activeHere)
      if (!activeHere) {
        unlockOrientationSafely()
      }
    }

    document.addEventListener('fullscreenchange', handleFullscreenChange)
    document.addEventListener('webkitfullscreenchange', handleFullscreenChange)
    return () => {
      document.removeEventListener('fullscreenchange', handleFullscreenChange)
      document.removeEventListener('webkitfullscreenchange', handleFullscreenChange)
      unlockOrientationSafely()
    }
  }, [])

  const handleToggleFullscreen = async (e) => {
    e.stopPropagation()
    const stageEl = stageRef.current
    const videoEl = videoRef.current
    if (!stageEl) return

    const currentFs = document.fullscreenElement || document.webkitFullscreenElement
    if (currentFs === stageEl) {
      try {
        if (document.exitFullscreen) {
          await document.exitFullscreen()
        } else if (document.webkitExitFullscreen) {
          await document.webkitExitFullscreen()
        }
      } catch {
        // Ignore exit fullscreen error
      }
      return
    }

    try {
      if (stageEl.requestFullscreen) {
        await stageEl.requestFullscreen()
      } else if (stageEl.webkitRequestFullscreen) {
        await stageEl.webkitRequestFullscreen()
      } else if (videoEl?.webkitEnterFullscreen) {
        videoEl.webkitEnterFullscreen()
        return
      } else {
        return
      }

      if (isLandscape && window.screen?.orientation?.lock) {
        window.screen.orientation.lock('landscape').catch(() => {
          // Gracefully ignore when device/browser blocks orientation lock
        })
      }
    } catch {
      // Fallback safely if fullscreen request is rejected or unsupported
    }
  }

  const handleTogglePlay = () => {
    const el = videoRef.current
    if (!el || hasError) return
    if (el.paused) {
      setUserPaused(false)
      el.muted = isMuted
      el.play().catch(() => {})
    } else {
      setUserPaused(true)
      el.pause()
    }
  }

  const spawnHeartBurst = (clientX, clientY) => {
    const rect = stageRef.current?.getBoundingClientRect()
    const x = rect ? clientX - rect.left : 180
    const y = rect ? clientY - rect.top : 300
    const burstId = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`

    setHeartBursts((prev) => [...prev.slice(-4), { id: burstId, x, y }])
    const timerId = setTimeout(() => {
      setHeartBursts((prev) => prev.filter((item) => item.id !== burstId))
    }, 750)
    burstTimersRef.current.push(timerId)
  }

  const handleVideoSurfaceClick = (e) => {
    const now = Date.now()
    const { clientX, clientY } = e
    const prev = lastTapRef.current
    const isDoubleTap =
      now - prev.time <= 260 &&
      Math.hypot(clientX - prev.x, clientY - prev.y) <= 48

    if (isDoubleTap) {
      if (tapTimerRef.current) {
        clearTimeout(tapTimerRef.current)
        tapTimerRef.current = null
      }
      lastTapRef.current = { time: 0, x: 0, y: 0 }
      spawnHeartBurst(clientX, clientY)
      if (onDoubleTapLike) {
        onDoubleTapLike(video)
      } else if (!video.likedByMe) {
        onLike?.(video)
      }
      return
    }

    lastTapRef.current = { time: now, x: clientX, y: clientY }
    if (tapTimerRef.current) {
      clearTimeout(tapTimerRef.current)
    }
    tapTimerRef.current = setTimeout(() => {
      tapTimerRef.current = null
      handleTogglePlay()
    }, 240)
  }

  const handleRetryVideo = (e) => {
    e.stopPropagation()
    setHasError(false)
    setIsBuffering(true)
    const el = videoRef.current
    if (el) {
      el.load()
      el.play().catch(() => {})
    }
  }

  const product = video?.product
  const formattedPrice = product ? formatVideoPrice(product.minPrice) : null

  return (
    <div
      ref={stageRef}
      className={`relative flex select-none items-center justify-center overflow-hidden bg-black text-white ${
        isFullscreen
          ? 'h-screen w-screen rounded-none border-0'
          : 'aspect-[9/16] h-[calc(100dvh-9rem)] max-h-[760px] w-full max-w-[420px] rounded-2xl border border-border/50 shadow-2xl'
      }`}
    >
      {/* Video element */}
      {shouldLoadMedia && mediaUrl && !hasError ? (
        <video
          ref={videoRef}
          src={mediaUrl}
          playsInline
          loop
          muted={isMuted}
          preload="metadata"
          onClick={handleVideoSurfaceClick}
          onLoadedMetadata={(e) => {
            const { videoWidth, videoHeight } = e.currentTarget
            setIsLandscape(Boolean(videoWidth && videoHeight && videoWidth > videoHeight))
          }}
          onPlay={() => setIsPlaying(true)}
          onPause={() => setIsPlaying(false)}
          onWaiting={() => setIsBuffering(true)}
          onCanPlay={() => setIsBuffering(false)}
          onPlaying={() => setIsBuffering(false)}
          onError={() => {
            setIsBuffering(false)
            setHasError(true)
          }}
          className="h-full w-full cursor-pointer bg-black object-contain"
        />
      ) : (
        <div
          onClick={handleTogglePlay}
          className="flex h-full w-full flex-col items-center justify-center gap-3 bg-slate-900/95 p-6 text-center"
        >
          {hasError ? (
            <>
              <AlertCircle className="size-10 text-rose-400" aria-hidden="true" />
              <p className="text-sm font-medium text-white/90">Không thể phát video này</p>
              <Button
                type="button"
                size="sm"
                variant="secondary"
                onClick={handleRetryVideo}
                className="cursor-pointer"
              >
                <RefreshCw className="size-3.5" aria-hidden="true" />
                Thử phát lại
              </Button>
            </>
          ) : (
            <Loader2 className="size-8 animate-spin text-white/60" aria-hidden="true" />
          )}
        </div>
      )}

      {/* Top controls: Mute + Detail */}
      <div className="pointer-events-none absolute top-3 right-3 left-3 z-10 flex items-center justify-between">
        <div className="pointer-events-auto flex items-center gap-2">
          <button
            type="button"
            onClick={(e) => {
              e.stopPropagation()
              onToggleMute?.()
            }}
            aria-label={isMuted ? 'Bật âm thanh' : 'Tắt âm thanh'}
            className="flex size-11 cursor-pointer items-center justify-center rounded-full bg-black/45 text-white backdrop-blur-md transition-colors hover:bg-black/65 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
          >
            {isMuted ? (
              <VolumeX className="size-5" aria-hidden="true" />
            ) : (
              <Volume2 className="size-5" aria-hidden="true" />
            )}
          </button>
          {autoplayMutedFallback && isMuted && (
            <button
              type="button"
              onClick={(e) => {
                e.stopPropagation()
                onToggleMute?.()
              }}
              className="cursor-pointer rounded-full bg-black/60 px-3 py-1.5 text-xs font-semibold text-white backdrop-blur-md transition-colors hover:bg-black/80 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
            >
              Nhấn để bật âm thanh
            </button>
          )}
        </div>

        <div className="pointer-events-auto flex items-center gap-2">
          <button
            type="button"
            onClick={handleToggleFullscreen}
            aria-label={isFullscreen ? 'Thoát toàn màn hình' : 'Xem toàn màn hình'}
            className="flex size-11 cursor-pointer items-center justify-center rounded-full bg-black/45 text-white backdrop-blur-md transition-colors hover:bg-black/65 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
          >
            {isFullscreen ? (
              <Minimize2 className="size-4" aria-hidden="true" />
            ) : (
              <Maximize2 className="size-4" aria-hidden="true" />
            )}
          </button>

          {showDetailLink && !isFullscreen && (
            <Link
              to={`/videos/${video.id}`}
              onClick={(e) => e.stopPropagation()}
              aria-label="Mở trang chi tiết video"
              className="flex size-11 items-center justify-center rounded-full bg-black/45 text-white backdrop-blur-md transition-colors hover:bg-black/65 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
            >
              <ExternalLink className="size-4" aria-hidden="true" />
            </Link>
          )}
        </div>
      </div>

      {/* Buffering or Paused center indicator */}
      {isBuffering && !hasError && (
        <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
          <div className="flex size-14 items-center justify-center rounded-full bg-black/50 backdrop-blur-sm">
            <Loader2 className="size-7 animate-spin text-white" aria-hidden="true" />
          </div>
        </div>
      )}

      {!isPlaying && !isBuffering && !hasError && isActive && (
        <button
          type="button"
          onClick={handleVideoSurfaceClick}
          aria-label="Phát video"
          className="absolute inset-0 flex cursor-pointer items-center justify-center bg-black/15 transition-opacity"
        >
          <span className="flex size-16 items-center justify-center rounded-full bg-black/55 text-white backdrop-blur-sm transition-transform hover:scale-105">
            <Play className="ml-1 size-7 fill-current" aria-hidden="true" />
          </span>
        </button>
      )}

      {/* Double-tap heart burst animation */}
      <AnimatePresence>
        {heartBursts.map((burst) => (
          <motion.div
            key={burst.id}
            aria-hidden="true"
            initial={{ opacity: 0, scale: 0.4, y: 0 }}
            animate={{ opacity: [0, 1, 1, 0], scale: [0.4, 1.25, 1.05, 1.35], y: -24 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.7, ease: 'easeOut' }}
            style={{ left: burst.x, top: burst.y }}
            className="pointer-events-none absolute z-20 -translate-x-1/2 -translate-y-1/2"
          >
            <Heart className="size-20 fill-rose-500 text-rose-500 drop-shadow-[0_6px_18px_rgba(244,63,94,0.6)]" />
          </motion.div>
        ))}
      </AnimatePresence>

      {/* Bottom gradient scrim for guaranteed >= 4.5:1 contrast */}
      <div className="pointer-events-none absolute inset-x-0 bottom-0 h-60 bg-gradient-to-t from-black/90 via-black/45 to-transparent" />

      {/* Right-side TikTok action rail */}
      <div
        className="absolute right-3 bottom-5 z-10 flex flex-col items-center gap-4"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Like button */}
        <div className="flex flex-col items-center gap-1">
          <motion.button
            type="button"
            whileTap={{ scale: 0.85 }}
            onClick={() => onLike?.(video)}
            aria-label={video.likedByMe ? 'Bỏ thích video' : 'Thích video'}
            aria-pressed={Boolean(video.likedByMe)}
            className={`flex size-11 cursor-pointer items-center justify-center rounded-full backdrop-blur-md transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white ${
              video.likedByMe
                ? 'bg-rose-500/25 text-rose-500'
                : 'bg-black/45 text-white hover:bg-black/65'
            }`}
          >
            <Heart
              className={`size-6 ${video.likedByMe ? 'fill-rose-500 text-rose-500' : ''}`}
              aria-hidden="true"
            />
          </motion.button>
          <span className="text-xs font-semibold text-white drop-shadow tabular-nums">
            {formatCompactCount(video.likeCount)}
          </span>
        </div>

        {/* Comment button */}
        <div className="flex flex-col items-center gap-1">
          <button
            type="button"
            onClick={() => onOpenComments?.(video)}
            aria-label={`Mở bình luận (${video.commentCount || 0})`}
            className="flex size-11 cursor-pointer items-center justify-center rounded-full bg-black/45 text-white backdrop-blur-md transition-colors hover:bg-black/65 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
          >
            <MessageCircle className="size-6" aria-hidden="true" />
          </button>
          <span className="text-xs font-semibold text-white drop-shadow tabular-nums">
            {formatCompactCount(video.commentCount)}
          </span>
        </div>

        {/* Owner delete button */}
        {isOwner && (
          <button
            type="button"
            onClick={() => onRequestDelete?.(video)}
            aria-label="Xóa video của tôi"
            className="flex size-11 cursor-pointer items-center justify-center rounded-full bg-black/45 text-rose-300 backdrop-blur-md transition-colors hover:bg-rose-600/80 hover:text-white focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
          >
            <Trash2 className="size-5" aria-hidden="true" />
          </button>
        )}
      </div>

      {/* Bottom-left metadata + caption + Product Card */}
      <div
        className="absolute right-16 bottom-4 left-4 z-10 space-y-2.5"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Publisher */}
        <div className="flex items-center gap-2.5">
          {video.publisher?.id != null ? (
            <Link
              to={`/users/${video.publisher.id}`}
              onClick={(e) => e.stopPropagation()}
              aria-label={`Xem trang cá nhân của ${video.publisher.fullName || 'Người dùng SmartShop'}`}
              className="shrink-0 rounded-full transition-opacity hover:opacity-90 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
            >
              {video.publisher?.avatarUrl ? (
                <img
                  src={video.publisher.avatarUrl}
                  alt={video.publisher.fullName || 'Người đăng'}
                  className="size-9 rounded-full border border-white/40 object-cover"
                />
              ) : (
                <span className="flex size-9 items-center justify-center rounded-full border border-white/30 bg-primary text-xs font-bold text-primary-foreground">
                  {getPublisherInitials(video.publisher?.fullName)}
                </span>
              )}
            </Link>
          ) : video.publisher?.avatarUrl ? (
            <img
              src={video.publisher.avatarUrl}
              alt={video.publisher.fullName || 'Người đăng'}
              className="size-9 shrink-0 rounded-full border border-white/40 object-cover"
            />
          ) : (
            <span className="flex size-9 shrink-0 items-center justify-center rounded-full border border-white/30 bg-primary text-xs font-bold text-primary-foreground">
              {getPublisherInitials(video.publisher?.fullName)}
            </span>
          )}
          <div className="min-w-0">
            <div className="flex items-center gap-1.5">
              {video.publisher?.id != null ? (
                <Link
                  to={`/users/${video.publisher.id}`}
                  onClick={(e) => e.stopPropagation()}
                  aria-label={`Xem trang cá nhân của ${video.publisher.fullName || 'Người dùng SmartShop'}`}
                  className="truncate rounded-sm text-sm font-bold text-white drop-shadow hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
                >
                  {video.publisher?.fullName || 'Người dùng SmartShop'}
                </Link>
              ) : (
                <p className="truncate text-sm font-bold text-white drop-shadow">
                  {video.publisher?.fullName || 'Người dùng SmartShop'}
                </p>
              )}
              {isOwner && (
                <span className="rounded-full bg-primary/90 px-2 py-0.5 text-[10px] font-semibold text-primary-foreground">
                  Của bạn
                </span>
              )}
            </div>
            <p className="text-[11px] text-white/75">{formatRelativeTime(video.createdAt)}</p>
          </div>
        </div>

        {/* Caption */}
        {video.caption && (
          <p className="line-clamp-3 text-sm leading-snug text-white/95 drop-shadow">
            {video.caption}
          </p>
        )}

        {/* Compact Product Card */}
        {product && (
          <Link
            to={`/products/${product.id}`}
            className="group flex items-center gap-2.5 rounded-xl border border-white/20 bg-black/60 p-2 backdrop-blur-md transition-colors hover:border-primary/70 hover:bg-black/75 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
          >
            {product.primaryImageUrl ? (
              <img
                src={product.primaryImageUrl}
                alt={product.name}
                className="size-11 shrink-0 rounded-lg bg-white/10 object-cover"
              />
            ) : (
              <span className="flex size-11 shrink-0 items-center justify-center rounded-lg bg-white/10 text-white/80">
                <ShoppingBag className="size-5" aria-hidden="true" />
              </span>
            )}
            <div className="min-w-0 flex-1">
              <p className="truncate text-xs font-semibold text-white group-hover:text-blue-300">
                {product.name}
              </p>
              {formattedPrice && (
                <p className="mt-0.5 text-xs font-bold text-amber-300 tabular-nums">
                  {formattedPrice}
                </p>
              )}
            </div>
            <span className="shrink-0 rounded-lg bg-primary px-2.5 py-1 text-[11px] font-semibold text-primary-foreground">
              Xem SP
            </span>
          </Link>
        )}
      </div>
    </div>
  )
}
