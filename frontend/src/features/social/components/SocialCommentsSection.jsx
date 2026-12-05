import { useMemo, useState } from 'react'
import { AlertCircle, Loader2, MessageCircle, RefreshCw } from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { SocialCommentComposer } from '@/features/social/components/SocialCommentComposer'
import { SocialCommentNode } from '@/features/social/components/SocialCommentNode'
import { SocialDeleteCommentDialog } from '@/features/social/components/SocialDeleteCommentDialog'
import {
  flattenCommentPages,
  useCreateSocialCommentMutation,
  useDeleteSocialCommentMutation,
  useRootCommentsInfiniteQuery,
} from '@/features/social/hooks/useSocialComments'
import { mapSocialErrorMessage } from '@/features/social/utils/socialFormatters'

export function SocialCommentsSection({
  postId,
  commentCount = 0,
  isAuthenticated = false,
  currentUserId = null,
  onRequireAuth,
  onReportComment,
  composerInputRef = null,
}) {
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)

  const rootQuery = useRootCommentsInfiniteQuery(postId, {
    size: 10,
    replyLimit: 2,
  })
  const createMutation = useCreateSocialCommentMutation()
  const deleteMutation = useDeleteSocialCommentMutation()

  const rootComments = useMemo(
    () => flattenCommentPages(rootQuery.data),
    [rootQuery.data],
  )

  const handleCreateRootComment = async (payload) => {
    const normalized =
      typeof payload === 'string'
        ? { content: payload, mediaIds: [] }
        : payload || { content: '', mediaIds: [] }
    await createMutation.mutateAsync({
      postId,
      content: normalized.content,
      parentCommentId: null,
      mediaIds: normalized.mediaIds || [],
    })
  }

  const handleCreateReply = async ({ parentCommentId, content, mediaIds = [] }) => {
    await createMutation.mutateAsync({
      postId,
      content,
      parentCommentId,
      mediaIds,
    })
  }

  const handleRequestDelete = (comment) => {
    setDeleteError(null)
    setDeleteTarget(comment)
  }

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return
    setDeleteError(null)
    try {
      await deleteMutation.mutateAsync({
        commentId: deleteTarget.id,
        postId,
        parentCommentId: deleteTarget.parentCommentId ?? null,
      })
      setDeleteTarget(null)
    } catch (err) {
      setDeleteError(
        mapSocialErrorMessage(err, 'Không thể xóa bình luận. Vui lòng thử lại.'),
      )
    }
  }

  return (
    <section
      id="social-comments-section"
      aria-label="Khu vực bình luận"
      className="scroll-mt-20 space-y-5 rounded-2xl border border-border bg-card p-4 shadow-xs sm:p-5"
    >
      <div className="flex items-center justify-between gap-2 border-b border-border/60 pb-3">
        <div className="flex items-center gap-2 text-sm font-semibold text-foreground sm:text-base">
          <MessageCircle className="size-4 text-primary" aria-hidden="true" />
          <span>Bình luận ({commentCount ?? 0})</span>
        </div>
      </div>

      <SocialCommentComposer
        mode="root"
        isAuthenticated={isAuthenticated}
        isSubmitting={createMutation.isPending}
        inputRef={composerInputRef}
        onRequireAuth={onRequireAuth}
        onSubmit={handleCreateRootComment}
      />

      {rootQuery.isLoading ? (
        <div className="space-y-4 pt-2">
          {Array.from({ length: 3 }).map((_, idx) => (
            <div key={idx} className="flex items-start gap-2.5">
              <Skeleton className="size-8 shrink-0 rounded-full" />
              <div className="flex-1 space-y-2">
                <Skeleton className="h-16 w-full rounded-2xl" />
                <Skeleton className="h-4 w-32" />
              </div>
            </div>
          ))}
        </div>
      ) : rootQuery.isError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertTitle>Không thể tải bình luận</AlertTitle>
          <AlertDescription className="mt-1 flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
            <span>
              {mapSocialErrorMessage(
                rootQuery.error,
                'Đã xảy ra lỗi khi tải danh sách bình luận.',
              )}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => rootQuery.refetch()}
              className="w-fit cursor-pointer bg-card"
            >
              <RefreshCw className="size-3.5" aria-hidden="true" />
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : rootComments.length === 0 ? (
        <div className="rounded-xl border border-dashed border-border bg-muted/20 px-4 py-8 text-center text-sm text-muted-foreground">
          Chưa có bình luận nào. Hãy là người đầu tiên chia sẻ cảm nhận!
        </div>
      ) : (
        <div className="space-y-4">
          {rootComments.map((comment) => (
            <SocialCommentNode
              key={comment.id}
              comment={comment}
              postId={postId}
              depth={0}
              isAuthenticated={isAuthenticated}
              currentUserId={currentUserId}
              onRequireAuth={onRequireAuth}
              onCreateReply={handleCreateReply}
              isCreatingReply={createMutation.isPending}
              onRequestDelete={handleRequestDelete}
              onReportComment={onReportComment}
            />
          ))}

          {rootQuery.hasNextPage && (
            <div className="flex justify-center pt-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={rootQuery.isFetchingNextPage}
                onClick={() => rootQuery.fetchNextPage()}
                className="cursor-pointer"
              >
                {rootQuery.isFetchingNextPage ? (
                  <>
                    <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                    Đang tải thêm bình luận...
                  </>
                ) : (
                  'Xem thêm bình luận'
                )}
              </Button>
            </div>
          )}
        </div>
      )}

      <SocialDeleteCommentDialog
        open={Boolean(deleteTarget)}
        isDeleting={deleteMutation.isPending}
        errorMessage={deleteError}
        onConfirm={handleConfirmDelete}
        onClose={() => {
          if (!deleteMutation.isPending) {
            setDeleteTarget(null)
            setDeleteError(null)
          }
        }}
      />
    </section>
  )
}
