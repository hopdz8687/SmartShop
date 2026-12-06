import { useCallback, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQueryClient } from '@tanstack/react-query'
import { AlertCircle, CheckCircle2, Loader2, RefreshCw } from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { profileKeys } from '@/features/profile/hooks/useProfile'
import { SocialDeletePostDialog } from '@/features/social/components/SocialDeletePostDialog'
import { SocialEmptyState } from '@/features/social/components/SocialEmptyState'
import { SocialFeedSkeleton } from '@/features/social/components/SocialFeedSkeleton'
import { SocialPostCard } from '@/features/social/components/SocialPostCard'
import { SocialReportDialog } from '@/features/social/components/SocialReportDialog'
import {
  flattenSocialFeedPages,
  useDeleteSocialPostMutation,
  useShareSocialPostMutation,
  useSocialFeedInfiniteQuery,
  useToggleSocialReactionMutation,
} from '@/features/social/hooks/useSocialFeed'
import { mapSocialErrorMessage } from '@/features/social/utils/socialFormatters'
import { GuestLoginPromptDialog } from '@/features/video/components/GuestLoginPromptDialog'
import { useAuth } from '@/hooks/useAuth'

export function ProfilePostsTab({ userId, profile }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const { isAuthenticated, user } = useAuth()

  const numericUserId = Number(userId)
  const authorUserId =
    Number.isInteger(numericUserId) && numericUserId > 0 ? numericUserId : null

  const [guestPromptAction, setGuestPromptAction] = useState(null)
  const [reportTarget, setReportTarget] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)
  const [deleteSuccessMessage, setDeleteSuccessMessage] = useState(null)

  const feedQuery = useSocialFeedInfiniteQuery({
    sort: 'LATEST',
    size: 10,
    authorUserId,
  })
  const reactionMutation = useToggleSocialReactionMutation()
  const shareMutation = useShareSocialPostMutation()
  const deleteMutation = useDeleteSocialPostMutation()

  const posts = useMemo(() => flattenSocialFeedPages(feedQuery.data), [feedQuery.data])

  const handleReact = (vars) => reactionMutation.mutateAsync(vars)
  const handleShare = (vars) => shareMutation.mutateAsync(vars)

  const handleAuthorClick = useCallback(
    (targetAuthorId) => {
      if (!targetAuthorId || Number(targetAuthorId) === authorUserId) return
      navigate(`/users/${targetAuthorId}`)
    },
    [authorUserId, navigate],
  )

  const handleReportPost = useCallback((post) => {
    if (!post?.id) return
    setReportTarget({
      targetType: 'POST',
      targetId: post.id,
      authorName: post.author?.fullName || 'Người dùng SmartShop',
      contentPreview: post.content || '',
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
      setDeleteSuccessMessage('Đã xóa bài viết thành công.')
      if (authorUserId) {
        queryClient.invalidateQueries({ queryKey: profileKeys.detail(authorUserId) })
      }
    } catch (err) {
      setDeleteError(
        mapSocialErrorMessage(err, 'Không thể xóa bài viết. Vui lòng thử lại.'),
      )
    }
  }, [authorUserId, deleteMutation, deleteTarget, queryClient])

  const reactingPostId = reactionMutation.isPending ? reactionMutation.variables?.postId : null
  const sharingPostId = shareMutation.isPending ? shareMutation.variables?.postId : null

  return (
    <div className="mx-auto max-w-2xl space-y-4">
      {deleteSuccessMessage && (
        <Alert className="border-emerald-200 bg-emerald-50 text-emerald-900">
          <CheckCircle2 className="size-4 text-emerald-600" aria-hidden="true" />
          <AlertDescription className="text-xs text-current/90">
            {deleteSuccessMessage}
          </AlertDescription>
        </Alert>
      )}

      {feedQuery.isLoading ? (
        <SocialFeedSkeleton />
      ) : feedQuery.isError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertTitle>Không thể tải danh sách bài đăng</AlertTitle>
          <AlertDescription className="mt-2 flex flex-col gap-3">
            <span>
              {mapSocialErrorMessage(
                feedQuery.error,
                'Đã xảy ra lỗi khi tải bài đăng công khai. Vui lòng thử lại.',
              )}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => feedQuery.refetch()}
              className="w-fit cursor-pointer bg-card"
            >
              <RefreshCw className="size-3.5" aria-hidden="true" />
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : posts.length === 0 ? (
        <SocialEmptyState
          title="Chưa có bài đăng công khai"
          description="Người dùng chưa có bài đăng công khai nào."
          actionLabel={profile?.isOwnProfile ? 'Đăng bài viết' : null}
          actionTo={profile?.isOwnProfile ? '/feed/create' : null}
        />
      ) : (
        <div className="space-y-4">
          {posts.map((post) => (
            <SocialPostCard
              key={post.id}
              post={post}
              currentUserId={user?.id}
              isAuthenticated={isAuthenticated}
              isReacting={String(reactingPostId) === String(post.id)}
              isSharing={String(sharingPostId) === String(post.id)}
              onAuthorClick={handleAuthorClick}
              onRequireAuth={(actionLabel) => setGuestPromptAction(actionLabel)}
              onReact={handleReact}
              onShare={handleShare}
              onReportPost={handleReportPost}
              onDeletePost={handleRequestDeletePost}
            />
          ))}

          {feedQuery.hasNextPage && (
            <div className="flex justify-center pt-2">
              <Button
                type="button"
                variant="outline"
                disabled={feedQuery.isFetchingNextPage}
                onClick={() => {
                  if (!feedQuery.isFetchingNextPage) {
                    feedQuery.fetchNextPage()
                  }
                }}
                className="min-w-44 cursor-pointer rounded-xl bg-card"
              >
                {feedQuery.isFetchingNextPage ? (
                  <>
                    <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                    Đang tải thêm...
                  </>
                ) : (
                  'Xem thêm bài viết'
                )}
              </Button>
            </div>
          )}
        </div>
      )}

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
    </div>
  )
}
