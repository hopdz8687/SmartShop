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

function getInitials(name) {
  if (!name || typeof name !== 'string') return 'U'
  const parts = name.trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return 'U'
  if (parts.length === 1) return parts[0].slice(0, 1).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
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
  const mediaCount = Number(post.mediaCount ?? 0)
  const pendingReportCount = Number(post.pendingReportCount ?? 0)

  return (
    <Card
      className={cn(
        'overflow-hidden border-border/80 bg-card transition-colors hover:border-border',
        isDeleted && 'bg-muted/20',
      )}
    >
      <CardContent className="p-0">
        <div className="flex flex-col lg:flex-row">
          {/* Main column: header, author, content, media hint */}
          <div className="flex min-w-0 flex-1 flex-col gap-3 p-4 sm:p-5">
            {/* Header badges */}
            <div className="flex flex-wrap items-center gap-2">
              <Badge variant="outline" className="font-mono text-xs font-semibold">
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
                    'gap-1 text-xs font-medium tabular-nums',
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
              {pendingReportCount > 0 && (
                <Badge
                  variant="outline"
                  className="gap-1 border-amber-300 bg-amber-100/80 text-xs font-medium text-amber-900 dark:border-amber-700 dark:bg-amber-950/60 dark:text-amber-200"
                >
                  <Flag className="size-3" aria-hidden="true" />
                  {pendingReportCount} báo cáo chờ
                </Badge>
              )}
            </div>

            {/* Author & timestamps */}
            <div className="flex flex-wrap items-center gap-3 text-xs text-muted-foreground">
              <div className="flex items-center gap-2 text-foreground">
                <div className="flex size-7 shrink-0 items-center justify-center rounded-full bg-primary/10 text-[11px] font-semibold text-primary">
                  {getInitials(post.author?.fullName)}
                </div>
                <div className="flex flex-wrap items-center gap-1.5">
                  <strong className="text-sm font-medium">
                    {post.author?.fullName || `Người dùng #${post.author?.id ?? '?'}`}
                  </strong>
                  {post.author?.id != null && (
                    <span className="font-mono text-xs text-muted-foreground">
                      (#{post.author.id})
                    </span>
                  )}
                </div>
              </div>

              <span className="inline-flex items-center gap-1">
                <Clock className="size-3.5" aria-hidden="true" />
                {formatDateTime(post.createdAt)}
              </span>

              {post.updatedAt && post.updatedAt !== post.createdAt && (
                <span className="hidden sm:inline">
                  · Cập nhật: {formatRelativeTime(post.updatedAt)}
                </span>
              )}
            </div>

            {/* Content preview */}
            <button
              type="button"
              onClick={() => onSelectPost?.(post.id)}
              className="group w-full cursor-pointer rounded-xl border border-border/60 bg-muted/25 px-4 py-3 text-left transition-colors hover:border-border hover:bg-muted/40"
            >
              <p className="line-clamp-3 whitespace-pre-wrap break-words text-sm leading-relaxed text-foreground">
                {post.contentPreview ? (
                  post.contentPreview
                ) : (
                  <span className="italic text-muted-foreground">
                    (Bài viết không có nội dung văn bản)
                  </span>
                )}
              </p>
            </button>

            {/* Priority window & media indicator */}
            <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-muted-foreground">
              {mediaCount > 0 && (
                <button
                  type="button"
                  onClick={() => onSelectPost?.(post.id)}
                  className="inline-flex cursor-pointer items-center gap-1.5 rounded-full border border-border/70 bg-background px-2.5 py-1 font-medium text-foreground transition-colors hover:border-primary/40 hover:text-primary"
                >
                  <ImageIcon className="size-3.5 text-primary" aria-hidden="true" />
                  {mediaCount} tệp media đính kèm (xem trong chi tiết)
                </button>
              )}

              {hasPriorityConfig && (
                <span>
                  Thời hạn:{' '}
                  <strong className="text-foreground">
                    {post.priorityUntil
                      ? new Date(post.priorityUntil).toLocaleString('vi-VN')
                      : 'Vô thời hạn'}
                  </strong>{' '}
                  ·{' '}
                  <strong
                    className={
                      post.priorityActive
                        ? 'text-emerald-700 dark:text-emerald-300'
                        : 'text-amber-700 dark:text-amber-300'
                    }
                  >
                    {post.priorityActive ? 'Đang có hiệu lực' : 'Đã hết hạn / Không hoạt động'}
                  </strong>
                </span>
              )}
            </div>
          </div>

          {/* Right rail: compact metrics & actions */}
          <div className="flex flex-col justify-between gap-4 border-t border-border/70 bg-muted/15 p-4 lg:w-64 lg:shrink-0 lg:border-t-0 lg:border-l">
            <div className="grid grid-cols-4 gap-2 text-center lg:grid-cols-2">
              <div className="rounded-lg border border-border/60 bg-background/80 px-2 py-2">
                <p className="flex items-center justify-center gap-1 text-[11px] text-muted-foreground">
                  <Heart className="size-3" aria-hidden="true" />
                  Thích
                </p>
                <p className="mt-0.5 text-sm font-semibold text-foreground tabular-nums">
                  {formatSocialCount(post.reactionCount)}
                </p>
              </div>
              <div className="rounded-lg border border-border/60 bg-background/80 px-2 py-2">
                <p className="flex items-center justify-center gap-1 text-[11px] text-muted-foreground">
                  <MessageSquare className="size-3" aria-hidden="true" />
                  Bình luận
                </p>
                <p className="mt-0.5 text-sm font-semibold text-foreground tabular-nums">
                  {formatSocialCount(post.commentCount)}
                </p>
              </div>
              <div className="rounded-lg border border-border/60 bg-background/80 px-2 py-2">
                <p className="flex items-center justify-center gap-1 text-[11px] text-muted-foreground">
                  <Share2 className="size-3" aria-hidden="true" />
                  Chia sẻ
                </p>
                <p className="mt-0.5 text-sm font-semibold text-foreground tabular-nums">
                  {formatSocialCount(post.shareCount)}
                </p>
              </div>
              <div className="rounded-lg border border-border/60 bg-background/80 px-2 py-2">
                <p className="flex items-center justify-center gap-1 text-[11px] text-muted-foreground">
                  <ImageIcon className="size-3" aria-hidden="true" />
                  Media
                </p>
                <p className="mt-0.5 text-sm font-semibold text-foreground tabular-nums">
                  {mediaCount}
                </p>
              </div>
            </div>

            <div className="flex flex-wrap gap-2 lg:flex-col">
              <Button
                type="button"
                variant="default"
                size="sm"
                onClick={() => onSelectPost?.(post.id)}
                className="flex-1 cursor-pointer gap-1.5 lg:w-full"
              >
                <Eye className="size-3.5" aria-hidden="true" />
                Xem chi tiết
              </Button>
              {!isDeleted && (
                <div className="flex flex-1 gap-2 lg:w-full">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => onOpenPinPriority?.(post)}
                    className="flex-1 cursor-pointer gap-1.5"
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
                    title="Xóa bài viết"
                    aria-label={`Xóa bài viết #${post.id}`}
                  >
                    <Trash2 className="size-3.5" aria-hidden="true" />
                  </Button>
                </div>
              )}
            </div>
          </div>
        </div>
      </CardContent>
    </Card>
  )
}
