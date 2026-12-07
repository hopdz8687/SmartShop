import { useCallback, useEffect, useRef, useState } from 'react'
import { useReducedMotion } from 'framer-motion'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { AlertCircle, ArrowLeft, RefreshCw } from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { SocialCommentsSection } from '@/features/social/components/SocialCommentsSection'
import { SocialDeletePostDialog } from '@/features/social/components/SocialDeletePostDialog'
import { SocialFeedSkeleton } from '@/features/social/components/SocialFeedSkeleton'
import { SocialPostCard } from '@/features/social/components/SocialPostCard'
import { SocialReportDialog } from '@/features/social/components/SocialReportDialog'
import {
  useDeleteSocialPostMutation,
  useShareSocialPostMutation,
  useSocialPostDetailQuery,
  useToggleSocialReactionMutation,
} from '@/features/social/hooks/useSocialFeed'
import { mapSocialErrorMessage } from '@/features/social/utils/socialFormatters'
import { GuestLoginPromptDialog } from '@/features/video/components/GuestLoginPromptDialog'
import { useAuth } from '@/hooks/useAuth'

export function SocialPostDetailPage() {
  const { postId } = useParams()
  const location = useLocation()
  const navigate = useNavigate()
  const shouldReduceMotion = useReducedMotion()
  const { isAuthenticated, user } = useAuth()
  const [guestPromptAction, setGuestPromptAction] = useState(null)
  const [reportTarget, setReportTarget] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)
  const composerInputRef = useRef(null)
  const handledNavigationKeyRef = useRef(null)

  const detailQuery = useSocialPostDetailQuery(postId)
  const reactionMutation = useToggleSocialReactionMutation()
  const shareMutation = useShareSocialPostMutation()
  const deleteMutation = useDeleteSocialPostMutation()

  const scrollToCommentsSection = useCallback(() => {
    const section = document.getElementById('social-comments-section')
    if (section) {
      section.scrollIntoView({
        behavior: shouldReduceMotion ? 'auto' : 'smooth',
        block: 'start',
      })
    }
    if (isAuthenticated) {
      composerInputRef.current?.focus({ preventScroll: true })
    }
  }, [isAuthenticated, shouldReduceMotion])

  useEffect(() => {
    if (!detailQuery.data) return undefined
    if (!location.state?.scrollToComments) return undefined
    if (handledNavigationKeyRef.current === location.key) return undefined

    const frameId = window.requestAnimationFrame(() => {
      if (handledNavigationKeyRef.current === location.key) return
      handledNavigationKeyRef.current = location.key

      scrollToCommentsSection()

      const { scrollToComments: _ignored, ...restState } = location.state || {}
      const nextState = Object.keys(restState).length > 0 ? restState : null
      navigate(
        { pathname: location.pathname, search: location.search, hash: location.hash },
        { replace: true, state: nextState },
      )
    })

    return () => {
      window.cancelAnimationFrame(frameId)
    }
  }, [
    detailQuery.data,
    location.hash,
    location.key,
    location.pathname,
    location.search,
    location.state,
    navigate,
    scrollToCommentsSection,
  ])

  const handleReportPost = useCallback((post) => {
    if (!post?.id) return
    setReportTarget({
      targetType: 'POST',
      targetId: post.id,
      authorName: post.author?.fullName || 'Người dùng SmartShop',
      contentPreview: post.content || '',
    })
  }, [])

  const handleReportComment = useCallback((comment) => {
    if (!comment?.id) return
    setReportTarget({
      targetType: 'COMMENT',
      targetId: comment.id,
      authorName: comment.author?.fullName || 'Người dùng SmartShop',
      contentPreview: comment.content || '',
    })
  }, [])

  const handleRequestDeletePost = useCallback((post) => {
    if (!post?.id) return
    setDeleteError(null)
    setDeleteTarget(post)
  }, [])

  const handleConfirmDeletePost = useCallback(async () => {
    if (!deleteTarget?.id) return
    setDeleteError(null)
    try {
      await deleteMutation.mutateAsync(deleteTarget.id)
      setDeleteTarget(null)
      navigate('/feed', { replace: true })
    } catch (err) {
      setDeleteError(
        mapSocialErrorMessage(err, 'Không thể xóa bài viết. Vui lòng thử lại.'),
      )
    }
  }, [deleteMutation, deleteTarget, navigate])

  const isNotFound =
    detailQuery.isError &&
    (detailQuery.error?.status === 404 || detailQuery.error?.errorCode === 'POST_NOT_FOUND')

  return (
    <AppShell bleedMobile>
      <div className="min-h-[calc(100dvh-56px)] bg-slate-100 pb-20 md:bg-transparent md:pb-8">
        <div className="mx-auto max-w-[680px] md:px-4 md:pt-4">
          {/* Header quay lại */}
          <div className="sticky top-0 z-20 flex items-center gap-2 border-b border-border bg-card/95 px-3.5 py-2.5 backdrop-blur-xs md:static md:mb-3 md:border-0 md:bg-transparent md:px-0 md:py-0">
            <Link
              to="/feed"
              className="inline-flex items-center gap-1.5 rounded-lg px-2 py-1 text-sm font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
            >
              <ArrowLeft className="h-4 w-4" aria-hidden="true" />
              Quay lại bảng tin
            </Link>
          </div>

          {detailQuery.isLoading ? (
            <SocialFeedSkeleton count={1} />
          ) : isNotFound ? (
            <div className="mx-3.5 mt-3 flex flex-col items-center justify-center rounded-2xl border border-border bg-card px-6 py-14 text-center shadow-xs md:mx-0 md:mt-0">
              <div className="mb-4 flex size-12 items-center justify-center rounded-2xl bg-muted text-muted-foreground">
                <AlertCircle className="size-6" aria-hidden="true" />
              </div>
              <h1 className="text-lg font-bold text-foreground">
                Không tìm thấy bài viết
              </h1>
              <p className="mt-1.5 max-w-md text-sm text-muted-foreground">
                Bài viết này không tồn tại, đã bị tác giả xóa hoặc đang tạm ẩn bởi quản trị viên.
              </p>
              <Button asChild className="mt-6">
                <Link to="/feed">Quay lại bảng tin</Link>
              </Button>
            </div>
          ) : detailQuery.isError ? (
            <div className="px-3.5 pt-3 md:px-0 md:pt-0">
              <Alert variant="destructive" className="rounded-2xl">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Không thể tải bài viết</AlertTitle>
                <AlertDescription className="mt-1 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                  <span>{mapSocialErrorMessage(detailQuery.error)}</span>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => detailQuery.refetch()}
                    className="w-fit cursor-pointer bg-card"
                  >
                    <RefreshCw className="size-3.5" aria-hidden="true" />
                    Thử lại
                  </Button>
                </AlertDescription>
              </Alert>
            </div>
          ) : detailQuery.data ? (
            <>
              <SocialPostCard
                post={detailQuery.data}
                currentUserId={user?.id ?? user?.userId ?? null}
                isAuthenticated={isAuthenticated}
                expandContentByDefault
                isReacting={reactionMutation.isPending}
                isSharing={shareMutation.isPending}
                onRequireAuth={(actionLabel) => setGuestPromptAction(actionLabel)}
                onReact={(vars) => reactionMutation.mutateAsync(vars)}
                onShare={(vars) => shareMutation.mutateAsync(vars)}
                onCommentClick={scrollToCommentsSection}
                onReportPost={handleReportPost}
                onDeletePost={handleRequestDeletePost}
              />

              <SocialCommentsSection
                postId={detailQuery.data.id}
                commentCount={detailQuery.data.commentCount ?? 0}
                isAuthenticated={isAuthenticated}
                currentUserId={user?.id ?? user?.userId ?? null}
                onRequireAuth={(actionLabel) => setGuestPromptAction(actionLabel)}
                onReportComment={handleReportComment}
                composerInputRef={composerInputRef}
              />
            </>
          ) : null}
        </div>
      </div>

      <GuestLoginPromptDialog
        open={Boolean(guestPromptAction)}
        actionLabel={guestPromptAction || 'tương tác với bài viết'}
        onClose={() => setGuestPromptAction(null)}
      />

      <SocialReportDialog
        open={Boolean(reportTarget)}
        target={reportTarget}
        onClose={() => setReportTarget(null)}
      />

      <SocialDeletePostDialog
        open={Boolean(deleteTarget)}
        isDeleting={deleteMutation.isPending}
        errorMessage={deleteError}
        onConfirm={handleConfirmDeletePost}
        onClose={() => {
          if (!deleteMutation.isPending) {
            setDeleteTarget(null)
            setDeleteError(null)
          }
        }}
      />
    </AppShell>
  )
}
