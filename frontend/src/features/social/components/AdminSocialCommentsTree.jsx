import { useState } from 'react'
import {
  AlertCircle,
  ChevronDown,
  ChevronRight,
  Flag,
  ImageOff,
  MessageSquare,
  RefreshCw,
  Trash2,
  User,
} from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminSocialPagination } from '@/features/social/components/AdminSocialPagination'
import { useAdminSocialPostCommentsQuery } from '@/features/social/hooks/useAdminSocialModeration'
import {
  SOCIAL_COMMENT_STATUS_LABELS,
  formatRelativeTime,
  mapSocialErrorMessage,
} from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const COMMENT_STATUS_CLASSES = {
  VISIBLE:
    'border-emerald-300 bg-emerald-50 text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-200',
  HIDDEN:
    'border-amber-300 bg-amber-50 text-amber-800 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-200',
  DELETED: 'border-destructive/40 bg-destructive/10 text-destructive',
}

function CommentMediaThumbnail({ item }) {
  const [failed, setFailed] = useState(false)
  const isVideo = item?.mediaType === 'VIDEO'

  if (!item?.url || failed) {
    return (
      <div className="flex h-16 w-24 items-center justify-center gap-1 rounded-lg border border-border/70 bg-muted/50 px-2 text-[11px] text-muted-foreground">
        <ImageOff className="size-3.5 shrink-0" aria-hidden="true" />
        <span>Lỗi tải media</span>
      </div>
    )
  }

  if (isVideo) {
    return (
      <video
        src={item.url}
        controls
        preload="metadata"
        onError={() => setFailed(true)}
        className="h-24 max-w-44 rounded-lg border border-border/70 bg-black object-cover"
      />
    )
  }

  return (
    <a
      href={item.url}
      target="_blank"
      rel="noreferrer"
      className="block overflow-hidden rounded-lg border border-border/70 bg-muted/30"
    >
      <img
        src={item.url}
        alt={`Media #${item.mediaId}`}
        loading="lazy"
        onError={() => setFailed(true)}
        className="h-20 w-24 object-cover"
      />
    </a>
  )
}

function AdminSocialCommentBranch({ node, onDeleteComment }) {
  const [expanded, setExpanded] = useState(true)
  const replies = node.replies || []
  const hasReplies = replies.length > 0
  const isDeleted = node.status === 'DELETED'
  const statusLabel = SOCIAL_COMMENT_STATUS_LABELS[node.status] || node.status
  const statusClass =
    COMMENT_STATUS_CLASSES[node.status] ||
    'border-slate-300 bg-slate-100 text-slate-800 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300'

  return (
    <div className={cn('space-y-2', node.depth > 0 && 'border-l-2 border-border/70 pl-3 sm:pl-4')}>
      <div className="rounded-xl border border-border/70 bg-muted/20 p-3 space-y-2">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap items-center gap-1.5 text-xs">
            <span className="inline-flex items-center gap-1 font-medium text-foreground">
              <User className="size-3 text-muted-foreground" aria-hidden="true" />
              {node.author?.fullName || `Người dùng #${node.author?.id ?? '?'}`}
            </span>
            <Badge variant="outline" className="font-mono text-[11px]">
              #{node.id}
            </Badge>
            <Badge variant="outline" className={cn('text-[11px]', statusClass)}>
              {statusLabel}
            </Badge>
            <Badge variant="secondary" className="text-[11px]">
              Cấp {node.depth}
            </Badge>
            {node.parentCommentId != null && (
              <span className="font-mono text-[11px] text-muted-foreground">
                Cha #{node.parentCommentId}
              </span>
            )}
            {node.pendingReportCount > 0 && (
              <Badge
                variant="outline"
                className="gap-1 border-amber-300 bg-amber-100/80 text-[11px] text-amber-900 dark:border-amber-700 dark:bg-amber-950/60 dark:text-amber-200"
              >
                <Flag className="size-2.5" aria-hidden="true" />
                {node.pendingReportCount} báo cáo
              </Badge>
            )}
          </div>

          <div className="flex items-center gap-2">
            <span className="text-[11px] text-muted-foreground">
              {formatRelativeTime(node.createdAt) || '—'}
            </span>
            {!isDeleted && onDeleteComment && (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                onClick={() => onDeleteComment(node)}
                className="h-7 cursor-pointer gap-1 px-2 text-xs text-destructive hover:bg-destructive/10 hover:text-destructive"
              >
                <Trash2 className="size-3" aria-hidden="true" />
                Xóa
              </Button>
            )}
          </div>
        </div>

        <p className="text-sm text-foreground whitespace-pre-wrap break-words">
          {node.content ? (
            node.content
          ) : (
            <span className="italic text-muted-foreground">(Không có nội dung văn bản)</span>
          )}
        </p>

        {node.media?.length > 0 && (
          <div className="flex flex-wrap gap-2 pt-1">
            {node.media.map((item) => (
              <CommentMediaThumbnail key={item.mediaId} item={item} />
            ))}
          </div>
        )}

        <div className="flex flex-wrap items-center justify-between gap-2 text-[11px] text-muted-foreground">
          <div className="flex flex-wrap items-center gap-3">
            {node.editedAt && <span>Đã sửa</span>}
            {node.deletedAt && (
              <span>Xóa lúc: {new Date(node.deletedAt).toLocaleString('vi-VN')}</span>
            )}
            {node.hiddenByLogId != null && (
              <span className="font-mono">Log ẩn #{node.hiddenByLogId}</span>
            )}
          </div>

          {hasReplies && (
            <button
              type="button"
              onClick={() => setExpanded((prev) => !prev)}
              className="inline-flex cursor-pointer items-center gap-1 font-medium text-primary hover:underline"
            >
              {expanded ? (
                <>
                  <ChevronDown className="size-3.5" aria-hidden="true" />
                  Thu gọn {replies.length} phản hồi
                </>
              ) : (
                <>
                  <ChevronRight className="size-3.5" aria-hidden="true" />
                  Mở rộng {replies.length} phản hồi
                </>
              )}
            </button>
          )}
        </div>
      </div>

      {hasReplies && expanded && (
        <div className="space-y-2">
          {replies.map((reply) => (
            <AdminSocialCommentBranch
              key={reply.id}
              node={reply}
              onDeleteComment={onDeleteComment}
            />
          ))}
        </div>
      )}
    </div>
  )
}

export function AdminSocialCommentsTree({ postId, onDeleteComment }) {
  const [page, setPage] = useState(0)
  const commentsQuery = useAdminSocialPostCommentsQuery(postId, {
    page,
    size: 20,
    enabled: Boolean(postId),
  })

  const pageData = commentsQuery.data
  const roots = pageData?.content || []

  return (
    <div className="space-y-3 border-t border-border/60 pt-4">
      <div className="flex items-center justify-between gap-2">
        <h3 className="flex items-center gap-2 text-sm font-semibold text-foreground">
          <MessageSquare className="size-4 text-primary" aria-hidden="true" />
          Cây bình luận ({pageData?.totalElements ?? 0} bình luận gốc)
        </h3>
        <Button
          type="button"
          variant="ghost"
          size="sm"
          disabled={commentsQuery.isFetching}
          onClick={() => commentsQuery.refetch()}
          className="cursor-pointer gap-1.5 text-xs"
        >
          <RefreshCw
            className={cn('size-3.5', commentsQuery.isFetching && 'animate-spin')}
            aria-hidden="true"
          />
          Làm mới
        </Button>
      </div>

      {commentsQuery.isLoading ? (
        <div className="space-y-2">
          <Skeleton className="h-20 w-full rounded-xl" />
          <Skeleton className="h-20 w-full rounded-xl" />
        </div>
      ) : commentsQuery.isError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertTitle>Không thể tải danh sách bình luận</AlertTitle>
          <AlertDescription className="mt-1 flex flex-wrap items-center justify-between gap-2">
            <span>
              {mapSocialErrorMessage(
                commentsQuery.error,
                'Đã xảy ra lỗi khi tải cây bình luận.',
              )}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => commentsQuery.refetch()}
              className="cursor-pointer bg-card"
            >
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : roots.length === 0 ? (
        <p className="rounded-xl border border-dashed border-border px-4 py-6 text-center text-sm text-muted-foreground">
          Bài viết này chưa có bình luận nào.
        </p>
      ) : (
        <div className="space-y-3">
          {roots.map((root) => (
            <AdminSocialCommentBranch
              key={root.id}
              node={root}
              onDeleteComment={onDeleteComment}
            />
          ))}

          <AdminSocialPagination
            page={pageData?.number ?? page}
            totalPages={pageData?.totalPages ?? 0}
            totalElements={pageData?.totalElements ?? 0}
            size={pageData?.size ?? 20}
            itemLabel="bình luận gốc"
            isFetching={commentsQuery.isFetching}
            onPageChange={setPage}
          />
        </div>
      )}
    </div>
  )
}
