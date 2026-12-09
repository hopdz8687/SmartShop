import { useState } from 'react'
import {
  AlertCircle,
  ChevronDown,
  ChevronRight,
  Heart,
  MessageSquare,
  RefreshCw,
  Trash2,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminVideoPagination } from '@/features/video/components/AdminVideoPagination'
import { useAdminVideoCommentsQuery } from '@/features/video/hooks/useAdminVideos'
import {
  formatAdminVideoDateTime,
  mapAdminVideoErrorMessage,
} from '@/features/video/utils/adminVideoFormatters'

const COMMENTS_PAGE_SIZE = 20

function CommentNode({
  comment,
  depth = 0,
  onDeleteComment,
}) {
  const [collapsed, setCollapsed] = useState(false)
  const replies = Array.isArray(comment.replies) ? comment.replies : []
  const hasReplies = replies.length > 0

  return (
    <div className={depth > 0 ? 'border-l-2 border-border/70 pl-3.5' : ''}>
      <div className="rounded-lg border border-border/70 bg-background p-3">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div className="min-w-0 space-y-0.5">
            <div className="flex flex-wrap items-center gap-2 text-xs">
              <span className="font-semibold text-foreground">
                {comment.author?.fullName || `User #${comment.author?.id ?? '?'}`}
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

        {comment.media?.mediaUrl && (
          <div className="mt-2">
            <img
              src={comment.media.mediaUrl}
              alt="Media bình luận"
              className="max-h-32 rounded-md border border-border/70 object-cover"
            />
          </div>
        )}

        <div className="mt-2 flex flex-wrap items-center gap-3 text-xs text-muted-foreground">
          <span className="inline-flex items-center gap-1 tabular-nums">
            <Heart className="size-3" aria-hidden="true" />
            {comment.likeCount ?? 0}
          </span>
          {hasReplies && (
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
                ? `Hiện ${replies.length} phản hồi`
                : `Ẩn ${replies.length} phản hồi`}
            </button>
          )}
        </div>
      </div>

      {hasReplies && !collapsed && (
        <div className="mt-2 space-y-2">
          {replies.map((reply) => (
            <CommentNode
              key={reply.id}
              comment={reply}
              depth={depth + 1}
              onDeleteComment={onDeleteComment}
            />
          ))}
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
        <div className="space-y-2.5">
          {comments.map((comment) => (
            <CommentNode
              key={comment.id}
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
