import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  AlertCircle,
  ArrowLeft,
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
import { useMobileCommentsBackHandler } from '@/features/video/hooks/useMobileCommentsBackHandler'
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
  const [desktopCommentsOpen, setDesktopCommentsOpen] = useState(() =>
    typeof window !== 'undefined' ? window.innerWidth >= 1024 : true,
  )
  const {
    mobileCommentsOpen,
    openMobileComments,
    closeMobileComments,
  } = useMobileCommentsBackHandler()
  const [guestPromptAction, setGuestPromptAction] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)
  const [deleteNotice, setDeleteNotice] = useState(null)

  const scrollContainerRef = useRef(null)
  const itemRefs = useRef(new Map())

  const roles = user?.roles || []
  const canManageOwnVideos = isAuthenticated && (roles.includes('CUSTOMER') || roles.includes('SELLER'))
  const safeActiveIndex = videos.length > 0 ? Math.min(activeIndex, videos.length - 1) : 0

  // Observe visible video card for single active playback (threshold >= 0.65)
  useEffect(() => {
    const root = scrollContainerRef.current
    if (!root || videos.length === 0) return undefined

    const observer = new IntersectionObserver(
      (entries) => {
        if (document.fullscreenElement || document.webkitFullscreenElement) {
          return
        }
        let bestIdx = null
        let bestRatio = 0
        for (const entry of entries) {
          if (entry.isIntersecting && entry.intersectionRatio >= 0.65 && entry.intersectionRatio > bestRatio) {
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
      { root, threshold: [0.65, 0.85] },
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

  // Keyboard Up/Down navigation on desktop when not typing in textarea/input
  useEffect(() => {
    const handleKeyDown = (event) => {
      const tag = document.activeElement?.tagName?.toLowerCase()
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

  const handleOpenComments = useCallback(() => {
    if (typeof window !== 'undefined' && window.innerWidth < 768) {
      openMobileComments()
    } else {
      setDesktopCommentsOpen((prev) => !prev)
    }
  }, [openMobileComments])

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return
    setDeleteError(null)
    try {
      await deleteVideoMutation.mutateAsync(deleteTarget.id)
      setDeleteTarget(null)
      closeMobileComments()
      setDeleteNotice('Đã xóa video vĩnh viễn.')
    } catch (err) {
      setDeleteError(err?.message || 'Không thể xóa video. Vui lòng thử lại.')
    }
  }

  return (
    <AppShell fullViewport hideMobileHeader>
      <div className="fixed inset-0 flex h-dvh w-full flex-col overflow-hidden bg-black md:static md:inset-auto md:h-[calc(100dvh-56px)] md:bg-slate-50 dark:md:bg-background">
        {/* 1. DESKTOP TOP BAR (mỏng gọn h-12 — ẩn hoàn toàn trên Mobile) */}
        <div className="hidden h-12 shrink-0 items-center justify-between border-b border-border bg-card px-5 md:flex">
          <div className="flex items-center gap-2.5">
            <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-blue-50 text-blue-600 dark:bg-primary/15 dark:text-primary">
              <Film className="h-4 w-4" aria-hidden="true" />
            </div>
            <h1 className="text-sm font-bold text-foreground">
              SmartShop Video
            </h1>
          </div>

          {/* Tab chuyển chế độ dạng Segmented Pill */}
          <nav
            aria-label="Chế độ xem video"
            className="flex items-center rounded-full bg-muted p-1"
          >
            <span className="rounded-full bg-card px-4 py-1 text-xs font-semibold text-primary shadow-xs">
              Khám phá
            </span>
            {canManageOwnVideos && (
              <Link
                to="/videos/me"
                className="rounded-full px-4 py-1 text-xs font-semibold text-muted-foreground transition-all hover:text-foreground"
              >
                Video của tôi
              </Link>
            )}
          </nav>

          <div className="flex min-w-[120px] items-center justify-end">
            {canManageOwnVideos && (
              <Link
                to="/videos/create"
                className="inline-flex items-center gap-1.5 rounded-xl bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white shadow-xs transition-colors hover:bg-blue-700"
              >
                <Plus className="h-4 w-4" aria-hidden="true" />
                Đăng video
              </Link>
            )}
          </div>
        </div>

        {/* MOBILE FLOATING TOP BAR (nút Back trái + pill giữa + nút Đăng phải) */}
        <div className="pointer-events-none absolute inset-x-3 top-3 z-30 flex items-center justify-between gap-2 md:hidden">
          <Link
            to="/products"
            aria-label="Về trang sản phẩm"
            className="pointer-events-auto flex h-9 w-9 shrink-0 items-center justify-center rounded-full border border-white/15 bg-black/60 text-white transition-colors hover:bg-black/80"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
          </Link>

          <div className="pointer-events-auto flex items-center rounded-full border border-white/15 bg-black/60 p-0.5">
            <span className="rounded-full bg-white px-3 py-1 text-xs font-semibold text-slate-900">
              Khám phá
            </span>
            {canManageOwnVideos && (
              <Link
                to="/videos/me"
                className="rounded-full px-3 py-1 text-xs font-semibold text-white/85 transition-colors hover:text-white"
              >
                Của tôi
              </Link>
            )}
          </div>

          {canManageOwnVideos ? (
            <Link
              to="/videos/create"
              className="pointer-events-auto inline-flex h-9 shrink-0 items-center gap-1 rounded-full border border-white/15 bg-blue-600 px-3 text-xs font-semibold text-white transition-colors hover:bg-blue-700"
            >
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              Đăng
            </Link>
          ) : (
            <div className="w-9 shrink-0" />
          )}
        </div>

        {/* Delete Success Toast */}
        {deleteNotice && (
          <div className="pointer-events-none absolute inset-x-4 top-14 z-30 flex justify-center">
            <Alert className="pointer-events-auto max-w-md border-emerald-500/40 bg-card text-emerald-700 shadow-lg dark:text-emerald-400">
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
          </div>
        )}

        {/* 2. KHU VỰC CHÍNH (VIDEO STAGE + DESKTOP COMMENT PANEL) */}
        {feedQuery.isLoading ? (
          <div className="flex min-h-0 flex-1 overflow-hidden">
            <VideoFeedSkeleton />
          </div>
        ) : feedQuery.isError ? (
          <div className="flex flex-1 items-center justify-center p-4">
            <div className="flex max-w-md flex-col items-center justify-center rounded-2xl border border-border bg-card p-8 text-center shadow-xs">
              <div className="mb-3 flex size-12 items-center justify-center rounded-full bg-destructive/10 text-destructive">
                <AlertCircle className="size-6" aria-hidden="true" />
              </div>
              <h2 className="text-base font-bold text-foreground">Không thể tải Video Feed</h2>
              <p className="mt-1 text-sm text-muted-foreground">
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
          </div>
        ) : videos.length === 0 ? (
          <div className="flex flex-1 items-center justify-center p-4">
            <div className="flex max-w-md flex-col items-center justify-center rounded-2xl border border-border bg-card p-8 text-center shadow-xs">
              <div className="mb-3 flex size-12 items-center justify-center rounded-full bg-muted text-muted-foreground">
                <Clapperboard className="size-6" aria-hidden="true" />
              </div>
              <h2 className="text-base font-bold text-foreground">Chưa có video nào</h2>
              <p className="mt-1 text-sm text-muted-foreground">
                Hiện tại chưa có video công khai nào trên SmartShop. Hãy quay lại sau nhé!
              </p>
            </div>
          </div>
        ) : (
          <div className="flex min-h-0 flex-1 overflow-hidden md:mx-auto md:w-full md:max-w-[1080px] md:items-center md:justify-center md:gap-3 md:px-4 md:py-3 lg:gap-4">
            {/* Cụm chuyển video lên/xuống (chỉ Desktop) */}
            <div className="hidden shrink-0 flex-col items-center gap-2 rounded-full border border-border bg-card px-1.5 py-2 shadow-xs md:flex">
              <button
                type="button"
                onClick={() => scrollToIndex(safeActiveIndex - 1)}
                disabled={safeActiveIndex <= 0}
                aria-label="Video trước"
                className="flex h-8 w-8 cursor-pointer items-center justify-center rounded-full text-foreground/80 transition-colors hover:bg-muted disabled:cursor-not-allowed disabled:opacity-30"
              >
                <ChevronUp className="h-5 w-5" aria-hidden="true" />
              </button>
              <span className="text-[11px] font-semibold text-muted-foreground tabular-nums">
                {safeActiveIndex + 1}/{videos.length}
              </span>
              <button
                type="button"
                onClick={() => scrollToIndex(safeActiveIndex + 1)}
                disabled={safeActiveIndex >= videos.length - 1 && !feedQuery.hasNextPage}
                aria-label="Video tiếp theo"
                className="flex h-8 w-8 cursor-pointer items-center justify-center rounded-full text-foreground/80 transition-colors hover:bg-muted disabled:cursor-not-allowed disabled:opacity-30"
              >
                <ChevronDown className="h-5 w-5" aria-hidden="true" />
              </button>
            </div>

            {/* Native CSS Scroll Snap container (Mobile full-bleed, Desktop fluid center) */}
            <div
              ref={scrollContainerRef}
              className={`h-dvh w-full snap-y snap-mandatory overscroll-y-contain scroll-smooth [scrollbar-width:none] md:h-full md:max-h-[760px] [&::-webkit-scrollbar]:hidden ${
                mobileCommentsOpen
                  ? 'overflow-hidden md:overflow-y-auto'
                  : 'overflow-y-scroll md:overflow-y-auto'
              } ${
                desktopCommentsOpen
                  ? 'md:min-w-[390px] md:max-w-[600px] md:flex-1'
                  : 'md:w-[min(620px,76vw)] md:max-w-[660px]'
              }`}
            >
              {videos.map((video, index) => {
                const isActive = index === safeActiveIndex
                const shouldLoadMedia = Math.abs(index - safeActiveIndex) <= 1
                const preloadMode = index === safeActiveIndex ? 'auto' : 'metadata'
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
                    className="flex h-dvh w-full shrink-0 snap-start snap-always items-center justify-center bg-black md:h-full md:bg-transparent"
                  >
                    <VideoPlayerStage
                      video={video}
                      isActive={isActive}
                      shouldLoadMedia={shouldLoadMedia}
                      preloadMode={preloadMode}
                      isMuted={isMuted}
                      autoplayMutedFallback={autoplayMutedFallback}
                      onToggleMute={handleToggleMute}
                      onAutoplayBlocked={handleAutoplayBlocked}
                      onLike={handleLike}
                      onDoubleTapLike={handleDoubleTapLike}
                      onOpenComments={handleOpenComments}
                      onRequestDelete={(target) => {
                        setDeleteError(null)
                        setDeleteTarget(target)
                      }}
                      isOwner={isOwner}
                      isCommentsOpen={desktopCommentsOpen}
                      hasMobileTopOverlay
                    />
                  </div>
                )
              })}

              {feedQuery.isFetchingNextPage && (
                <div className="flex h-20 items-center justify-center text-xs text-white/70 md:text-muted-foreground">
                  <Loader2 className="mr-2 size-4 animate-spin text-primary" aria-hidden="true" />
                  Đang tải thêm video...
                </div>
              )}

              {!feedQuery.hasNextPage && videos.length > 0 && (
                <div className="flex h-16 items-center justify-center text-xs text-white/70 md:text-muted-foreground">
                  Bạn đã xem hết tất cả video
                </div>
              )}
            </div>

            {/* 3. DESKTOP COMMENT TOGGLE PANEL + 4. MOBILE BOTTOM SHEET */}
            <VideoCommentsPanel
              videoId={activeVideo?.id}
              commentCount={activeVideo?.commentCount ?? 0}
              desktopOpen={desktopCommentsOpen}
              onCloseDesktop={() => setDesktopCommentsOpen(false)}
              mobileOpen={mobileCommentsOpen}
              onCloseMobile={closeMobileComments}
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
