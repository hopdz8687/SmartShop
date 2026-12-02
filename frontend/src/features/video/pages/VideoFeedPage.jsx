import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  AlertCircle,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Clapperboard,
  Film,
  Loader2,
  Plus,
  RefreshCw,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { DeleteVideoDialog } from '@/features/video/components/DeleteVideoDialog'
import { GuestLoginPromptDialog } from '@/features/video/components/GuestLoginPromptDialog'
import { VideoCommentsPanel } from '@/features/video/components/VideoCommentsPanel'
import { VideoFeedSkeleton } from '@/features/video/components/VideoFeedSkeleton'
import { VideoPlayerStage } from '@/features/video/components/VideoPlayerStage'
import {
  useDeleteVideoMutation,
  useToggleLikeMutation,
  useVideoFeed,
} from '@/features/video/hooks/useVideos'
import { useAuth } from '@/hooks/useAuth'

export function VideoFeedPage() {
  const { isAuthenticated, user } = useAuth()
  const feedQuery = useVideoFeed({ size: 6 })
  const toggleLikeMutation = useToggleLikeMutation()
  const deleteVideoMutation = useDeleteVideoMutation()

  const videos = useMemo(
    () => feedQuery.data?.pages?.flatMap((page) => page?.items || []) ?? [],
    [feedQuery.data],
  )

  const [activeIndex, setActiveIndex] = useState(0)
  const [isMuted, setIsMuted] = useState(false)
  const [autoplayMutedFallback, setAutoplayMutedFallback] = useState(false)
  const [mobileCommentsOpen, setMobileCommentsOpen] = useState(false)
  const [guestPromptAction, setGuestPromptAction] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)
  const [deleteNotice, setDeleteNotice] = useState(null)

  const scrollContainerRef = useRef(null)
  const itemRefs = useRef(new Map())

  const roles = user?.roles || []
  const canManageOwnVideos = isAuthenticated && (roles.includes('CUSTOMER') || roles.includes('SELLER'))
  const safeActiveIndex = videos.length > 0 ? Math.min(activeIndex, videos.length - 1) : 0

  // Observe visible video card for single active playback
  useEffect(() => {
    const root = scrollContainerRef.current
    if (!root || videos.length === 0) return undefined

    const observer = new IntersectionObserver(
      (entries) => {
        let bestIdx = null
        let bestRatio = 0
        for (const entry of entries) {
          if (entry.isIntersecting && entry.intersectionRatio >= 0.55 && entry.intersectionRatio > bestRatio) {
            const idx = Number(entry.target.getAttribute('data-video-index'))
            if (!Number.isNaN(idx)) {
              bestRatio = entry.intersectionRatio
              bestIdx = idx
            }
          }
        }
        if (bestIdx !== null) {
          setActiveIndex(bestIdx)
        }
      },
      { root, threshold: [0.55, 0.75] },
    )

    for (const el of itemRefs.current.values()) {
      if (el) observer.observe(el)
    }

    return () => observer.disconnect()
  }, [videos.length])

  // Prefetch next cursor page near end of loaded items
  useEffect(() => {
    if (
      feedQuery.hasNextPage &&
      !feedQuery.isFetchingNextPage &&
      videos.length > 0 &&
      safeActiveIndex >= videos.length - 2
    ) {
      feedQuery.fetchNextPage()
    }
  }, [safeActiveIndex, videos.length, feedQuery])

  const scrollToIndex = useCallback(
    (nextIndex) => {
      if (nextIndex < 0 || nextIndex >= videos.length) return
      const target = itemRefs.current.get(videos[nextIndex].id)
      if (target) {
        target.scrollIntoView({ behavior: 'smooth', block: 'start' })
      }
    },
    [videos],
  )

  // Keyboard Up/Down navigation on desktop when not typing in textarea
  useEffect(() => {
    const handleKeyDown = (event) => {
      const tag = event.target?.tagName?.toLowerCase()
      if (tag === 'textarea' || tag === 'input') return
      if (event.key === 'ArrowDown') {
        event.preventDefault()
        scrollToIndex(safeActiveIndex + 1)
      } else if (event.key === 'ArrowUp') {
        event.preventDefault()
        scrollToIndex(safeActiveIndex - 1)
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [safeActiveIndex, scrollToIndex])

  const activeVideo = videos[safeActiveIndex] ?? null

  const handleLike = (video) => {
    if (!isAuthenticated) {
      setGuestPromptAction('thích video này')
      return
    }
    toggleLikeMutation.mutate({
      videoId: video.id,
      currentlyLiked: Boolean(video.likedByMe),
    })
  }

  const handleDoubleTapLike = (video) => {
    if (!isAuthenticated) {
      setGuestPromptAction('thích video này')
      return
    }
    if (video.likedByMe || toggleLikeMutation.isPending) {
      return
    }
    toggleLikeMutation.mutate({
      videoId: video.id,
      currentlyLiked: false,
    })
  }

  const handleToggleMute = useCallback(() => {
    setAutoplayMutedFallback(false)
    setIsMuted((m) => !m)
  }, [])

  const handleAutoplayBlocked = useCallback(() => {
    setIsMuted(true)
    setAutoplayMutedFallback(true)
  }, [])

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return
    setDeleteError(null)
    try {
      await deleteVideoMutation.mutateAsync(deleteTarget.id)
      setDeleteTarget(null)
      setMobileCommentsOpen(false)
      setDeleteNotice('Đã xóa video vĩnh viễn.')
    } catch (err) {
      setDeleteError(err?.message || 'Không thể xóa video. Vui lòng thử lại.')
    }
  }

  return (
    <AppShell>
      <div className="flex flex-col gap-4">
        {/* Top bar for Video Shopping */}
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <span className="flex size-9 items-center justify-center rounded-xl bg-primary/10 text-primary">
              <Clapperboard className="size-5" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-lg font-bold tracking-tight text-foreground">
                SmartShop Video
              </h1>
              <p className="text-xs text-muted-foreground">
                Khám phá video ngắn & sản phẩm nổi bật
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {canManageOwnVideos && (
              <>
                <Button asChild variant="outline" size="sm" className="cursor-pointer">
                  <Link to="/videos/me">
                    <Film className="size-4" aria-hidden="true" />
                    Video của tôi
                  </Link>
                </Button>
                <Button asChild size="sm" className="cursor-pointer">
                  <Link to="/videos/create">
                    <Plus className="size-4" aria-hidden="true" />
                    Đăng video
                  </Link>
                </Button>
              </>
            )}
          </div>
        </div>

        {deleteNotice && (
          <Alert className="border-emerald-500/40 bg-emerald-500/10 text-emerald-700 dark:text-emerald-400">
            <CheckCircle2 className="size-4" aria-hidden="true" />
            <AlertDescription className="flex items-center justify-between gap-2">
              <span>{deleteNotice}</span>
              <button
                type="button"
                aria-label="Đóng thông báo"
                onClick={() => setDeleteNotice(null)}
                className="cursor-pointer rounded p-1 hover:bg-emerald-500/15"
              >
                <X className="size-3.5" aria-hidden="true" />
              </button>
            </AlertDescription>
          </Alert>
        )}

        {/* Feed Content */}
        {feedQuery.isLoading ? (
          <VideoFeedSkeleton />
        ) : feedQuery.isError ? (
          <div className="flex min-h-[420px] flex-col items-center justify-center rounded-2xl border border-border bg-card p-8 text-center shadow-xs">
            <div className="mb-3 flex size-12 items-center justify-center rounded-full bg-destructive/10 text-destructive">
              <AlertCircle className="size-6" aria-hidden="true" />
            </div>
            <h2 className="text-base font-bold text-foreground">Không thể tải Video Feed</h2>
            <p className="mt-1 max-w-md text-sm text-muted-foreground">
              {feedQuery.error?.message || 'Đã có sự cố kết nối máy chủ. Vui lòng thử lại.'}
            </p>
            <Button
              type="button"
              onClick={() => feedQuery.refetch()}
              className="mt-5 cursor-pointer"
            >
              <RefreshCw className="size-4" aria-hidden="true" />
              Thử tải lại
            </Button>
          </div>
        ) : videos.length === 0 ? (
          <div className="flex min-h-[420px] flex-col items-center justify-center rounded-2xl border border-border bg-card p-8 text-center shadow-xs">
            <div className="mb-3 flex size-12 items-center justify-center rounded-full bg-muted text-muted-foreground">
              <Clapperboard className="size-6" aria-hidden="true" />
            </div>
            <h2 className="text-base font-bold text-foreground">Chưa có video nào</h2>
            <p className="mt-1 max-w-md text-sm text-muted-foreground">
              Hiện tại chưa có video công khai nào trên SmartShop. Hãy quay lại sau nhé!
            </p>
          </div>
        ) : (
          <div className="flex items-start justify-center gap-5">
            {/* Desktop vertical step controls */}
            <div className="hidden h-[calc(100dvh-9rem)] max-h-[760px] flex-col items-center justify-center gap-3 md:flex">
              <Button
                type="button"
                variant="outline"
                size="icon"
                aria-label="Video trước"
                disabled={safeActiveIndex <= 0}
                onClick={() => scrollToIndex(safeActiveIndex - 1)}
                className="size-11 cursor-pointer rounded-full shadow-xs"
              >
                <ChevronUp className="size-5" aria-hidden="true" />
              </Button>
              <span className="text-xs font-semibold text-muted-foreground tabular-nums">
                {safeActiveIndex + 1}/{videos.length}
              </span>
              <Button
                type="button"
                variant="outline"
                size="icon"
                aria-label="Video tiếp theo"
                disabled={safeActiveIndex >= videos.length - 1 && !feedQuery.hasNextPage}
                onClick={() => scrollToIndex(safeActiveIndex + 1)}
                className="size-11 cursor-pointer rounded-full shadow-xs"
              >
                <ChevronDown className="size-5" aria-hidden="true" />
              </Button>
            </div>

            {/* Vertical snap-scroll video stage */}
            <div
              ref={scrollContainerRef}
              className="h-[calc(100dvh-9rem)] max-h-[760px] w-full max-w-[420px] snap-y snap-mandatory overflow-y-auto scroll-smooth rounded-2xl [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
            >
              {videos.map((video, index) => {
                const isActive = index === safeActiveIndex
                const shouldLoadMedia = Math.abs(index - safeActiveIndex) <= 2
                const isOwner = user?.id != null && video.publisher?.id === user.id

                return (
                  <div
                    key={video.id}
                    data-video-index={index}
                    ref={(el) => {
                      if (el) {
                        itemRefs.current.set(video.id, el)
                      } else {
                        itemRefs.current.delete(video.id)
                      }
                    }}
                    className="flex h-[calc(100dvh-9rem)] max-h-[760px] w-full snap-start snap-always items-center justify-center"
                  >
                    <VideoPlayerStage
                      video={video}
                      isActive={isActive}
                      shouldLoadMedia={shouldLoadMedia}
                      isMuted={isMuted}
                      autoplayMutedFallback={autoplayMutedFallback}
                      onToggleMute={handleToggleMute}
                      onAutoplayBlocked={handleAutoplayBlocked}
                      onLike={handleLike}
                      onDoubleTapLike={handleDoubleTapLike}
                      onOpenComments={() => setMobileCommentsOpen(true)}
                      onRequestDelete={(target) => {
                        setDeleteError(null)
                        setDeleteTarget(target)
                      }}
                      isOwner={isOwner}
                    />
                  </div>
                )
              })}

              {feedQuery.isFetchingNextPage && (
                <div className="flex h-20 items-center justify-center text-xs text-muted-foreground">
                  <Loader2 className="mr-2 size-4 animate-spin text-primary" aria-hidden="true" />
                  Đang tải thêm video...
                </div>
              )}

              {!feedQuery.hasNextPage && videos.length > 0 && (
                <div className="flex h-16 items-center justify-center text-xs text-muted-foreground">
                  Bạn đã xem hết tất cả video
                </div>
              )}
            </div>

            {/* Comments Panel (Desktop docked + Mobile bottom sheet) */}
            <VideoCommentsPanel
              videoId={activeVideo?.id}
              commentCount={activeVideo?.commentCount ?? 0}
              mobileOpen={mobileCommentsOpen}
              onCloseMobile={() => setMobileCommentsOpen(false)}
            />
          </div>
        )}
      </div>

      <GuestLoginPromptDialog
        open={Boolean(guestPromptAction)}
        actionLabel={guestPromptAction || 'tương tác với video'}
        onClose={() => setGuestPromptAction(null)}
      />

      <DeleteVideoDialog
        open={Boolean(deleteTarget)}
        isDeleting={deleteVideoMutation.isPending}
        errorMessage={deleteError}
        onConfirm={handleConfirmDelete}
        onClose={() => setDeleteTarget(null)}
      />
    </AppShell>
  )
}
