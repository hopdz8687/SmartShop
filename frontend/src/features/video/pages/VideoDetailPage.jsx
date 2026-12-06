import { useCallback, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { AlertCircle, ArrowLeft, RefreshCw } from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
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
  useVideoDetail,
} from '@/features/video/hooks/useVideos'
import { useAuth } from '@/hooks/useAuth'

export function VideoDetailPage() {
  const { videoId } = useParams()
  const navigate = useNavigate()
  const { isAuthenticated, user } = useAuth()

  const detailQuery = useVideoDetail(videoId)
  const toggleLikeMutation = useToggleLikeMutation()
  const deleteVideoMutation = useDeleteVideoMutation()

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
  const [deleteOpen, setDeleteOpen] = useState(false)
  const [deleteError, setDeleteError] = useState(null)

  const video = detailQuery.data
  const isOwner = user?.id != null && video?.publisher?.id === user.id

  const handleLike = (target) => {
    if (!isAuthenticated) {
      setGuestPromptAction('thích video này')
      return
    }
    toggleLikeMutation.mutate({
      videoId: target.id,
      currentlyLiked: Boolean(target.likedByMe),
    })
  }

  const handleDoubleTapLike = (target) => {
    if (!isAuthenticated) {
      setGuestPromptAction('thích video này')
      return
    }
    if (target.likedByMe || toggleLikeMutation.isPending) {
      return
    }
    toggleLikeMutation.mutate({
      videoId: target.id,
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
    if (!video) return
    setDeleteError(null)
    try {
      await deleteVideoMutation.mutateAsync(video.id)
      setDeleteOpen(false)
      navigate('/videos', { replace: true })
    } catch (err) {
      setDeleteError(err?.message || 'Không thể xóa video. Vui lòng thử lại.')
    }
  }

  return (
    <AppShell fullViewport hideMobileHeader>
      <div className="fixed inset-0 flex h-dvh w-full flex-col overflow-hidden bg-black md:static md:inset-auto md:h-[calc(100dvh-56px)] md:bg-slate-50 dark:md:bg-background">
        <div className="hidden h-12 shrink-0 items-center gap-3 border-b border-border bg-card px-5 md:flex">
          <Button asChild variant="outline" size="sm" className="cursor-pointer rounded-full">
            <Link to="/videos">
              <ArrowLeft className="size-4" aria-hidden="true" />
              Quay lại Video Feed
            </Link>
          </Button>
        </div>

        <div className="pointer-events-none absolute top-3 left-3 z-30 md:hidden">
          <Link
            to="/videos"
            className="pointer-events-auto inline-flex items-center gap-1.5 rounded-full border border-white/15 bg-black/60 px-3 py-1.5 text-xs font-semibold text-white transition-colors hover:bg-black/80"
          >
            <ArrowLeft className="size-3.5" aria-hidden="true" />
            Video Feed
          </Link>
        </div>

        {detailQuery.isLoading ? (
          <div className="flex min-h-0 flex-1 overflow-hidden">
            <VideoFeedSkeleton />
          </div>
        ) : detailQuery.isError || !video ? (
          <div className="flex flex-1 items-center justify-center p-4">
            <div className="flex max-w-md flex-col items-center justify-center rounded-2xl border border-border bg-card p-8 text-center shadow-xs">
              <div className="mb-3 flex size-12 items-center justify-center rounded-full bg-destructive/10 text-destructive">
                <AlertCircle className="size-6" aria-hidden="true" />
              </div>
              <h1 className="text-base font-bold text-foreground">Không tìm thấy video</h1>
              <p className="mt-1 text-sm text-muted-foreground">
                {detailQuery.error?.message || 'Video này có thể đã bị xóa hoặc không còn tồn tại.'}
              </p>
              <div className="mt-5 flex gap-2">
                <Button type="button" variant="outline" onClick={() => detailQuery.refetch()} className="cursor-pointer">
                  <RefreshCw className="size-4" aria-hidden="true" />
                  Thử lại
                </Button>
                <Button asChild className="cursor-pointer">
                  <Link to="/videos">Về Video Feed</Link>
                </Button>
              </div>
            </div>
          </div>
        ) : (
          <div className="flex min-h-0 flex-1 overflow-hidden md:mx-auto md:w-full md:max-w-[1080px] md:items-center md:justify-center md:gap-3 md:px-4 md:py-3 lg:gap-4">
            <div
              className={`flex h-full min-h-0 w-full items-center justify-center overflow-hidden md:max-h-[760px] ${
                desktopCommentsOpen
                  ? 'md:min-w-[390px] md:max-w-[600px] md:flex-1'
                  : 'md:w-[min(620px,76vw)] md:max-w-[660px]'
              }`}
            >
              <VideoPlayerStage
                video={video}
                isActive
                shouldLoadMedia
                preloadMode="auto"
                isMuted={isMuted}
                autoplayMutedFallback={autoplayMutedFallback}
                onToggleMute={handleToggleMute}
                onAutoplayBlocked={handleAutoplayBlocked}
                onLike={handleLike}
                onDoubleTapLike={handleDoubleTapLike}
                onOpenComments={handleOpenComments}
                onRequestDelete={() => {
                  setDeleteError(null)
                  setDeleteOpen(true)
                }}
                isOwner={isOwner}
                isCommentsOpen={desktopCommentsOpen}
                showDetailLink={false}
                hasMobileTopOverlay
              />
            </div>

            <VideoCommentsPanel
              videoId={video.id}
              commentCount={video.commentCount ?? 0}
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
        open={deleteOpen}
        isDeleting={deleteVideoMutation.isPending}
        errorMessage={deleteError}
        onConfirm={handleConfirmDelete}
        onClose={() => setDeleteOpen(false)}
      />
    </AppShell>
  )
}
