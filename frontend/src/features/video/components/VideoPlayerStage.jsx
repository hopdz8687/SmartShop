import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  ExternalLink,
  Heart,
  Loader2,
  Maximize2,
  MessageCircle,
  Minimize2,
  MoreVertical,
  Play,
  RefreshCw,
  ShoppingBag,
  Trash2,
  Volume2,
  VolumeX,
} from 'lucide-react'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import {
  formatCompactCount,
  formatRelativeTime,
  formatVideoPrice,
  getPublisherInitials,
} from '@/features/video/utils/videoFormatters'

function VideoActionRail({
  video,
  variant = 'mobile',
  isOwner = false,
  isCommentsOpen = false,
  showDetailLink = true,
  onLike,
  onOpenComments,
  onRequestDelete,
}) {
  const navigate = useNavigate()
  const isDesktop = variant === 'desktop'

  const likeBtnClass = isDesktop
    ? `flex h-10 w-10 cursor-pointer items-center justify-center rounded-full border shadow-xs transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring ${
        video.likedByMe
          ? 'border-rose-200 bg-rose-50 text-rose-500 hover:bg-rose-100'
          : 'border-border bg-card text-foreground/80 hover:border-rose-200 hover:text-rose-500'
      }`
    : 'flex h-9 w-9 cursor-pointer items-center justify-center rounded-full bg-black/60 text-white transition-colors hover:bg-black/80 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white'

  const commentBtnClass = isDesktop
    ? `flex h-10 w-10 cursor-pointer items-center justify-center rounded-full border shadow-xs transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring ${
        isCommentsOpen
          ? 'border-blue-200 bg-blue-50 text-blue-600'
          : 'border-border bg-card text-foreground/80 hover:border-blue-200 hover:text-blue-600'
      }`
    : 'flex h-9 w-9 cursor-pointer items-center justify-center rounded-full bg-black/60 text-white transition-colors hover:bg-black/80 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white'

  const moreBtnClass = isDesktop
    ? 'flex h-10 w-10 cursor-pointer items-center justify-center rounded-full border border-border bg-card text-muted-foreground shadow-xs transition-colors hover:bg-muted focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring'
    : 'flex h-9 w-9 cursor-pointer items-center justify-center rounded-full bg-black/60 text-white transition-colors hover:bg-black/80 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white'

  const countClass = isDesktop
    ? 'text-xs font-semibold text-muted-foreground tabular-nums'
    : 'text-[11px] font-semibold text-white [text-shadow:0_1px_2px_rgba(0,0,0,0.85)] tabular-nums'

  return (
    <div
      className={
        isDesktop
          ? 'hidden shrink-0 flex-col items-center gap-3.5 self-end pb-2 md:flex'
          : 'absolute right-2.5 bottom-[calc(1.25rem+env(safe-area-inset-bottom))] z-20 flex flex-col items-center gap-3 md:hidden'
      }
      onClick={(e) => e.stopPropagation()}
    >
      {/* Like */}
      <div className="flex flex-col items-center gap-0.5">
        <button
          type="button"
          onClick={() => onLike?.(video)}
          aria-label={video.likedByMe ? 'Bỏ thích video' : 'Thích video'}
          aria-pressed={Boolean(video.likedByMe)}
          className={likeBtnClass}
        >
          <Heart
            className={`${isDesktop ? 'h-5 w-5' : 'h-5 w-5'} ${
              video.likedByMe ? 'fill-rose-500 text-rose-500' : ''
            }`}
            aria-hidden="true"
          />
        </button>
        <span className={countClass}>{formatCompactCount(video.likeCount)}</span>
      </div>

      {/* Comment */}
      <div className="flex flex-col items-center gap-0.5">
        <button
          type="button"
          onClick={() => onOpenComments?.(video)}
          aria-label={`Bình luận (${video.commentCount || 0})`}
          className={commentBtnClass}
        >
          <MessageCircle className="h-5 w-5" aria-hidden="true" />
        </button>
        <span className={countClass}>{formatCompactCount(video.commentCount)}</span>
      </div>

      {/* More menu (Detail link + Safe Delete) */}
      {(showDetailLink || isOwner) && (
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <button
              type="button"
              aria-label="Tùy chọn video"
              className={moreBtnClass}
            >
              <MoreVertical className="h-5 w-5" aria-hidden="true" />
            </button>
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end" side={isDesktop ? 'right' : 'top'}>
            {showDetailLink && (
              <DropdownMenuItem onSelect={() => navigate(`/videos/${video.id}`)}>
                <ExternalLink aria-hidden="true" />
                <span>Xem chi tiết video</span>
              </DropdownMenuItem>
            )}
            {showDetailLink && isOwner && <DropdownMenuSeparator />}
            {isOwner && (
              <DropdownMenuItem
                variant="destructive"
                onSelect={() => onRequestDelete?.(video)}
              >
                <Trash2 aria-hidden="true" />
                <span>Xóa video này</span>
              </DropdownMenuItem>
            )}
          </DropdownMenuContent>
        </DropdownMenu>
      )}
    </div>
  )
}

export function VideoPlayerStage({
  video,
  isActive,
  shouldLoadMedia = true,
  preloadMode = 'metadata',
  isMuted,
  autoplayMutedFallback = false,
  onToggleMute,
  onAutoplayBlocked,
  onLike,
  onDoubleTapLike,
  onOpenComments,
  onRequestDelete,
  isOwner = false,
  isCommentsOpen = false,
  showDetailLink = true,
  hasMobileTopOverlay = false,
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
  const [captionExpanded, setCaptionExpanded] = useState(false)
  const [heartBursts, setHeartBursts] = useState([])

  const mediaUrl = video?.media?.url
  const posterUrl = video?.media?.thumbnailUrl || video?.media?.posterUrl || null

  useEffect(() => {
    const el = videoRef.current
    if (!el) return
    el.muted = isActive ? isMuted : true
  }, [isActive, isMuted])

  useEffect(() => {
    const el = videoRef.current
    if (!el || !mediaUrl || !shouldLoadMedia) return

    if (isActive && !userPaused) {
      el.muted = isMuted
      const playPromise = el.play()
      if (playPromise && typeof playPromise.catch === 'function') {
        playPromise.catch((err) => {
          if (err?.name === 'AbortError') return
          if (err?.name === 'NotAllowedError' && !el.muted) {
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
      if (!isActive) {
        el.muted = true
        if (el.currentTime > 0) {
          try {
            el.currentTime = 0
          } catch {
            // Ignore seek errors before metadata loads
          }
        }
      }
    }
  }, [isActive, userPaused, mediaUrl, shouldLoadMedia, isMuted, onAutoplayBlocked])

  // Ensure video pauses and mutes on unmount or media URL change
  useEffect(() => {
    const el = videoRef.current
    return () => {
      if (el) {
        el.pause()
        el.muted = true
      }
    }
  }, [mediaUrl])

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
    const videoEl = videoRef.current

    const handleFullscreenChange = () => {
      const fsEl = document.fullscreenElement || document.webkitFullscreenElement || null
      const activeHere = Boolean(stageRef.current && fsEl === stageRef.current)
      setIsFullscreen(activeHere)
      if (!activeHere && videoEl && isActive && !userPaused && videoEl.paused) {
        videoEl.muted = isMuted
        videoEl.play().catch(() => {})
      }
    }

    const handleWebkitBeginFullscreen = () => {
      setIsFullscreen(true)
    }

    const handleWebkitEndFullscreen = () => {
      setIsFullscreen(false)
      if (videoEl && isActive && !userPaused && videoEl.paused) {
        videoEl.muted = isMuted
        videoEl.play().catch(() => {})
      }
    }

    document.addEventListener('fullscreenchange', handleFullscreenChange)
    document.addEventListener('webkitfullscreenchange', handleFullscreenChange)
    videoEl?.addEventListener('webkitbeginfullscreen', handleWebkitBeginFullscreen)
    videoEl?.addEventListener('webkitendfullscreen', handleWebkitEndFullscreen)

    return () => {
      document.removeEventListener('fullscreenchange', handleFullscreenChange)
      document.removeEventListener('webkitfullscreenchange', handleFullscreenChange)
      videoEl?.removeEventListener('webkitbeginfullscreen', handleWebkitBeginFullscreen)
      videoEl?.removeEventListener('webkitendfullscreen', handleWebkitEndFullscreen)
    }
  }, [isActive, isMuted, userPaused, shouldLoadMedia, mediaUrl])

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

    if (videoEl?.webkitDisplayingFullscreen && videoEl?.webkitExitFullscreen) {
      try {
        videoEl.webkitExitFullscreen()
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
      }
    } catch {
      // Fallback safely if fullscreen request is rejected or unsupported
    }
  }

  const handleTogglePlay = () => {
    const el = videoRef.current
    if (!el || hasError) return
    if (autoplayMutedFallback && isMuted) {
      onToggleMute?.()
      el.muted = false
      if (el.paused) {
        setUserPaused(false)
        el.play().catch(() => {})
      }
      return
    }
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
    <div className="relative flex h-full w-full items-center justify-center md:gap-3 lg:gap-4">
      <div
        ref={stageRef}
        className={`relative flex select-none items-center justify-center overflow-hidden bg-black text-white ${
          isFullscreen
            ? 'h-screen w-screen rounded-none border-0'
            : isCommentsOpen
              ? 'h-full w-full rounded-none border-0 md:h-full md:max-h-[760px] md:min-w-[340px] md:max-w-[540px] md:flex-1 md:rounded-2xl md:shadow-2xl'
              : 'h-full w-full rounded-none border-0 md:h-full md:max-h-[760px] md:w-[min(560px,70vw)] md:max-w-[600px] md:rounded-2xl md:shadow-2xl'
        }`}
      >
        {/* Pure Primary Video Element (100% original colors, no filters/overlays) */}
        {shouldLoadMedia && mediaUrl && !hasError ? (
          <video
            ref={videoRef}
            src={mediaUrl}
            poster={posterUrl || undefined}
            playsInline
            loop
            muted={isMuted}
            preload={preloadMode}
            onClick={handleVideoSurfaceClick}
            onPlay={() => setIsPlaying(true)}
            onPause={() => setIsPlaying(false)}
            onWaiting={() => setIsBuffering(true)}
            onCanPlay={() => setIsBuffering(false)}
            onPlaying={() => setIsBuffering(false)}
            onError={() => {
              setIsBuffering(false)
              setHasError(true)
            }}
            className="relative z-10 h-full w-full cursor-pointer object-contain"
          />
        ) : (
          <div
            onClick={handleTogglePlay}
            className="relative z-10 flex h-full w-full flex-col items-center justify-center gap-3 bg-black p-6 text-center"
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
            ) : posterUrl ? (
              <img
                src={posterUrl}
                alt={video.caption || 'SmartShop Video'}
                className="h-full w-full object-contain"
              />
            ) : (
              <Loader2 className="size-7 text-white/50" aria-hidden="true" />
            )}
          </div>
        )}

        {/* Top controls: Mute + Fullscreen */}
        <div
          className={`pointer-events-none absolute inset-x-3 z-20 flex items-center justify-between ${
            hasMobileTopOverlay && !isFullscreen ? 'top-14 md:top-3' : 'top-3'
          }`}
        >
          <div className="pointer-events-auto flex items-center gap-2">
            <button
              type="button"
              onClick={(e) => {
                e.stopPropagation()
                onToggleMute?.()
              }}
              aria-label={isMuted ? 'Bật âm thanh' : 'Tắt âm thanh'}
              className="flex h-8 w-8 cursor-pointer items-center justify-center rounded-full bg-black/60 text-white transition-colors hover:bg-black/80 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
            >
              {isMuted ? (
                <VolumeX className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Volume2 className="h-4 w-4" aria-hidden="true" />
              )}
            </button>
            {autoplayMutedFallback && isMuted && (
              <button
                type="button"
                onClick={(e) => {
                  e.stopPropagation()
                  onToggleMute?.()
                }}
                className="cursor-pointer rounded-full bg-black/75 px-3 py-1 text-xs font-semibold text-white transition-colors hover:bg-black focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
              >
                Nhấn để bật âm thanh
              </button>
            )}
          </div>

          <div className="pointer-events-auto flex items-center gap-2">
            <button
              type="button"
              onClick={handleToggleFullscreen}
              aria-label={isFullscreen ? 'Thoát toàn màn hình' : 'Toàn màn hình'}
              className="flex h-8 w-8 cursor-pointer items-center justify-center rounded-full bg-black/60 text-white transition-colors hover:bg-black/80 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
            >
              {isFullscreen ? (
                <Minimize2 className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Maximize2 className="h-4 w-4" aria-hidden="true" />
              )}
            </button>
          </div>
        </div>

        {/* Buffering or Paused center indicator (flat, no blur, no dark tint) */}
        {isBuffering && !hasError && shouldLoadMedia && (
          <div className="pointer-events-none absolute inset-0 z-20 flex items-center justify-center">
            <div className="flex size-12 items-center justify-center rounded-full bg-black/60">
              <Loader2 className="size-6 text-white" aria-hidden="true" />
            </div>
          </div>
        )}

        {!isPlaying && !isBuffering && !hasError && isActive && (
          <button
            type="button"
            onClick={handleVideoSurfaceClick}
            aria-label="Phát video"
            className="absolute inset-0 z-10 flex cursor-pointer items-center justify-center"
          >
            <span className="flex size-14 items-center justify-center rounded-full bg-black/60 text-white transition-colors hover:bg-black/80">
              <Play className="ml-0.5 size-6 fill-current" aria-hidden="true" />
            </span>
          </button>
        )}

        {/* Double-tap heart burst */}
        <AnimatePresence>
          {heartBursts.map((burst) => (
            <motion.div
              key={burst.id}
              aria-hidden="true"
              initial={{ opacity: 0, y: 0 }}
              animate={{ opacity: [0, 1, 1, 0], y: -24 }}
              exit={{ opacity: 0 }}
              transition={{ duration: 0.65, ease: 'easeOut' }}
              style={{ left: burst.x, top: burst.y }}
              className="pointer-events-none absolute z-30 -translate-x-1/2 -translate-y-1/2"
            >
              <Heart className="size-16 fill-rose-500 text-rose-500" />
            </motion.div>
          ))}
        </AnimatePresence>

        {/* Mobile inside right-side action rail */}
        <VideoActionRail
          video={video}
          variant="mobile"
          isOwner={isOwner}
          isCommentsOpen={isCommentsOpen}
          showDetailLink={showDetailLink}
          onLike={onLike}
          onOpenComments={onOpenComments}
          onRequestDelete={onRequestDelete}
        />

        {/* Bottom-left metadata + caption + Flat Product Card (text-shadow only, no gradient scrim) */}
        <div
          className="pointer-events-none absolute right-14 bottom-[calc(1rem+env(safe-area-inset-bottom))] left-3 z-20 space-y-2 md:right-3"
          onClick={(e) => e.stopPropagation()}
        >
          {/* Publisher */}
          <div className="pointer-events-auto flex items-center gap-2">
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
                    className="h-8 w-8 rounded-full border border-white/40 object-cover"
                  />
                ) : (
                  <span className="flex h-8 w-8 items-center justify-center rounded-full border border-white/30 bg-primary text-xs font-bold text-primary-foreground">
                    {getPublisherInitials(video.publisher?.fullName)}
                  </span>
                )}
              </Link>
            ) : video.publisher?.avatarUrl ? (
              <img
                src={video.publisher.avatarUrl}
                alt={video.publisher.fullName || 'Người đăng'}
                className="h-8 w-8 shrink-0 rounded-full border border-white/40 object-cover"
              />
            ) : (
              <span className="flex h-8 w-8 shrink-0 items-center justify-center rounded-full border border-white/30 bg-primary text-xs font-bold text-primary-foreground">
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
                    className="truncate rounded-sm text-sm font-semibold text-white [text-shadow:0_1px_2px_rgba(0,0,0,0.85)] hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
                  >
                    {video.publisher?.fullName || 'Người dùng SmartShop'}
                  </Link>
                ) : (
                  <span className="truncate text-sm font-semibold text-white [text-shadow:0_1px_2px_rgba(0,0,0,0.85)]">
                    {video.publisher?.fullName || 'Người dùng SmartShop'}
                  </span>
                )}
                {isOwner && (
                  <span className="shrink-0 rounded-full bg-blue-600 px-2 py-0.5 text-[10px] font-semibold text-white">
                    Của bạn
                  </span>
                )}
              </div>
              <p className="text-[11px] text-white/90 [text-shadow:0_1px_2px_rgba(0,0,0,0.85)]">
                {formatRelativeTime(video.createdAt)}
              </p>
            </div>
          </div>

          {/* Caption */}
          {video.caption && (
            <button
              type="button"
              onClick={() => setCaptionExpanded((prev) => !prev)}
              className="pointer-events-auto block w-full cursor-pointer text-left focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
              aria-expanded={captionExpanded}
            >
              <p
                className={`text-xs leading-snug text-white [text-shadow:0_1px_2px_rgba(0,0,0,0.85)] sm:text-sm ${
                  captionExpanded ? '' : 'line-clamp-2'
                }`}
              >
                {video.caption}
              </p>
            </button>
          )}

          {/* Flat Product Card (no backdrop-blur) */}
          {product && (
            <Link
              to={`/products/${product.id}`}
              className="pointer-events-auto group flex items-center gap-2 rounded-xl border border-white/15 bg-neutral-900/85 p-1.5 transition-colors hover:border-blue-400/60 hover:bg-neutral-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-white"
            >
              {product.primaryImageUrl ? (
                <img
                  src={product.primaryImageUrl}
                  alt={product.name}
                  className="h-10 w-10 shrink-0 rounded-lg bg-white object-cover"
                />
              ) : (
                <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-white/15 text-white/80">
                  <ShoppingBag className="h-4 w-4" aria-hidden="true" />
                </span>
              )}
              <div className="min-w-0 flex-1">
                <p className="truncate text-xs font-medium text-white group-hover:text-blue-300">
                  {product.name}
                </p>
                {formattedPrice && (
                  <p className="whitespace-nowrap text-xs font-bold text-amber-300 tabular-nums">
                    {formattedPrice}
                  </p>
                )}
              </div>
              <span className="inline-flex shrink-0 items-center whitespace-nowrap rounded-lg bg-blue-600 px-2 py-1 text-[11px] font-semibold text-white transition-colors group-hover:bg-blue-500">
                Xem SP
              </span>
            </Link>
          )}
        </div>
      </div>

      {/* Desktop outside right-side action rail */}
      <VideoActionRail
        video={video}
        variant="desktop"
        isOwner={isOwner}
        isCommentsOpen={isCommentsOpen}
        showDetailLink={showDetailLink}
        onLike={onLike}
        onOpenComments={onOpenComments}
        onRequestDelete={onRequestDelete}
      />
    </div>
  )
}
