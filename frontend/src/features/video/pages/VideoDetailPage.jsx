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
  const [mobileCommentsOpen, setMobileCommentsOpen] = useState(false)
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
    <AppShell>
      <div className="space-y-4">
        <div className="flex items-center gap-3">
          <Button asChild variant="outline" size="sm" className="cursor-pointer">
            <Link to="/videos">
              <ArrowLeft className="size-4" aria-hidden="true" />
              Quay lại Video Feed
            </Link>
          </Button>
        </div>

        {detailQuery.isLoading ? (
          <VideoFeedSkeleton />
        ) : detailQuery.isError || !video ? (
          <div className="flex min-h-[400px] flex-col items-center justify-center rounded-2xl border border-border bg-card p-8 text-center shadow-xs">
            <div className="mb-3 flex size-12 items-center justify-center rounded-full bg-destructive/10 text-destructive">
              <AlertCircle className="size-6" aria-hidden="true" />
            </div>
            <h1 className="text-base font-bold text-foreground">Không tìm thấy video</h1>
            <p className="mt-1 max-w-md text-sm text-muted-foreground">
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
        ) : (
          <div className="flex items-start justify-center gap-6">
            <VideoPlayerStage
              video={video}
              isActive
              shouldLoadMedia
              isMuted={isMuted}
              autoplayMutedFallback={autoplayMutedFallback}
              onToggleMute={handleToggleMute}
              onAutoplayBlocked={handleAutoplayBlocked}
              onLike={handleLike}
              onDoubleTapLike={handleDoubleTapLike}
              onOpenComments={() => setMobileCommentsOpen(true)}
              onRequestDelete={() => {
                setDeleteError(null)
                setDeleteOpen(true)
              }}
              isOwner={isOwner}
              showDetailLink={false}
            />

            <VideoCommentsPanel
              videoId={video.id}
              commentCount={video.commentCount ?? 0}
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
        open={deleteOpen}
        isDeleting={deleteVideoMutation.isPending}
        errorMessage={deleteError}
        onConfirm={handleConfirmDelete}
        onClose={() => setDeleteOpen(false)}
      />
    </AppShell>
  )
}
