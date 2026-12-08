import {
  Clock,
  Eye,
  Flag,
  Heart,
  Image as ImageIcon,
  MessageSquare,
  Share2,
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

export function AdminSocialPostCard({ post, onSelectPost }) {
  if (!post) return null

  const statusLabel = SOCIAL_POST_STATUS_LABELS[post.status] || post.status
  const statusClass =
    POST_STATUS_CLASSES[post.status] ||
    'border-slate-300 bg-slate-100 text-slate-800 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300'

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
