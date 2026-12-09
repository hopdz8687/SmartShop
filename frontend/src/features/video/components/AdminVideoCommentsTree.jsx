import { useMemo, useState } from 'react'
import {
  AlertCircle,
  ChevronDown,
  ChevronRight,
  FileText,
  Film,
  Heart,
  Loader2,
  MessageSquare,
  RefreshCw,
  Trash2,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminVideoPagination } from '@/features/video/components/AdminVideoPagination'
import {
  useAdminVideoCommentRepliesInfiniteQuery,
  useAdminVideoCommentsQuery,
} from '@/features/video/hooks/useAdminVideos'
import {
  formatAdminVideoDateTime,
  formatMediaSize,
  mapAdminVideoErrorMessage,
  resolveMediaKind,
} from '@/features/video/utils/adminVideoFormatters'

const COMMENTS_PAGE_SIZE = 20
const REPLIES_PAGE_SIZE = 20

function CommentMediaPreview({ media }) {
  const [failedUrl, setFailedUrl] = useState(null)
  if (!media) return null

  const mediaUrl = media.url || null
  const mediaKind = resolveMediaKind(media)
  const failed = Boolean(mediaUrl && failedUrl === mediaUrl)
  const sizeLabel = formatMediaSize(media.sizeBytes)

  if (!mediaUrl || failed) {
    return (
      <div className="mt-2 inline-flex items-center gap-2 rounded-md border border-border/70 bg-muted/40 px-2.5 py-1.5 text-xs text-muted-foreground">
        <Film className="size-3.5 shrink-0" aria-hidden="true" />
        <span>{failed ? 'Không thể tải tệp media bình luận' : 'Media bình luận không có URL'}</span>
      </div>
    )
  }

  if (mediaKind === 'IMAGE') {
    return (
      <div className="mt-2">
        <img
          src={mediaUrl}
          alt="Media bình luận"
          onError={() => setFailedUrl(mediaUrl)}
          className="max-h-36 rounded-md border border-border/70 object-cover"
        />
      </div>
    )
  }

  if (mediaKind === 'VIDEO') {
    return (
      <div className="mt-2 max-w-xs overflow-hidden rounded-md border border-border/70 bg-black/90">
        <video
          src={mediaUrl}
          controls
          playsInline
          preload="metadata"
          onError={() => setFailedUrl(mediaUrl)}
          className="max-h-44 w-full object-contain"
        />
      </div>
    )
  }

  return (
    <div className="mt-2 inline-flex items-center gap-2 rounded-md border border-border/70 bg-muted/40 px-2.5 py-1.5 text-xs text-muted-foreground">
      <FileText className="size-3.5 shrink-0" aria-hidden="true" />
      <span>
        {media.mimeType || 'Tệp đính kèm'}
        {sizeLabel ? ` · ${sizeLabel}` : ''}
      </span>
    </div>
  )
}

function CommentCard({ comment, isReply = false, onDeleteComment }) {
  return (
    <div
      className={
        isReply
          ? 'rounded-lg border border-border/70 bg-muted/20 p-3'
          : 'rounded-lg border border-border/80 bg-background p-3'
      }
    >
      <div className="flex flex-wrap items-start justify-between gap-2">
        <div className="min-w-0 space-y-0.5">
          <div className="flex flex-wrap items-center gap-2 text-xs">
            <span className="font-semibold text-foreground">
              {comment.author?.fullName || `User #${comment.author?.id ?? '?'}`}
            </span>
            <span
              className={
                isReply
                  ? 'rounded-full bg-muted px-2 py-0.5 text-[11px] font-medium text-muted-foreground'
                  : 'rounded-full bg-primary/10 px-2 py-0.5 text-[11px] font-medium text-primary'
              }
            >
              {isReply ? 'Phản hồi' : 'Bình luận gốc'}
            </span>
            <span className="text-muted-foreground">#{comment.id}</span>
            <span className="text-muted-foreground">
              · {formatAdminVideoDateTime(comment.createdAt)}
            </span>
          </div>
        </div>

        <Button
          type="button"
          variant="ghost"
          size="sm"
          onClick={() => onDeleteComment?.(comment)}
          className="h-7 cursor-pointer gap-1 px-2 text-xs text-destructive hover:bg-destructive/10 hover:text-destructive"
        >
          <Trash2 className="size-3.5" aria-hidden="true" />
          Xóa
        </Button>
      </div>

      <p className="mt-1.5 whitespace-pre-wrap break-words text-sm text-foreground">
        {comment.content || <span className="italic text-muted-foreground">(Chỉ có media)</span>}
      </p>

      <CommentMediaPreview media={comment.media} />

      <div className="mt-2 flex flex-wrap items-center gap-3 text-xs text-muted-foreground">
        <span className="inline-flex items-center gap-1 tabular-nums">
          <Heart className="size-3" aria-hidden="true" />
          {comment.likeCount ?? 0}
        </span>
      </div>
    </div>
  )
}

function RootCommentBranch({ videoId, comment, onDeleteComment }) {
  const [collapsed, setCollapsed] = useState(false)
  const [loadFullReplies, setLoadFullReplies] = useState(false)

  const totalReplies = Math.max(0, Number(comment.replyCount) || 0)
  const previewReplies = useMemo(
    () => (Array.isArray(comment.replies) ? comment.replies : []),
    [comment.replies],
  )

  const repliesQuery = useAdminVideoCommentRepliesInfiniteQuery(videoId, comment.id, {
    size: REPLIES_PAGE_SIZE,
    enabled: loadFullReplies,
  })

  const displayedReplies = useMemo(() => {
    if (!loadFullReplies || !repliesQuery.data) {
      return previewReplies
    }
    const seen = new Set()
    const merged = []
    for (const pageItem of repliesQuery.data.pages) {
      for (const reply of pageItem?.content || []) {
        if (reply?.id != null && !seen.has(reply.id)) {
          seen.add(reply.id)
          merged.push(reply)
        }
      }
    }
    return merged
  }, [loadFullReplies, repliesQuery.data, previewReplies])

  const hasMorePreview =
    !loadFullReplies && (Boolean(comment.hasMoreReplies) || totalReplies > previewReplies.length)
  const remainingCount = Math.max(0, totalReplies - displayedReplies.length)

  return (
    <div className="space-y-2">
      <CommentCard comment={comment} isReply={false} onDeleteComment={onDeleteComment} />

      {totalReplies > 0 && (
        <div className="border-l-2 border-primary/25 pl-3.5">
          <div className="mb-2 flex flex-wrap items-center gap-3 text-xs">
            <button
              type="button"
              onClick={() => setCollapsed((prev) => !prev)}
              className="inline-flex cursor-pointer items-center gap-1 font-medium text-primary hover:underline"
            >
              {collapsed ? (
                <ChevronRight className="size-3.5" aria-hidden="true" />
              ) : (
                <ChevronDown className="size-3.5" aria-hidden="true" />
              )}
              {collapsed
                ? `Hiện phản hồi (${totalReplies})`
                : `Ẩn phản hồi (${totalReplies})`}
            </button>

            {!collapsed && hasMorePreview && (
              <button
                type="button"
                onClick={() => setLoadFullReplies(true)}
                className="cursor-pointer font-medium text-muted-foreground hover:text-primary hover:underline"
              >
                Xem toàn bộ {totalReplies} phản hồi (đang hiện {previewReplies.length}/{totalReplies})
              </button>
            )}
          </div>

          {!collapsed && (
            <div className="space-y-2">
              {displayedReplies.map((reply) => (
                <CommentCard
                  key={reply.id}
                  comment={reply}
                  isReply
                  onDeleteComment={onDeleteComment}
                />
              ))}

              {loadFullReplies && repliesQuery.isLoading && (
                <div className="flex items-center gap-2 py-2 text-xs text-muted-foreground">
                  <Loader2 className="size-3.5 animate-spin text-primary" aria-hidden="true" />
                  Đang tải toàn bộ phản hồi...
                </div>
              )}

              {loadFullReplies && repliesQuery.isError && (
                <Alert variant="destructive">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription className="flex flex-wrap items-center justify-between gap-2 text-xs">
                    <span>
                      {mapAdminVideoErrorMessage(
                        repliesQuery.error,
                        'Không thể tải danh sách phản hồi.',
                      )}
                    </span>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => repliesQuery.refetch()}
                      className="h-7 cursor-pointer text-xs"
                    >
                      Thử lại
                    </Button>
                  </AlertDescription>
                </Alert>
              )}

              {loadFullReplies && repliesQuery.hasNextPage && (
                <div>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={repliesQuery.isFetchingNextPage}
                    onClick={() => repliesQuery.fetchNextPage()}
                    className="h-8 cursor-pointer gap-1.5 text-xs"
                  >
                    {repliesQuery.isFetchingNextPage && (
                      <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                    )}
                    Tải thêm phản hồi
                    {remainingCount > 0 ? ` (còn ${remainingCount})` : ''}
                  </Button>
                </div>
              )}
            </div>
          )}
        </div>
      )}
    </div>
  )
}

export function AdminVideoCommentsTree({ videoId, onDeleteComment }) {
  const [page, setPage] = useState(0)

  const commentsQuery = useAdminVideoCommentsQuery(videoId, {
    page,
    size: COMMENTS_PAGE_SIZE,
    enabled: Boolean(videoId),
  })

  const pageData = commentsQuery.data
  const comments = pageData?.content || []

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between gap-2">
        <h3 className="flex items-center gap-2 text-sm font-semibold text-foreground">
          <MessageSquare className="size-4 text-primary" aria-hidden="true" />
          Bình luận ({pageData?.totalElements ?? 0} bình luận gốc)
        </h3>
        <Button
          type="button"
          variant="ghost"
          size="sm"
          onClick={() => commentsQuery.refetch()}
          disabled={commentsQuery.isFetching}
          className="h-8 cursor-pointer gap-1.5 px-2.5 text-xs"
        >
          <RefreshCw
            className={`size-3.5 ${commentsQuery.isFetching ? 'animate-spin' : ''}`}
            aria-hidden="true"
          />
          Làm mới
        </Button>
      </div>

      {commentsQuery.isLoading ? (
        <div className="space-y-2">
          {Array.from({ length: 3 }).map((_, idx) => (
            <Skeleton key={idx} className="h-20 w-full rounded-lg" />
          ))}
        </div>
      ) : commentsQuery.isError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="flex items-center justify-between gap-2">
            <span>
              {mapAdminVideoErrorMessage(
                commentsQuery.error,
                'Không thể tải danh sách bình luận.',
              )}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => commentsQuery.refetch()}
            >
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : comments.length === 0 ? (
        <div className="rounded-lg border border-dashed border-border py-6 text-center text-xs text-muted-foreground">
          Video này chưa có bình luận nào.
        </div>
      ) : (
        <div className="space-y-3">
          {comments.map((comment) => (
            <RootCommentBranch
              key={comment.id}
              videoId={videoId}
              comment={comment}
              onDeleteComment={onDeleteComment}
            />
          ))}

          <AdminVideoPagination
            page={pageData?.number ?? page}
            totalPages={pageData?.totalPages ?? 0}
            totalElements={pageData?.totalElements ?? 0}
            size={pageData?.size ?? COMMENTS_PAGE_SIZE}
            itemLabel="bình luận gốc"
            isFetching={commentsQuery.isFetching}
            onPageChange={setPage}
          />
        </div>
      )}
    </div>
  )
}
