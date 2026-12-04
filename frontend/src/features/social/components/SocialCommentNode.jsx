import { useMemo, useState } from 'react'
import {
  ChevronDown,
  ChevronUp,
  Flag,
  Loader2,
  MessageSquareReply,
  Pencil,
  RefreshCw,
  Trash2,
} from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { SocialCommentComposer } from '@/features/social/components/SocialCommentComposer'
import {
  flattenCommentPages,
  useCommentRepliesInfiniteQuery,
  useUpdateSocialCommentMutation,
} from '@/features/social/hooks/useSocialComments'
import {
  formatRelativeTime,
  mapSocialErrorMessage,
} from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const MAX_COMMENT_LENGTH = 2000

function getInitials(fullName) {
  if (!fullName || typeof fullName !== 'string') return 'U'
  const parts = fullName.trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return 'U'
  if (parts.length === 1) return parts[0].slice(0, 1).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

export function SocialCommentNode({
  comment,
  postId,
  depth = 0,
  isAuthenticated = false,
  currentUserId = null,
  onRequireAuth,
  onCreateReply,
  isCreatingReply = false,
  onRequestDelete,
  onReportComment,
}) {
  const rawReplies = comment?.replies
  const previewReplies = useMemo(
    () => (Array.isArray(rawReplies) ? rawReplies : []),
    [rawReplies],
  )

  const [avatarFailed, setAvatarFailed] = useState(false)
  const [isReplying, setIsReplying] = useState(false)
  const [isEditing, setIsEditing] = useState(false)
  const [editValue, setEditValue] = useState(comment?.content || '')
  const [editError, setEditError] = useState(null)
  const [isExpanded, setIsExpanded] = useState(() => previewReplies.length > 0)
  const [repliesLoaded, setRepliesLoaded] = useState(false)

  const updateMutation = useUpdateSocialCommentMutation()
  const repliesQuery = useCommentRepliesInfiniteQuery(comment?.id, {
    size: 10,
    enabled: repliesLoaded,
  })

  const author = comment?.author
  const authorName = author?.fullName || 'Người dùng SmartShop'
  const showAvatarImage = Boolean(author?.avatarUrl) && !avatarFailed
  const isOwner =
    currentUserId != null &&
    author?.id != null &&
    String(author.id) === String(currentUserId)

  const directReplyCount = Number(comment?.directReplyCount ?? 0)
  const relativeTime = formatRelativeTime(comment?.createdAt)
  const isEdited = Boolean(comment?.editedAt)

  const displayedReplies = useMemo(() => {
    const paginated = flattenCommentPages(repliesQuery.data)
    if (!repliesLoaded || paginated.length === 0) {
      return previewReplies
    }
    const seen = new Set()
    const merged = []
    for (const item of paginated) {
      const key = String(item.id)
      if (!seen.has(key)) {
        seen.add(key)
        merged.push(item)
      }
    }
    return merged
  }, [previewReplies, repliesLoaded, repliesQuery.data])

  const handleReplyClick = () => {
    if (!isAuthenticated) {
      onRequireAuth?.('trả lời bình luận')
      return
    }
    setIsEditing(false)
    setIsReplying((prev) => !prev)
  }

  const handleEditClick = () => {
    setIsReplying(false)
    setEditValue(comment?.content || '')
    setEditError(null)
    setIsEditing(true)
  }

  const handleEditCancel = () => {
    setIsEditing(false)
    setEditValue(comment?.content || '')
    setEditError(null)
  }

  const handleEditSubmit = async (event) => {
    event.preventDefault()
    setEditError(null)

    const trimmed = editValue.trim()
    if (!trimmed) {
      setEditError('Nội dung bình luận không được để trống.')
      return
    }
    if (trimmed.length > MAX_COMMENT_LENGTH) {
      setEditError(
        `Nội dung bình luận không được vượt quá ${MAX_COMMENT_LENGTH.toLocaleString('vi-VN')} ký tự.`,
      )
      return
    }
    if (trimmed === (comment?.content || '').trim()) {
      setIsEditing(false)
      return
    }

    try {
      await updateMutation.mutateAsync({
        commentId: comment.id,
        postId,
        parentCommentId: comment.parentCommentId ?? null,
        content: trimmed,
      })
      setIsEditing(false)
    } catch (err) {
      setEditError(
        mapSocialErrorMessage(err, 'Không thể cập nhật bình luận. Vui lòng thử lại.'),
      )
    }
  }

  const handleReplySubmit = async (trimmedContent) => {
    await onCreateReply?.({
      parentCommentId: comment.id,
      content: trimmedContent,
    })
    setIsReplying(false)
    setIsExpanded(true)
    setRepliesLoaded(true)
  }

  const handleExpandOrLoadMore = () => {
    if (!isExpanded) {
      setIsExpanded(true)
      if (directReplyCount > previewReplies.length || previewReplies.length === 0) {
        setRepliesLoaded(true)
      }
      return
    }

    if (!repliesLoaded) {
      setRepliesLoaded(true)
      return
    }

    if (repliesQuery.hasNextPage && !repliesQuery.isFetchingNextPage) {
      repliesQuery.fetchNextPage()
    }
  }

  const remainingUnloadedCount = Math.max(
    0,
    directReplyCount - displayedReplies.length,
  )
  const canLoadMoreReplies =
    (!repliesLoaded && remainingUnloadedCount > 0) ||
    (repliesLoaded && Boolean(repliesQuery.hasNextPage))

  const containerIndentClass =
    depth === 0
      ? ''
      : depth <= 2
        ? 'ml-3 border-l-2 border-border/70 pl-3 sm:ml-6 sm:pl-4'
        : 'ml-1 border-l-2 border-border/50 pl-2.5 sm:ml-3 sm:pl-3'

  return (
    <article
      className={cn('space-y-2.5', containerIndentClass)}
      aria-label={`Bình luận của ${authorName}`}
    >
      <div className="flex items-start gap-2.5">
        <div className="relative mt-0.5 flex size-8 shrink-0 items-center justify-center overflow-hidden rounded-full bg-primary/10 text-xs font-semibold text-primary ring-1 ring-border">
          {showAvatarImage ? (
            <img
              src={author.avatarUrl}
              alt={authorName}
              className="size-full object-cover"
              onError={() => setAvatarFailed(true)}
            />
          ) : (
            <span>{getInitials(authorName)}</span>
          )}
        </div>

        <div className="min-w-0 flex-1 space-y-1.5">
          <div className="rounded-2xl bg-muted/50 px-3.5 py-2.5">
            <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5">
              <span className="text-xs font-semibold text-foreground sm:text-sm">
                {authorName}
              </span>
              {relativeTime && (
                <time
                  dateTime={comment?.createdAt}
                  title={comment?.createdAt || undefined}
                  className="text-[11px] text-muted-foreground"
                >
                  {relativeTime}
                </time>
              )}
              {isEdited && (
                <Badge
                  variant="outline"
                  title={comment?.editedAt || undefined}
                  className="h-4 px-1.5 text-[10px] font-normal text-muted-foreground"
                >
                  Đã chỉnh sửa
                </Badge>
              )}
            </div>

            {isEditing ? (
              <form onSubmit={handleEditSubmit} className="mt-2 space-y-2" noValidate>
                <textarea
                  rows={2}
                  maxLength={MAX_COMMENT_LENGTH}
                  disabled={updateMutation.isPending}
                  value={editValue}
                  onChange={(event) => {
                    setEditValue(event.target.value)
                    if (editError) setEditError(null)
                  }}
                  aria-label="Chỉnh sửa nội dung bình luận"
                  className={cn(
                    'flex min-h-[68px] w-full resize-y rounded-xl border border-input bg-background px-3 py-2 text-sm leading-relaxed text-foreground shadow-xs focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-60',
                    editError && 'border-destructive focus-visible:ring-destructive/30',
                  )}
                />
                {editError && (
                  <p role="alert" className="text-xs text-destructive">
                    {editError}
                  </p>
                )}
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <span className="text-[11px] text-muted-foreground tabular-nums">
                    {editValue.length.toLocaleString('vi-VN')}/
                    {MAX_COMMENT_LENGTH.toLocaleString('vi-VN')}
                  </span>
                  <div className="flex items-center gap-2">
                    <Button
                      type="button"
                      variant="ghost"
                      size="xs"
                      disabled={updateMutation.isPending}
                      onClick={handleEditCancel}
                      className="cursor-pointer"
                    >
                      Hủy
                    </Button>
                    <Button
                      type="submit"
                      size="xs"
                      disabled={updateMutation.isPending || !editValue.trim()}
                      className="cursor-pointer"
                    >
                      {updateMutation.isPending ? (
                        <>
                          <Loader2 className="size-3 animate-spin" aria-hidden="true" />
                          Đang lưu...
                        </>
                      ) : (
                        'Lưu'
                      )}
                    </Button>
                  </div>
                </div>
              </form>
            ) : (
              <p className="mt-1 whitespace-pre-wrap break-words text-sm leading-relaxed text-foreground">
                {comment?.content}
              </p>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-1 px-1">
            <Button
              type="button"
              variant="ghost"
              size="xs"
              onClick={handleReplyClick}
              className="h-7 cursor-pointer px-2 text-xs text-muted-foreground hover:text-foreground"
            >
              <MessageSquareReply className="size-3.5" aria-hidden="true" />
              Trả lời
            </Button>

            {isOwner && !isEditing && (
              <>
                <Button
                  type="button"
                  variant="ghost"
                  size="xs"
                  onClick={handleEditClick}
                  className="h-7 cursor-pointer px-2 text-xs text-muted-foreground hover:text-foreground"
                >
                  <Pencil className="size-3" aria-hidden="true" />
                  Sửa
                </Button>
                <Button
                  type="button"
                  variant="ghost"
                  size="xs"
                  onClick={() => onRequestDelete?.(comment)}
                  className="h-7 cursor-pointer px-2 text-xs text-muted-foreground hover:text-destructive"
                >
                  <Trash2 className="size-3" aria-hidden="true" />
                  Xóa
                </Button>
              </>
            )}

            {isAuthenticated && !isOwner && onReportComment && (
              <Button
                type="button"
                variant="ghost"
                size="xs"
                onClick={() => onReportComment(comment)}
                className="h-7 cursor-pointer px-2 text-xs text-muted-foreground hover:text-destructive"
              >
                <Flag className="size-3" aria-hidden="true" />
                Báo cáo
              </Button>
            )}

            {directReplyCount > 0 && (
              <span className="ml-auto text-[11px] text-muted-foreground tabular-nums">
                {directReplyCount} phản hồi
              </span>
            )}
          </div>

          {isReplying && (
            <div className="pt-1">
              <SocialCommentComposer
                mode="reply"
                isAuthenticated={isAuthenticated}
                isSubmitting={isCreatingReply}
                replyToName={authorName}
                autoFocus
                onRequireAuth={onRequireAuth}
                onSubmit={handleReplySubmit}
                onCancel={() => setIsReplying(false)}
              />
            </div>
          )}

          {isExpanded && displayedReplies.length > 0 && (
            <div className="space-y-3 pt-1">
              {displayedReplies.map((reply) => (
                <SocialCommentNode
                  key={reply.id}
                  comment={reply}
                  postId={postId}
                  depth={depth + 1}
                  isAuthenticated={isAuthenticated}
                  currentUserId={currentUserId}
                  onRequireAuth={onRequireAuth}
                  onCreateReply={onCreateReply}
                  isCreatingReply={isCreatingReply}
                  onRequestDelete={onRequestDelete}
                  onReportComment={onReportComment}
                />
              ))}
            </div>
          )}

          {isExpanded && repliesLoaded && repliesQuery.isLoading && (
            <div className="flex items-center gap-2 px-1 py-1 text-xs text-muted-foreground">
              <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
              Đang tải phản hồi...
            </div>
          )}

          {isExpanded && repliesLoaded && repliesQuery.isError && (
            <div className="flex flex-wrap items-center gap-2 px-1 py-1 text-xs text-destructive">
              <span>{mapSocialErrorMessage(repliesQuery.error, 'Không thể tải phản hồi.')}</span>
              <Button
                type="button"
                variant="outline"
                size="xs"
                onClick={() => repliesQuery.refetch()}
                className="cursor-pointer"
              >
                <RefreshCw className="size-3" aria-hidden="true" />
                Thử lại
              </Button>
            </div>
          )}

          {(directReplyCount > 0 || displayedReplies.length > 0) && (
            <div className="flex flex-wrap items-center gap-2 px-1">
              {!isExpanded && directReplyCount > 0 && (
                <Button
                  type="button"
                  variant="ghost"
                  size="xs"
                  onClick={handleExpandOrLoadMore}
                  className="h-7 cursor-pointer px-2 text-xs font-medium text-primary"
                >
                  <ChevronDown className="size-3.5" aria-hidden="true" />
                  Xem {directReplyCount} phản hồi
                </Button>
              )}

              {isExpanded && canLoadMoreReplies && (
                <Button
                  type="button"
                  variant="ghost"
                  size="xs"
                  disabled={repliesQuery.isFetchingNextPage}
                  onClick={handleExpandOrLoadMore}
                  className="h-7 cursor-pointer px-2 text-xs font-medium text-primary"
                >
                  {repliesQuery.isFetchingNextPage ? (
                    <>
                      <Loader2 className="size-3 animate-spin" aria-hidden="true" />
                      Đang tải thêm...
                    </>
                  ) : (
                    <>
                      <ChevronDown className="size-3.5" aria-hidden="true" />
                      {!repliesLoaded && remainingUnloadedCount > 0
                        ? `Xem thêm ${remainingUnloadedCount} phản hồi`
                        : 'Xem thêm phản hồi'}
                    </>
                  )}
                </Button>
              )}

              {isExpanded && displayedReplies.length > 0 && (
                <Button
                  type="button"
                  variant="ghost"
                  size="xs"
                  onClick={() => setIsExpanded(false)}
                  className="h-7 cursor-pointer px-2 text-xs text-muted-foreground"
                >
                  <ChevronUp className="size-3.5" aria-hidden="true" />
                  Thu gọn
                </Button>
              )}
            </div>
          )}
        </div>
      </div>
    </article>
  )
}
