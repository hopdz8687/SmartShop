import { useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  CheckCircle2,
  Inbox,
  Info,
  RefreshCw,
  ShieldAlert,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminReviewModerationDialog } from '@/features/review/components/AdminReviewModerationDialog'
import { AdminReviewReportCard } from '@/features/review/components/AdminReviewReportCard'
import { AdminReviewReportDialog } from '@/features/review/components/AdminReviewReportDialog'
import { ReviewPagination } from '@/features/review/components/ReviewPagination'
import {
  useAdminReviewReports,
  useHandleReviewReportMutation,
  useModerateReviewMutation,
} from '@/features/review/hooks/useAdminReviewModeration'
import { mapReviewErrorMessage } from '@/features/review/utils/reviewFormatters'
import { cn } from '@/lib/utils'

const REPORT_STATUS_FILTERS = [
  { value: '', label: 'Tất cả báo cáo' },
  { value: 'PENDING', label: 'Chờ xử lý' },
  { value: 'RESOLVED_HIDDEN', label: 'Đã xử lý – Ẩn đánh giá' },
  { value: 'DISMISSED', label: 'Đã bác bỏ' },
]

export function AdminReviewModerationPage() {
  const [statusFilter, setStatusFilter] = useState('')
  const [page, setPage] = useState(0)
  const size = 10

  const [feedback, setFeedback] = useState(null)
  const [reportDialogTarget, setReportDialogTarget] = useState(null)
  const [reportDialogError, setReportDialogError] = useState(null)
  const [moderationTarget, setModerationTarget] = useState(null)
  const [moderationError, setModerationError] = useState(null)

  const reportsQuery = useAdminReviewReports({ status: statusFilter, page, size })
  const handleReportMutation = useHandleReviewReportMutation()
  const moderateReviewMutation = useModerateReviewMutation()

  const pageData = reportsQuery.data
  const reports = pageData?.content || []
  const totalElements = pageData?.totalElements ?? 0
  const totalPages = pageData?.totalPages ?? 0

  const handleFilterChange = (nextStatus) => {
    setStatusFilter(nextStatus)
    setPage(0)
    setFeedback(null)
  }

  const handleConfirmReportAction = async (payload) => {
    if (!reportDialogTarget?.report) return
    setReportDialogError(null)
    setFeedback(null)

    try {
      await handleReportMutation.mutateAsync({
        reportId: reportDialogTarget.report.id,
        payload,
      })
      const actionLabel =
        payload.action === 'RESOLVE_HIDE'
          ? `Đã xử lý báo cáo #${reportDialogTarget.report.id} và ẩn đánh giá.`
          : `Đã bác bỏ báo cáo #${reportDialogTarget.report.id}.`
      setReportDialogTarget(null)
      setFeedback({ type: 'success', message: actionLabel })
    } catch (err) {
      setReportDialogError(mapReviewErrorMessage(err, 'Không thể xử lý báo cáo này.'))
    }
  }

  const handleConfirmDirectModeration = async (payload) => {
    if (!moderationTarget) return
    setModerationError(null)
    setFeedback(null)

    try {
      const res = await moderateReviewMutation.mutateAsync({
        reviewType: moderationTarget.reviewType,
        reviewId: moderationTarget.reviewId,
        payload,
      })
      const didTransition = Boolean(res?.data)
      setModerationTarget(null)
      setFeedback({
        type: 'success',
        message: didTransition
          ? payload.action === 'UNHIDE'
            ? `Đã khôi phục đánh giá #${moderationTarget.reviewId} về trạng thái hiển thị.`
            : `Đã ẩn đánh giá #${moderationTarget.reviewId}.`
          : `Đánh giá #${moderationTarget.reviewId} đã ở trạng thái mong muốn từ trước (không có thay đổi mới).`,
      })
    } catch (err) {
      setModerationError(mapReviewErrorMessage(err, 'Không thể kiểm duyệt đánh giá này.'))
    }
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="space-y-1">
            <div className="flex items-center gap-2">
              <ShieldAlert className="size-6 text-primary" aria-hidden="true" />
              <h1 className="text-2xl font-bold tracking-tight text-foreground">
                Kiểm duyệt đánh giá
              </h1>
            </div>
            <p className="text-sm text-muted-foreground">
              Quản lý báo cáo và xử lý các đánh giá vi phạm trên SmartShop.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            {typeof pageData?.totalElements === 'number' && (
              <Badge variant="outline" className="min-h-9 px-3 text-xs tabular-nums">
                Tổng theo bộ lọc: {totalElements} báo cáo
              </Badge>
            )}
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="min-h-11 gap-1.5 sm:min-h-9"
              disabled={reportsQuery.isFetching}
              onClick={() => reportsQuery.refetch()}
            >
              <RefreshCw
                className={cn('size-3.5', reportsQuery.isFetching && 'animate-spin')}
                aria-hidden="true"
              />
              Tải lại
            </Button>
          </div>
        </div>

        <Alert className="border-info/30 bg-info/5">
          <Info className="size-4 text-info" aria-hidden="true" />
          <AlertDescription className="text-xs text-muted-foreground">
            Giao diện hiện tích hợp danh sách báo cáo từ người dùng, thao tác xử lý báo cáo (
            <strong className="text-foreground">RESOLVE_HIDE</strong> /{' '}
            <strong className="text-foreground">DISMISS</strong>) và khôi phục trực tiếp (
            <strong className="text-foreground">UNHIDE</strong>). API xem nội dung đánh giá đang{' '}
            <strong className="text-foreground">HIDDEN</strong> hoặc danh sách lịch sử{' '}
            <strong className="text-foreground">Moderation Logs</strong> hiện chưa được cung
            cấp ở Backend.
          </AlertDescription>
        </Alert>

        <AnimatePresence>
          {feedback && (
            <motion.div
              initial={{ opacity: 0, y: -6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.18 }}
            >
              <Alert className="border-success/30 bg-success/10 text-success">
                <CheckCircle2 className="size-4" aria-hidden="true" />
                <AlertTitle>Thành công</AlertTitle>
                <AlertDescription className="text-foreground">
                  {feedback.message}
                </AlertDescription>
              </Alert>
            </motion.div>
          )}
        </AnimatePresence>

        <div
          role="group"
          aria-label="Lọc báo cáo theo trạng thái"
          className="flex flex-wrap items-center gap-2 rounded-xl border border-border/80 bg-card p-3"
        >
          {REPORT_STATUS_FILTERS.map((opt) => {
            const active = statusFilter === opt.value
            return (
              <button
                key={opt.value || 'ALL'}
                type="button"
                aria-pressed={active}
                onClick={() => handleFilterChange(opt.value)}
                className={cn(
                  'inline-flex min-h-11 items-center rounded-lg border px-3.5 text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
                  active
                    ? 'border-primary bg-secondary text-secondary-foreground'
                    : 'border-border bg-card text-foreground hover:bg-muted/60',
                )}
              >
                {opt.label}
              </button>
            )
          })}
        </div>

        {reportsQuery.isLoading ? (
          <div className="space-y-3" aria-label="Đang tải danh sách báo cáo">
            {[1, 2, 3].map((i) => (
              <Skeleton key={i} className="h-44 w-full rounded-xl" />
            ))}
          </div>
        ) : reportsQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải danh sách báo cáo</AlertTitle>
            <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
              <span>{mapReviewErrorMessage(reportsQuery.error, 'Vui lòng thử lại.')}</span>
              <Button
                type="button"
                size="sm"
                variant="outline"
                className="min-h-11 gap-1.5"
                onClick={() => reportsQuery.refetch()}
              >
                <RefreshCw className="size-3.5" aria-hidden="true" />
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : reports.length === 0 ? (
          <Card className="border-dashed border-border bg-card">
            <CardContent className="flex flex-col items-center justify-center gap-2 py-12 text-center">
              <Inbox className="size-8 text-muted-foreground" aria-hidden="true" />
              <p className="text-sm font-medium text-foreground">
                Không có báo cáo nào phù hợp với bộ lọc hiện tại
              </p>
              {statusFilter && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  className="mt-1 min-h-11"
                  onClick={() => handleFilterChange('')}
                >
                  Xem tất cả báo cáo
                </Button>
              )}
            </CardContent>
          </Card>
        ) : (
          <div className="space-y-3">
            {reports.map((report) => (
              <AdminReviewReportCard
                key={report.id}
                report={report}
                onResolveHide={(rep) => {
                  setReportDialogError(null)
                  setReportDialogTarget({ report: rep, action: 'RESOLVE_HIDE' })
                }}
                onDismiss={(rep) => {
                  setReportDialogError(null)
                  setReportDialogTarget({ report: rep, action: 'DISMISS' })
                }}
                onUnhideReview={(rep) => {
                  setModerationError(null)
                  setModerationTarget({
                    reviewType: rep.reviewType,
                    reviewId: rep.reviewId,
                    action: 'UNHIDE',
                  })
                }}
              />
            ))}
          </div>
        )}

        <ReviewPagination
          page={page}
          totalPages={totalPages}
          totalElements={totalElements}
          isFetching={reportsQuery.isFetching && !reportsQuery.isLoading}
          onPageChange={(nextPage) => setPage(Math.max(0, nextPage))}
        />
      </div>

      <AdminReviewReportDialog
        open={Boolean(reportDialogTarget)}
        report={reportDialogTarget?.report}
        action={reportDialogTarget?.action || 'RESOLVE_HIDE'}
        isSubmitting={handleReportMutation.isPending}
        errorMessage={reportDialogError}
        onClose={() => {
          if (!handleReportMutation.isPending) {
            setReportDialogTarget(null)
            setReportDialogError(null)
          }
        }}
        onConfirm={handleConfirmReportAction}
      />

      <AdminReviewModerationDialog
        open={Boolean(moderationTarget)}
        reviewType={moderationTarget?.reviewType || 'PRODUCT'}
        reviewId={moderationTarget?.reviewId}
        action={moderationTarget?.action || 'UNHIDE'}
        isSubmitting={moderateReviewMutation.isPending}
        errorMessage={moderationError}
        onClose={() => {
          if (!moderateReviewMutation.isPending) {
            setModerationTarget(null)
            setModerationError(null)
          }
        }}
        onConfirm={handleConfirmDirectModeration}
      />
    </AppShell>
  )
}
