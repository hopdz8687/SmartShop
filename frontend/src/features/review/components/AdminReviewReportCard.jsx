import { Eye, EyeOff, Flag, Info, Package, ShieldCheck, Store, User } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader } from '@/components/ui/card'
import { AdminReviewReportStatusBadge } from '@/features/review/components/AdminReviewReportStatusBadge'
import {
  formatReviewDate,
  getReportReasonLabel,
} from '@/features/review/utils/reviewFormatters'

export function AdminReviewReportCard({
  report,
  onResolveHide,
  onDismiss,
  onUnhideReview,
}) {
  if (!report) return null

  const isStoreReview = report.reviewType === 'STORE'
  const isPending = report.status === 'PENDING'
  const isResolvedHidden = report.status === 'RESOLVED_HIDDEN'

  return (
    <Card className="border-border/80 bg-card shadow-xs">
      <CardHeader className="flex flex-col gap-2 border-b border-border/60 bg-muted/20 py-3.5 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex flex-wrap items-center gap-2">
          <span className="font-mono text-xs font-semibold text-foreground">
            Báo cáo #{report.id}
          </span>
          <Badge variant="outline" className="gap-1">
            {isStoreReview ? (
              <Store className="size-3.5 text-primary" aria-hidden="true" />
            ) : (
              <Package className="size-3.5 text-primary" aria-hidden="true" />
            )}
            <span>
              {isStoreReview ? 'Đánh giá cửa hàng' : 'Đánh giá sản phẩm'} #{report.reviewId}
            </span>
          </Badge>
          <AdminReviewReportStatusBadge status={report.status} />
        </div>

        <span className="text-xs text-muted-foreground tabular-nums">
          Gửi lúc: {formatReviewDate(report.createdAt) || '—'}
        </span>
      </CardHeader>

      <CardContent className="space-y-3.5 pt-4">
        <div className="grid gap-3 text-sm sm:grid-cols-2">
          <div className="space-y-1">
            <p className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
              <User className="size-3.5" aria-hidden="true" />
              Người báo cáo
            </p>
            <p className="font-medium text-foreground">
              {report.reporterName || `User #${report.reporterUserId}`}
            </p>
          </div>

          <div className="space-y-1">
            <p className="flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
              <Flag className="size-3.5" aria-hidden="true" />
              Lý do báo cáo
            </p>
            <div className="flex flex-wrap items-center gap-1.5">
              <Badge variant="secondary">{report.reasonCode}</Badge>
              <span className="text-sm text-foreground">
                {getReportReasonLabel(report.reasonCode)}
              </span>
            </div>
          </div>
        </div>

        {report.reasonDetail && (
          <div className="rounded-lg border border-border/70 bg-muted/30 p-3">
            <p className="text-xs font-medium text-muted-foreground">Chi tiết từ người báo cáo</p>
            <p className="mt-1 whitespace-pre-line text-sm text-foreground">
              {report.reasonDetail}
            </p>
          </div>
        )}

        <div className="flex items-start gap-2 rounded-lg border border-dashed border-border bg-muted/20 px-3 py-2.5 text-xs text-muted-foreground">
          <Info className="mt-0.5 size-4 shrink-0 text-info" aria-hidden="true" />
          <span>
            Nội dung chi tiết của {isStoreReview ? 'Store Review' : 'Product Review'} #
            {report.reviewId} hiện chưa khả dụng qua API danh sách báo cáo (đặc biệt khi đánh
            giá đang ở trạng thái <strong>HIDDEN</strong>).
          </span>
        </div>

        {!isPending && (
          <div className="space-y-1 rounded-lg border border-border/70 bg-muted/20 p-3 text-xs">
            <div className="flex flex-wrap items-center justify-between gap-2 text-muted-foreground">
              <span>
                Người xử lý:{' '}
                <strong className="text-foreground">
                  {report.handledByUserId != null ? `Admin #${report.handledByUserId}` : '—'}
                </strong>
              </span>
              <span className="tabular-nums">
                Xử lý lúc: {formatReviewDate(report.handledAt) || '—'}
              </span>
            </div>
            {report.resolutionNote && (
              <p className="pt-1 text-foreground">
                <span className="text-muted-foreground">Ghi chú: </span>
                {report.resolutionNote}
              </p>
            )}
          </div>
        )}

        {(isPending || isResolvedHidden) && (
          <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border/60 pt-3">
            {isPending && (
              <>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  className="min-h-11 gap-1.5 sm:min-h-9"
                  onClick={() => onDismiss?.(report)}
                >
                  <ShieldCheck className="size-3.5" aria-hidden="true" />
                  Bác bỏ báo cáo
                </Button>

                <Button
                  type="button"
                  variant="destructive"
                  size="sm"
                  className="min-h-11 gap-1.5 sm:min-h-9"
                  onClick={() => onResolveHide?.(report)}
                >
                  <EyeOff className="size-3.5" aria-hidden="true" />
                  Ẩn đánh giá
                </Button>
              </>
            )}

            {isResolvedHidden && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="min-h-11 gap-1.5 sm:min-h-9"
                onClick={() => onUnhideReview?.(report)}
              >
                <Eye className="size-3.5" aria-hidden="true" />
                Khôi phục đánh giá
              </Button>
            )}
          </div>
        )}
      </CardContent>
    </Card>
  )
}
