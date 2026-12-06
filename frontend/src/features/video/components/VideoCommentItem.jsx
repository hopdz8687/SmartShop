import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  ChevronDown,
  ChevronUp,
  CornerDownRight,
  Heart,
  Loader2,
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

function CommentMediaPreview({ media, onPreviewImage }) {
  if (!media?.url) return null

  if (media.mediaType === 'VIDEO') {
    return (
      <div className="mt-2 w-fit overflow-hidden rounded-xl border border-border bg-black">
        <video
          src={media.url}
          controls
          playsInline
          preload="metadata"
          className="max-h-40 w-auto max-w-[240px] object-contain"
        />
      </div>
    )
  }

  return (
    <button
      type="button"
      onClick={() => onPreviewImage?.(media.url)}
      aria-label="Phóng to ảnh đính kèm bình luận"
      className="mt-2 block cursor-zoom-in overflow-hidden rounded-xl border border-border bg-muted/30 transition-opacity hover:opacity-90 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
    >
      <img
        src={media.url}
        alt="Ảnh đính kèm bình luận"
        loading="lazy"
        className="max-h-40 w-auto max-w-[220px] rounded-xl object-cover"
      />
    </button>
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
  onPreviewImage,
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
        'shrink-0 rounded-full border border-border bg-muted object-cover',
        depth === 0 ? 'h-8 w-8' : 'h-7 w-7',
      )}
    />
  ) : (
    <span
      className={cn(
        'flex shrink-0 items-center justify-center rounded-full bg-secondary font-bold text-secondary-foreground',
        depth === 0 ? 'h-8 w-8 text-xs' : 'h-7 w-7 text-[11px]',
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
        <div className="flex items-center justify-between gap-2">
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
          <div className="flex shrink-0 items-center gap-1.5">
            <span className="text-[11px] text-muted-foreground">
              {formatRelativeTime(comment.createdAt)}
            </span>
            {isOwnComment && (
              <button
                type="button"
                aria-label="Xóa bình luận"
                title="Xóa bình luận"
                disabled={isDeleting}
                onClick={() => onDelete?.(comment)}
                className="cursor-pointer rounded p-1 text-muted-foreground transition-colors hover:bg-destructive/10 hover:text-destructive md:opacity-0 md:group-hover:opacity-100"
              >
                {isDeleting ? (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" aria-hidden="true" />
                ) : (
                  <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
                )}
              </button>
            )}
          </div>
        </div>

        {comment.content && (
          <p className="mt-0.5 break-words whitespace-pre-wrap text-sm leading-relaxed text-foreground/90">
            {comment.content}
          </p>
        )}

        <CommentMediaPreview media={comment.media} onPreviewImage={onPreviewImage} />

        <div className="mt-1.5 flex items-center gap-4 text-xs text-muted-foreground">
          <button
            type="button"
            disabled={isLiking}
            onClick={() => onToggleLike?.(comment)}
            aria-label={likedByMe ? 'Bỏ thích bình luận' : 'Thích bình luận'}
            aria-pressed={likedByMe}
            className={cn(
              'inline-flex cursor-pointer items-center gap-1 transition-colors',
              likedByMe
                ? 'font-semibold text-rose-500 hover:text-rose-600'
                : 'hover:text-rose-500',
            )}
          >
            <Heart
              className={cn('h-3.5 w-3.5', likedByMe && 'fill-rose-500 text-rose-500')}
              aria-hidden="true"
            />
            {likeCount > 0 && (
              <span className="tabular-nums">{formatCompactCount(likeCount)}</span>
            )}
          </button>

          {depth === 0 && typeof onReply === 'function' && (
            <button
              type="button"
              onClick={() => onReply(comment)}
              className="inline-flex cursor-pointer items-center gap-1 font-medium transition-colors hover:text-primary"
            >
              <CornerDownRight className="h-3.5 w-3.5" aria-hidden="true" />
              Trả lời
            </button>
          )}
        </div>
      </div>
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
  onPreviewImage,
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
        onPreviewImage={onPreviewImage}
      />

      {isExpanded && displayedReplies.length > 0 && (
        <div className="ml-9 space-y-3 border-l-2 border-border/70 pl-3">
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
              onPreviewImage={onPreviewImage}
            />
          ))}
        </div>
      )}

      {isExpanded && repliesLoaded && repliesQuery.isLoading && (
        <div className="ml-9 flex items-center gap-2 pl-3 text-xs text-muted-foreground">
          <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
          Đang tải phản hồi...
        </div>
      )}

      {isExpanded && repliesLoaded && repliesQuery.isError && (
        <div className="ml-9 flex flex-wrap items-center gap-2 pl-3 text-xs text-destructive">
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
        <div className="ml-9 flex flex-wrap items-center gap-2 pl-1">
          {!isExpanded && replyCount > 0 && (
            <Button
              type="button"
              variant="ghost"
              size="xs"
              onClick={handleExpandOrLoadMore}
              className="h-6 cursor-pointer px-2 text-xs font-medium text-primary"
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
              className="h-6 cursor-pointer px-2 text-xs font-medium text-primary"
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
              className="h-6 cursor-pointer px-2 text-xs text-muted-foreground"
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
