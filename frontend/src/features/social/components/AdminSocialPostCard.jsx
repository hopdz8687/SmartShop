import {
  Clock,
  Eye,
  Flag,
  Heart,
  Image as ImageIcon,
  MessageSquare,
  Pin,
  Share2,
  Sparkles,
  Trash2,
  User,
} from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import {
  SOCIAL_POST_STATUS_LABELS,
  formatRelativeTime,
  formatSocialCount,
} from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const POST_STATUS_CLASSES = {
  PUBLISHED:
    'border-emerald-300 bg-emerald-50 text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-200',
  HIDDEN:
    'border-amber-300 bg-amber-50 text-amber-800 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-200',
  DELETED: 'border-destructive/40 bg-destructive/10 text-destructive',
}

function formatDateTime(isoString) {
  if (!isoString) return '—'
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return isoString
  const relative = formatRelativeTime(isoString)
  const absolute = date.toLocaleString('vi-VN')
  return relative ? `${relative} (${absolute})` : absolute
}

export function AdminSocialPostCard({
  post,
  onSelectPost,
  onOpenPinPriority,
  onOpenDeletePost,
}) {
  if (!post) return null

  const isDeleted = post.status === 'DELETED'
  const statusLabel = SOCIAL_POST_STATUS_LABELS[post.status] || post.status
  const statusClass =
    POST_STATUS_CLASSES[post.status] ||
    'border-slate-300 bg-slate-100 text-slate-800 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300'

  const hasPriorityConfig =
    Boolean(post.pinned) || Number(post.priorityLevel ?? 0) > 0 || Boolean(post.priorityUntil)

  return (
    <Card className="border-border/80 bg-card transition-colors hover:border-border">
      <CardContent className="space-y-3 p-4 sm:p-5">
        <div className="flex flex-wrap items-start justify-between gap-2">
          <div className="flex flex-wrap items-center gap-2">
            <Badge variant="outline" className="font-mono text-xs">
              #{post.id}
            </Badge>
            <Badge variant="outline" className={cn('text-xs font-medium', statusClass)}>
              {statusLabel}
            </Badge>
            {post.pinned && (
              <Badge
                variant="outline"
                className={cn(
                  'gap-1 text-xs font-medium',
                  post.priorityActive
                    ? 'border-primary/40 bg-primary/10 text-primary'
                    : 'border-slate-300 bg-slate-100 text-slate-700 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300',
                )}
              >
                <Pin className="size-3" aria-hidden="true" />
                {post.priorityActive ? 'Đang ghim' : 'Ghim (Hết hạn)'}
              </Badge>
            )}
            {Number(post.priorityLevel ?? 0) > 0 && (
              <Badge
                variant="outline"
                className={cn(
                  'gap-1 text-xs font-medium',
                  post.priorityActive
                    ? 'border-amber-300 bg-amber-50 text-amber-800 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-200'
                    : 'border-slate-300 bg-slate-100 text-slate-700 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300',
                )}
              >
                <Sparkles className="size-3" aria-hidden="true" />
                Ưu tiên: {post.priorityLevel}
                {!post.priorityActive && !post.pinned ? ' (Hết hạn)' : ''}
              </Badge>
            )}
            {post.pendingReportCount > 0 && (
              <Badge
                variant="outline"
                className="gap-1 border-amber-300 bg-amber-100/80 text-xs font-medium text-amber-900 dark:border-amber-700 dark:bg-amber-950/60 dark:text-amber-200"
              >
                <Flag className="size-3" aria-hidden="true" />
                {post.pendingReportCount} báo cáo chờ xử lý
              </Badge>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {!isDeleted && (
              <>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => onOpenPinPriority?.(post)}
                  className="cursor-pointer gap-1.5"
                >
                  <Pin className="size-3.5" aria-hidden="true" />
                  Pin / Ưu tiên
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => onOpenDeletePost?.(post)}
                  className="cursor-pointer gap-1.5 border-destructive/40 text-destructive hover:bg-destructive/10 hover:text-destructive"
                >
                  <Trash2 className="size-3.5" aria-hidden="true" />
                  Xóa
                </Button>
              </>
            )}
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => onSelectPost?.(post.id)}
              className="cursor-pointer gap-1.5"
            >
              <Eye className="size-3.5" aria-hidden="true" />
              Xem chi tiết
            </Button>
          </div>
        </div>

        {hasPriorityConfig && (
          <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-muted-foreground">
            <span>
              Thời hạn ưu tiên:{' '}
              <strong className="text-foreground">
                {post.priorityUntil
                  ? new Date(post.priorityUntil).toLocaleString('vi-VN')
                  : 'Vô thời hạn'}
              </strong>
            </span>
            <span>·</span>
            <span>
              Trạng thái hiệu lực:{' '}
              <strong className={post.priorityActive ? 'text-emerald-700 dark:text-emerald-300' : 'text-amber-700 dark:text-amber-300'}>
                {post.priorityActive ? 'Đang có hiệu lực' : 'Đã hết hạn / Không hoạt động'}
              </strong>
            </span>
          </div>
        )}

        <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
          <span className="inline-flex items-center gap-1.5 text-foreground">
            <User className="size-3.5 text-muted-foreground" aria-hidden="true" />
            <strong className="font-medium">
              {post.author?.fullName || `Người dùng #${post.author?.id ?? '?'}`}
            </strong>
            {post.author?.id != null && (
              <span className="font-mono text-muted-foreground">(#{post.author.id})</span>
            )}
          </span>
          <span className="inline-flex items-center gap-1">
            <Clock className="size-3.5" aria-hidden="true" />
            Tạo: {formatDateTime(post.createdAt)}
          </span>
          {post.updatedAt && post.updatedAt !== post.createdAt && (
            <span>Cập nhật: {formatDateTime(post.updatedAt)}</span>
          )}
        </div>

        <div className="rounded-xl border border-border/60 bg-muted/30 px-3.5 py-2.5 text-sm leading-relaxed text-foreground whitespace-pre-wrap break-words">
          {post.contentPreview ? (
            post.contentPreview
          ) : (
            <span className="italic text-muted-foreground">
              (Bài viết không có nội dung văn bản)
            </span>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-muted-foreground tabular-nums">
          <span className="inline-flex items-center gap-1">
            <Heart className="size-3.5" aria-hidden="true" />
            {formatSocialCount(post.reactionCount)} tương tác
          </span>
          <span className="inline-flex items-center gap-1">
            <MessageSquare className="size-3.5" aria-hidden="true" />
            {formatSocialCount(post.commentCount)} bình luận
          </span>
          <span className="inline-flex items-center gap-1">
            <Share2 className="size-3.5" aria-hidden="true" />
            {formatSocialCount(post.shareCount)} chia sẻ
          </span>
          <span className="inline-flex items-center gap-1">
            <ImageIcon className="size-3.5" aria-hidden="true" />
            {post.mediaCount ?? 0} media hợp lệ
          </span>
        </div>
      </CardContent>
    </Card>
  )
}
