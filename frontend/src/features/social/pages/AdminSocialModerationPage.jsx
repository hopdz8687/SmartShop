import { useState } from 'react'
import {
  AlertCircle,
  CheckCircle2,
  ClipboardList,
  FileText,
  Inbox,
  RefreshCw,
  ShieldAlert,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminSocialDirectModerationDialog } from '@/features/social/components/AdminSocialDirectModerationDialog'
import { AdminSocialHandleReportDialog } from '@/features/social/components/AdminSocialHandleReportDialog'
import { AdminSocialModerationLogsSection } from '@/features/social/components/AdminSocialModerationLogsSection'
import { AdminSocialPagination } from '@/features/social/components/AdminSocialPagination'
import { AdminSocialPostsSection } from '@/features/social/components/AdminSocialPostsSection'
import { AdminSocialReportCard } from '@/features/social/components/AdminSocialReportCard'
import {
  useAdminSocialReportsQuery,
  useHandleSocialReportMutation,
  useModerateSocialCommentMutation,
  useModerateSocialPostMutation,
} from '@/features/social/hooks/useAdminSocialModeration'
import {
  SOCIAL_REPORT_STATUS_LABELS,
  mapSocialErrorMessage,
} from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const PAGE_SIZE = 20

const REPORT_STATUS_FILTERS = [
  { value: '', label: 'Tất cả' },
  { value: 'PENDING', label: SOCIAL_REPORT_STATUS_LABELS.PENDING },
  { value: 'RESOLVED_HIDDEN', label: SOCIAL_REPORT_STATUS_LABELS.RESOLVED_HIDDEN },
  { value: 'DISMISSED', label: SOCIAL_REPORT_STATUS_LABELS.DISMISSED },
]

const EMPTY_STATE_BY_STATUS = {
  '': {
    title: 'Chưa có báo cáo nào',
    description: 'Hiện chưa có báo cáo bài viết hoặc bình luận nào từ cộng đồng SmartShop.',
  },
  PENDING: {
    title: 'Không có báo cáo chờ xử lý',
    description: 'Tất cả báo cáo mới đều đã được kiểm duyệt hoặc chưa có báo cáo chờ duyệt.',
  },
  RESOLVED_HIDDEN: {
    title: 'Chưa có báo cáo đã ẩn nội dung',
    description: 'Không tìm thấy báo cáo nào đã được xử lý theo hướng ẩn nội dung.',
  },
  DISMISSED: {
    title: 'Chưa có báo cáo đã bác bỏ',
    description: 'Không tìm thấy báo cáo nào đã bị bác bỏ.',
  },
}

export function AdminSocialModerationPage() {
  const [activeTab, setActiveTab] = useState('posts')
  const [statusFilter, setStatusFilter] = useState('PENDING')
  const [page, setPage] = useState(0)
  const [handleTarget, setHandleTarget] = useState(null)
  const [handleError, setHandleError] = useState(null)
  const [directTarget, setDirectTarget] = useState(null)
  const [directError, setDirectError] = useState(null)
  const [feedback, setFeedback] = useState(null)

  const reportsQuery = useAdminSocialReportsQuery({
    status: statusFilter,
    page,
    size: PAGE_SIZE,
  })
  const handleReportMutation = useHandleSocialReportMutation()
  const moderatePostMutation = useModerateSocialPostMutation()
  const moderateCommentMutation = useModerateSocialCommentMutation()
  const isDirectSubmitting =
    moderatePostMutation.isPending || moderateCommentMutation.isPending

  const pageData = reportsQuery.data
  const reports = pageData?.content || []
  const totalElements = pageData?.totalElements ?? 0
  const totalPages = pageData?.totalPages ?? 0
  const emptyState = EMPTY_STATE_BY_STATUS[statusFilter] || EMPTY_STATE_BY_STATUS['']

  const handleStatusFilterChange = (nextStatus) => {
    if (nextStatus === statusFilter) return
    setStatusFilter(nextStatus)
    setPage(0)
    setFeedback(null)
  }

  const handleOpenReportDialog = (report, action) => {
    setHandleError(null)
    setHandleTarget({ report, action })
  }

  const handleConfirmReport = async (note) => {
    if (!handleTarget?.report || !handleTarget?.action) return
    const { report, action } = handleTarget
    setHandleError(null)

    try {
      await handleReportMutation.mutateAsync({
        reportId: report.id,
        action,
        note,
        targetType: report.targetType,
        targetId: report.targetId,
      })
      setHandleTarget(null)
      setHandleError(null)
      setFeedback(
        action === 'RESOLVE_HIDE'
          ? `Đã xử lý báo cáo #${report.id} và chuyển sang RESOLVED_HIDDEN.`
          : `Đã bác bỏ báo cáo #${report.id} (DISMISSED).`,
      )
    } catch (err) {
      setHandleError(
        mapSocialErrorMessage(err, 'Không thể xử lý báo cáo. Vui lòng thử lại.'),
      )
    }
  }

  const handleOpenDirectModeration = (report, action) => {
    if (!report?.targetPreview) return
    setDirectError(null)
    setDirectTarget({
      target: {
        targetType: report.targetType,
        targetId: report.targetId,
        targetStatus: report.targetPreview.targetStatus,
        contentPreview: report.targetPreview.contentPreview ?? null,
        postId: report.targetType === 'POST' ? report.targetId : null,
      },
      action,
    })
  }

  const handleConfirmDirectModeration = async (reason) => {
    if (!directTarget?.target || !directTarget?.action) return
    const { target, action } = directTarget
    setDirectError(null)

    try {
      if (target.targetType === 'POST') {
        await moderatePostMutation.mutateAsync({
          postId: target.targetId,
          action,
          reason,
        })
        setFeedback(
          action === 'HIDE'
            ? `Đã ẩn trực tiếp bài viết #${target.targetId}.`
            : `Đã khôi phục bài viết #${target.targetId}.`,
        )
      } else {
        await moderateCommentMutation.mutateAsync({
          commentId: target.targetId,
          action,
          reason,
          postId: target.postId,
        })
        setFeedback(
          action === 'HIDE'
            ? `Đã ẩn trực tiếp bình luận #${target.targetId} (và nhánh con hiển thị nếu có).`
            : `Đã khôi phục bình luận #${target.targetId} theo batch kiểm duyệt.`,
        )
      }
      setDirectTarget(null)
      setDirectError(null)
    } catch (err) {
      setDirectError(
        mapSocialErrorMessage(err, 'Không thể kiểm duyệt nội dung. Vui lòng thử lại.'),
      )
    }
  }

  return (
    <AppShell>
      <div className="mx-auto w-full max-w-7xl space-y-6 px-4 py-6 pb-10 sm:px-6">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-start gap-3">
            <div className="flex size-11 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
              <ShieldAlert className="size-5" aria-hidden="true" />
            </div>
            <div>
              <h1 className="text-xl font-bold tracking-tight text-foreground sm:text-2xl">
                Quản lý & Kiểm duyệt Social
              </h1>
              <p className="mt-0.5 text-sm text-muted-foreground">
                Quản lý toàn bộ bài viết cộng đồng, điều phối Pin / Priority, xử lý báo cáo vi phạm và theo dõi nhật ký kiểm duyệt.
              </p>
            </div>
          </div>

          {activeTab === 'reports' && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              disabled={reportsQuery.isFetching}
              onClick={() => reportsQuery.refetch()}
              className="w-fit cursor-pointer"
            >
              <RefreshCw
                className={cn('size-4', reportsQuery.isFetching && 'animate-spin')}
                aria-hidden="true"
              />
              Làm mới
            </Button>
          )}
        </div>

        <div
          role="tablist"
          aria-label="Phân mục kiểm duyệt Social"
          className="inline-flex flex-wrap rounded-xl border border-border bg-muted/40 p-1"
        >
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'posts'}
            onClick={() => setActiveTab('posts')}
            className={cn(
              'inline-flex cursor-pointer items-center gap-2 rounded-lg px-4 py-2 text-sm font-medium transition-colors',
              activeTab === 'posts'
                ? 'bg-card text-foreground shadow-xs'
                : 'text-muted-foreground hover:text-foreground',
            )}
          >
            <FileText className="size-4" aria-hidden="true" />
            Bài viết
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'reports'}
            onClick={() => setActiveTab('reports')}
            className={cn(
              'inline-flex cursor-pointer items-center gap-2 rounded-lg px-4 py-2 text-sm font-medium transition-colors',
              activeTab === 'reports'
                ? 'bg-card text-foreground shadow-xs'
                : 'text-muted-foreground hover:text-foreground',
            )}
          >
            <ShieldAlert className="size-4" aria-hidden="true" />
            Báo cáo
          </button>
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'logs'}
            onClick={() => setActiveTab('logs')}
            className={cn(
              'inline-flex cursor-pointer items-center gap-2 rounded-lg px-4 py-2 text-sm font-medium transition-colors',
              activeTab === 'logs'
                ? 'bg-card text-foreground shadow-xs'
                : 'text-muted-foreground hover:text-foreground',
            )}
          >
            <ClipboardList className="size-4" aria-hidden="true" />
            Nhật ký kiểm duyệt
          </button>
        </div>

        {activeTab === 'posts' ? (
          <AdminSocialPostsSection />
        ) : activeTab === 'logs' ? (
          <AdminSocialModerationLogsSection />
        ) : (
          <div className="space-y-4">
            <div
              role="group"
              aria-label="Lọc báo cáo theo trạng thái"
              className="flex flex-wrap items-center gap-2"
            >
              {REPORT_STATUS_FILTERS.map((option) => {
                const isSelected = statusFilter === option.value
                return (
                  <Button
                    key={option.value || 'ALL'}
                    type="button"
                    variant={isSelected ? 'default' : 'outline'}
                    size="sm"
                    aria-pressed={isSelected}
                    onClick={() => handleStatusFilterChange(option.value)}
                    className="cursor-pointer rounded-full"
                  >
                    {option.label}
                  </Button>
                )
              })}
            </div>

            {feedback && (
              <Alert className="border-emerald-300 bg-emerald-50 text-emerald-950 dark:border-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-100">
                <CheckCircle2 className="size-4" aria-hidden="true" />
                <AlertDescription className="flex items-center justify-between gap-2 text-sm">
                  <span>{feedback}</span>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon-xs"
                    aria-label="Đóng thông báo"
                    onClick={() => setFeedback(null)}
                    className="cursor-pointer"
                  >
                    <X className="size-3.5" aria-hidden="true" />
                  </Button>
                </AlertDescription>
              </Alert>
            )}

            {reportsQuery.isLoading ? (
              <div className="space-y-4">
                {Array.from({ length: 3 }).map((_, idx) => (
                  <Card key={idx} className="border-border/80">
                    <CardContent className="space-y-3 p-5">
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <Skeleton className="h-5 w-48" />
                        <Skeleton className="h-4 w-32" />
                      </div>
                      <Skeleton className="h-12 w-full rounded-xl" />
                      <Skeleton className="h-20 w-full rounded-xl" />
                    </CardContent>
                  </Card>
                ))}
              </div>
            ) : reportsQuery.isError ? (
              <Alert variant="destructive" className="rounded-2xl">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Không thể tải danh sách báo cáo</AlertTitle>
                <AlertDescription className="mt-1 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                  <span>
                    {mapSocialErrorMessage(
                      reportsQuery.error,
                      'Đã xảy ra lỗi khi tải danh sách báo cáo Social.',
                    )}
                  </span>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => reportsQuery.refetch()}
                    className="w-fit cursor-pointer bg-card"
                  >
                    <RefreshCw className="size-3.5" aria-hidden="true" />
                    Thử lại
                  </Button>
                </AlertDescription>
              </Alert>
            ) : reports.length === 0 ? (
              <Card className="border-dashed border-border bg-card/60">
                <CardContent className="flex flex-col items-center justify-center px-6 py-12 text-center">
                  <div className="mb-3 flex size-12 items-center justify-center rounded-2xl bg-muted text-muted-foreground">
                    <Inbox className="size-6" aria-hidden="true" />
                  </div>
                  <h2 className="text-base font-semibold text-foreground">
                    {emptyState.title}
                  </h2>
                  <p className="mt-1 max-w-md text-sm text-muted-foreground">
                    {emptyState.description}
                  </p>
                </CardContent>
              </Card>
            ) : (
              <div className="space-y-4">
                {reports.map((report) => (
                  <AdminSocialReportCard
                    key={report.id}
                    report={report}
                    onHandleReport={handleOpenReportDialog}
                    onDirectModerate={handleOpenDirectModeration}
                  />
                ))}

                <AdminSocialPagination
                  page={pageData?.number ?? page}
                  totalPages={totalPages}
                  totalElements={totalElements}
                  size={pageData?.size ?? PAGE_SIZE}
                  itemLabel="báo cáo"
                  isFetching={reportsQuery.isFetching}
                  onPageChange={setPage}
                />
              </div>
            )}
          </div>
        )}
      </div>

      <AdminSocialHandleReportDialog
        open={Boolean(handleTarget)}
        report={handleTarget?.report || null}
        action={handleTarget?.action || null}
        isSubmitting={handleReportMutation.isPending}
        errorMessage={handleError}
        onClose={() => {
          if (!handleReportMutation.isPending) {
            setHandleTarget(null)
            setHandleError(null)
          }
        }}
        onConfirm={handleConfirmReport}
      />

      <AdminSocialDirectModerationDialog
        open={Boolean(directTarget)}
        target={directTarget?.target || null}
        action={directTarget?.action || null}
        isSubmitting={isDirectSubmitting}
        errorMessage={directError}
        onClose={() => {
          if (!isDirectSubmitting) {
            setDirectTarget(null)
            setDirectError(null)
          }
        }}
        onConfirm={handleConfirmDirectModeration}
      />
    </AppShell>
  )
}
