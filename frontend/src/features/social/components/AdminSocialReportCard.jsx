import { Link } from 'react-router-dom'
import {
  AlertTriangle,
  ExternalLink,
  Eye,
  EyeOff,
  FileText,
  Flag,
  MessageSquare,
  ShieldCheck,
  User,
  XCircle,
} from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader } from '@/components/ui/card'
import {
  SOCIAL_COMMENT_STATUS_LABELS,
  SOCIAL_POST_STATUS_LABELS,
  SOCIAL_REPORT_REASON_LABELS,
  SOCIAL_REPORT_STATUS_LABELS,
  formatRelativeTime,
} from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const REPORT_STATUS_CLASSES = {
  PENDING:
    'border-amber-300 bg-amber-100/80 text-amber-900 dark:border-amber-700 dark:bg-amber-950/60 dark:text-amber-200',
  RESOLVED_HIDDEN:
    'border-emerald-300 bg-emerald-100/80 text-emerald-900 dark:border-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-200',
  DISMISSED:
    'border-slate-300 bg-slate-100 text-slate-800 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300',
}

const TARGET_STATUS_CLASSES = {
  PUBLISHED:
    'border-emerald-300 bg-emerald-50 text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-200',
  VISIBLE:
    'border-emerald-300 bg-emerald-50 text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-200',
  HIDDEN:
    'border-amber-300 bg-amber-50 text-amber-800 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-200',
  DELETED:
    'border-destructive/40 bg-destructive/10 text-destructive',
}

function formatDateTimeLabel(isoString) {
  if (!isoString) return '—'
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return isoString
  const relative = formatRelativeTime(isoString)
  const absolute = date.toLocaleString('vi-VN')
  return relative ? `${relative} (${absolute})` : absolute
}

function resolveDirectModerationOption(targetType, preview) {
  if (!preview || preview.deleted || preview.targetStatus === 'DELETED') {
    return null
  }
  if (targetType === 'POST') {
    if (preview.targetStatus === 'PUBLISHED') {
      return { action: 'HIDE', label: 'Ẩn bài viết' }
    }
    if (preview.targetStatus === 'HIDDEN') {
      return { action: 'RESTORE', label: 'Khôi phục bài viết' }
    }
    return null
  }
  if (targetType === 'COMMENT') {
    if (preview.targetStatus === 'VISIBLE') {
      return { action: 'HIDE', label: 'Ẩn bình luận' }
    }
    if (preview.targetStatus === 'HIDDEN') {
      return { action: 'RESTORE', label: 'Khôi phục bình luận' }
    }
    return null
  }
  return null
}

export function AdminSocialReportCard({ report, onHandleReport, onDirectModerate }) {
  if (!report) return null

  const isPostTarget = report.targetType === 'POST'
  const isPending = report.status === 'PENDING'
  const reportStatusLabel = SOCIAL_REPORT_STATUS_LABELS[report.status] || report.status
  const reasonLabel = SOCIAL_REPORT_REASON_LABELS[report.reasonCode] || report.reasonCode
  const preview = report.targetPreview
  const canResolveHide = Boolean(
    preview && !preview.deleted && preview.targetStatus !== 'DELETED',
  )
  const directModerationOption =
    typeof onDirectModerate === 'function'
      ? resolveDirectModerationOption(report.targetType, preview)
      : null

  const targetStatusLabel = preview?.targetStatus
    ? (isPostTarget
        ? SOCIAL_POST_STATUS_LABELS[preview.targetStatus]
        : SOCIAL_COMMENT_STATUS_LABELS[preview.targetStatus]) || preview.targetStatus
    : null

  const canOpenPublicPost =
    isPostTarget &&
    preview &&
    !preview.deleted &&
    preview.targetStatus === 'PUBLISHED'

  return (
    <Card className="border-border/80 bg-card shadow-xs">
      <CardHeader className="flex flex-col gap-2.5 border-b border-border/60 bg-muted/20 py-3.5 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-wrap items-center gap-2">
          <span className="font-mono text-xs font-semibold text-foreground">
            Báo cáo #{report.id}
          </span>
          <Badge variant="outline" className="gap-1">
            {isPostTarget ? (
              <FileText className="size-3.5 text-primary" aria-hidden="true" />
            ) : (
              <MessageSquare className="size-3.5 text-primary" aria-hidden="true" />
            )}
            <span>
              {isPostTarget ? 'Bài viết' : 'Bình luận'} #{report.targetId}
            </span>
          </Badge>
          <Badge
            variant="outline"
            className={cn('text-xs font-medium', REPORT_STATUS_CLASSES[report.status])}
          >
            {reportStatusLabel}
          </Badge>
        </div>

        <span className="text-xs text-muted-foreground tabular-nums">
          Gửi lúc: {formatDateTimeLabel(report.createdAt)}
        </span>
      </CardHeader>

      <CardContent className="space-y-4 pt-4">
        <div className="grid gap-3 text-sm sm:grid-cols-2">
          <div className="space-y-1">
            <p className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
              <User className="size-3.5" aria-hidden="true" />
              Người báo cáo
            </p>
            <p className="font-medium text-foreground break-words">
              {report.reporterName ||
                (report.reporterUserId != null ? `User #${report.reporterUserId}` : '—')}
            </p>
          </div>

          <div className="space-y-1">
            <p className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
              <Flag className="size-3.5" aria-hidden="true" />
              Lý do báo cáo
            </p>
            <p className="font-medium text-foreground break-words">{reasonLabel}</p>
          </div>
        </div>

        {report.reasonDetail && (
          <div className="rounded-xl border border-border/70 bg-muted/30 p-3">
            <p className="text-xs font-medium text-muted-foreground">
              Chi tiết từ người báo cáo
            </p>
            <p className="mt-1 whitespace-pre-wrap break-words text-sm leading-relaxed text-foreground">
              {report.reasonDetail}
            </p>
          </div>
        )}

        <div className="rounded-xl border border-border bg-background/70 p-3.5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <p className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
              Nội dung bị báo cáo
            </p>

            {preview && (
              <div className="flex flex-wrap items-center gap-1.5">
                {targetStatusLabel && (
                  <Badge
                    variant="outline"
                    className={cn(
                      'text-[11px]',
                      TARGET_STATUS_CLASSES[preview.targetStatus],
                    )}
                  >
                    Trạng thái nội dung: {targetStatusLabel}
                  </Badge>
                )}
                {preview.deleted && preview.targetStatus !== 'DELETED' && (
                  <Badge
                    variant="outline"
                    className="border-destructive/40 bg-destructive/10 text-[11px] text-destructive"
                  >
                    Đã xóa
                  </Badge>
                )}
              </div>
            )}
          </div>

          {!preview ? (
            <div className="mt-2.5 flex items-center gap-2 text-xs text-muted-foreground">
              <AlertTriangle className="size-4 shrink-0 text-amber-500" aria-hidden="true" />
              <span>
                Nội dung mục tiêu không còn tồn tại hoặc không thể tải bản xem trước.
              </span>
            </div>
          ) : (
            <div className="mt-2.5 space-y-2">
              <div className="flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
                <span>
                  Tác giả:{' '}
                  <strong className="font-medium text-foreground">
                    {preview.authorName ||
                      (preview.authorUserId != null
                        ? `User #${preview.authorUserId}`
                        : '—')}
                  </strong>
                </span>

                {canOpenPublicPost && (
                  <Link
                    to={`/feed/posts/${report.targetId}`}
                    className="inline-flex items-center gap-1 font-medium text-primary hover:underline"
                  >
                    <span>Xem bài viết</span>
                    <ExternalLink className="size-3" aria-hidden="true" />
                  </Link>
                )}
              </div>

              {preview.contentPreview ? (
                <p className="whitespace-pre-wrap break-words rounded-lg bg-muted/40 px-3 py-2 text-sm leading-relaxed text-foreground">
                  {preview.contentPreview}
                </p>
              ) : (
                <p className="rounded-lg bg-muted/30 px-3 py-2 text-xs italic text-muted-foreground">
                  Nội dung chỉ có media hoặc không có văn bản.
                </p>
              )}
            </div>
          )}
        </div>

        {report.status !== 'PENDING' && (report.handledAt || report.resolutionNote) && (
          <div className="rounded-xl border border-border/60 bg-muted/20 px-3.5 py-2.5 text-xs text-muted-foreground">
            <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
              <span className="inline-flex items-center gap-1 font-medium text-foreground">
                <ShieldCheck className="size-3.5 text-primary" aria-hidden="true" />
                Thông tin xử lý
              </span>
              {report.handledByUserId != null && (
                <span>Admin #{report.handledByUserId}</span>
              )}
              {report.handledAt && <span>Lúc: {formatDateTimeLabel(report.handledAt)}</span>}
            </div>
            {report.resolutionNote && (
              <p className="mt-1.5 whitespace-pre-wrap break-words text-sm text-foreground">
                Ghi chú: {report.resolutionNote}
              </p>
            )}
          </div>
        )}

        {isPending && typeof onHandleReport === 'function' && (
          <div className="flex flex-col gap-2.5 border-t border-border/60 pt-3 sm:flex-row sm:items-center sm:justify-between">
            {!canResolveHide ? (
              <p className="text-xs text-muted-foreground">
                Nội dung không còn khả dụng để ẩn (đã xóa hoặc không tồn tại); bạn vẫn có thể bác bỏ báo cáo này.
              </p>
            ) : (
              <span className="text-xs text-muted-foreground">
                Chọn hành động xử lý báo cáo đang chờ duyệt:
              </span>
            )}
            <div className="flex flex-wrap items-center gap-2 sm:shrink-0">
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => onHandleReport(report, 'DISMISS')}
                className="cursor-pointer"
              >
                <XCircle className="size-4" aria-hidden="true" />
                Bác bỏ
              </Button>
              <Button
                type="button"
                variant="destructive"
                size="sm"
                disabled={!canResolveHide}
                onClick={() => onHandleReport(report, 'RESOLVE_HIDE')}
                className="cursor-pointer"
              >
                <EyeOff className="size-4" aria-hidden="true" />
                Xử lý &amp; Ẩn
              </Button>
            </div>
          </div>
        )}

        {directModerationOption && (
          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/60 pt-3">
            <span className="text-xs text-muted-foreground">
              Kiểm duyệt trực tiếp nội dung:
            </span>
            <Button
              type="button"
              variant={directModerationOption.action === 'HIDE' ? 'outline' : 'secondary'}
              size="sm"
              onClick={() => onDirectModerate(report, directModerationOption.action)}
              className={cn(
                'cursor-pointer',
                directModerationOption.action === 'HIDE' &&
                  'border-destructive/40 text-destructive hover:bg-destructive/10 hover:text-destructive',
              )}
            >
              {directModerationOption.action === 'HIDE' ? (
                <EyeOff className="size-4" aria-hidden="true" />
              ) : (
                <Eye className="size-4" aria-hidden="true" />
              )}
              {directModerationOption.label}
            </Button>
          </div>
        )}
      </CardContent>
    </Card>
  )
}
