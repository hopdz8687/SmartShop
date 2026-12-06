import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  ChevronDown,
  ChevronUp,
  Heart,
  Loader2,
  MessageSquareReply,
  RefreshCw,
  Trash2,
} from 'lucide-react'
import { Button } from '@/components/ui/button'
import { useVideoCommentRepliesInfiniteQuery } from '@/features/video/hooks/useVideos'
import {
  formatCompactCount,
  formatRelativeTime,
  getPublisherInitials,
} from '@/features/video/utils/videoFormatters'
import { cn } from '@/lib/utils'

function CommentMediaPreview({ media }) {
  if (!media?.url) return null

  if (media.mediaType === 'VIDEO') {
    return (
      <div className="mt-2 overflow-hidden rounded-xl border border-border bg-black">
        <video
          src={media.url}
          controls
          playsInline
          preload="metadata"
          className="max-h-52 w-full object-contain"
        />
      </div>
    )
  }

  return (
    <div className="mt-2 overflow-hidden rounded-xl border border-border bg-muted/30">
      <img
        src={media.url}
        alt="Ảnh đính kèm bình luận"
        loading="lazy"
        className="max-h-52 w-full object-contain"
      />
    </div>
  )
}

function CommentRow({
  comment,
  depth = 0,
  currentUserId = null,
  likingCommentId = null,
  deletingCommentId = null,
  onToggleLike,
  onReply,
  onDelete,
}) {
  const authorId = comment.author?.id
  const authorName = comment.author?.fullName || 'Người dùng SmartShop'
  const authorProfileTo = authorId != null && authorId !== '' ? `/users/${authorId}` : null
  const isOwnComment =
    currentUserId != null &&
    authorId != null &&
    String(authorId) === String(currentUserId)
  const isLiking = String(likingCommentId) === String(comment.id)
  const isDeleting = String(deletingCommentId) === String(comment.id)
  const likeCount = Number(comment.likeCount ?? 0)
  const likedByMe = Boolean(comment.likedByMe)

  const avatarNode = comment.author?.avatarUrl ? (
    <img
      src={comment.author.avatarUrl}
      alt={authorName}
      className={cn(
        'shrink-0 rounded-full border border-border object-cover',
        depth === 0 ? 'size-8' : 'size-7',
      )}
    />
  ) : (
    <span
      className={cn(
        'flex shrink-0 items-center justify-center rounded-full bg-secondary font-bold text-secondary-foreground',
        depth === 0 ? 'size-8 text-xs' : 'size-7 text-[11px]',
      )}
    >
      {getPublisherInitials(comment.author?.fullName)}
    </span>
  )

  return (
    <div className="group flex items-start gap-2.5">
      {authorProfileTo ? (
        <Link
          to={authorProfileTo}
          aria-label={`Xem trang cá nhân của ${authorName}`}
          className="shrink-0 rounded-full transition-opacity hover:opacity-90 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
        >
          {avatarNode}
        </Link>
      ) : (
        avatarNode
      )}

      <div className="min-w-0 flex-1">
        <div className="flex items-baseline justify-between gap-2">
          {authorProfileTo ? (
            <Link
              to={authorProfileTo}
              aria-label={`Xem trang cá nhân của ${authorName}`}
              className="truncate rounded-sm text-xs font-semibold text-foreground hover:text-primary hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
            >
              {authorName}
            </Link>
          ) : (
            <span className="truncate text-xs font-semibold text-foreground">
              {authorName}
            </span>
          )}
          <span className="shrink-0 text-[11px] text-muted-foreground">
            {formatRelativeTime(comment.createdAt)}
          </span>
        </div>

        {comment.content && (
          <p className="mt-0.5 break-words whitespace-pre-wrap text-sm leading-relaxed text-foreground/90">
            {comment.content}
          </p>
        )}

        <CommentMediaPreview media={comment.media} />

        <div className="mt-1 flex flex-wrap items-center gap-1">
          <Button
            type="button"
            variant="ghost"
            size="xs"
            disabled={isLiking}
            onClick={() => onToggleLike?.(comment)}
            aria-label={likedByMe ? 'Bỏ thích bình luận' : 'Thích bình luận'}
            aria-pressed={likedByMe}
            className={cn(
              'h-7 cursor-pointer gap-1 px-2 text-xs',
              likedByMe
                ? 'font-semibold text-rose-500 hover:text-rose-600'
                : 'text-muted-foreground hover:text-foreground',
            )}
          >
            <Heart
              className={cn('size-3.5', likedByMe && 'fill-rose-500 text-rose-500')}
              aria-hidden="true"
            />
            {likeCount > 0 && (
              <span className="tabular-nums">{formatCompactCount(likeCount)}</span>
            )}
          </Button>

          {depth === 0 && typeof onReply === 'function' && (
            <Button
              type="button"
              variant="ghost"
              size="xs"
              onClick={() => onReply(comment)}
              className="h-7 cursor-pointer gap-1 px-2 text-xs text-muted-foreground hover:text-foreground"
            >
              <MessageSquareReply className="size-3.5" aria-hidden="true" />
              Trả lời
            </Button>
          )}
        </div>
      </div>

      {isOwnComment && (
        <Button
          type="button"
          variant="ghost"
          size="icon"
          aria-label="Xóa bình luận"
          disabled={isDeleting}
          onClick={() => onDelete?.(comment)}
          className="size-8 shrink-0 cursor-pointer rounded-full text-muted-foreground hover:bg-destructive/10 hover:text-destructive"
        >
          {isDeleting ? (
            <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
          ) : (
            <Trash2 className="size-3.5" aria-hidden="true" />
          )}
        </Button>
      )}
    </div>
  )
}

export function VideoCommentItem({
  videoId,
  comment,
  currentUserId = null,
  likingCommentId = null,
  deletingCommentId = null,
  onToggleLike,
  onReply,
  onDelete,
}) {
  const rawReplies = comment?.replies
  const previewReplies = useMemo(
    () => (Array.isArray(rawReplies) ? rawReplies : []),
    [rawReplies],
  )
  const [isExpanded, setIsExpanded] = useState(() => previewReplies.length > 0)
  const [repliesLoaded, setRepliesLoaded] = useState(false)

  const repliesQuery = useVideoCommentRepliesInfiniteQuery(videoId, comment?.id, {
    size: 10,
    enabled: repliesLoaded,
  })

  const replyCount = Number(comment?.replyCount ?? 0)

  const displayedReplies = useMemo(() => {
    const pages = repliesQuery.data?.pages || []
    if (!repliesLoaded || pages.length === 0) {
      return previewReplies
    }
    const seen = new Set()
    const merged = []
    for (const page of pages) {
      for (const item of page?.content || []) {
        const key = String(item.id)
        if (!seen.has(key)) {
          seen.add(key)
          merged.push(item)
        }
      }
    }
    return merged
  }, [previewReplies, repliesLoaded, repliesQuery.data])

  const remainingUnloaded = Math.max(0, replyCount - displayedReplies.length)
  const canLoadMore =
    (!repliesLoaded && remainingUnloaded > 0) ||
    (repliesLoaded && Boolean(repliesQuery.hasNextPage))

  const handleExpandOrLoadMore = () => {
    if (!isExpanded) {
      setIsExpanded(true)
      if (replyCount > previewReplies.length || previewReplies.length === 0) {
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

  return (
    <li className="space-y-2.5">
      <CommentRow
        comment={comment}
        depth={0}
        currentUserId={currentUserId}
        likingCommentId={likingCommentId}
        deletingCommentId={deletingCommentId}
        onToggleLike={onToggleLike}
        onReply={onReply}
        onDelete={onDelete}
      />

      {isExpanded && displayedReplies.length > 0 && (
        <div className="ml-8 space-y-3 border-l-2 border-border/70 pl-3">
          {displayedReplies.map((reply) => (
            <CommentRow
              key={reply.id}
              comment={reply}
              depth={1}
              currentUserId={currentUserId}
              likingCommentId={likingCommentId}
              deletingCommentId={deletingCommentId}
              onToggleLike={onToggleLike}
              onDelete={onDelete}
            />
          ))}
        </div>
      )}

      {isExpanded && repliesLoaded && repliesQuery.isLoading && (
        <div className="ml-8 flex items-center gap-2 pl-3 text-xs text-muted-foreground">
          <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
          Đang tải phản hồi...
        </div>
      )}

      {isExpanded && repliesLoaded && repliesQuery.isError && (
        <div className="ml-8 flex flex-wrap items-center gap-2 pl-3 text-xs text-destructive">
          <span>{repliesQuery.error?.message || 'Không thể tải phản hồi.'}</span>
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

      {(replyCount > 0 || displayedReplies.length > 0) && (
        <div className="ml-8 flex flex-wrap items-center gap-2 pl-1">
          {!isExpanded && replyCount > 0 && (
            <Button
              type="button"
              variant="ghost"
              size="xs"
              onClick={handleExpandOrLoadMore}
              className="h-7 cursor-pointer px-2 text-xs font-medium text-primary"
            >
              <ChevronDown className="size-3.5" aria-hidden="true" />
              Xem {replyCount} phản hồi
            </Button>
          )}

          {isExpanded && canLoadMore && (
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
                  {!repliesLoaded && remainingUnloaded > 0
                    ? `Xem thêm ${remainingUnloaded} phản hồi`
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
    </li>
  )
}
