import { useEffect, useId, useState } from 'react'
import {
  AlertCircle,
  ArrowRight,
  ClipboardList,
  FileText,
  Filter,
  Inbox,
  MessageSquare,
  RefreshCw,
  RotateCcw,
  Shield,
  User,
} from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminSocialPagination } from '@/features/social/components/AdminSocialPagination'
import { useAdminSocialModerationLogsQuery } from '@/features/social/hooks/useAdminSocialModeration'
import {
  SOCIAL_COMMENT_STATUS_LABELS,
  SOCIAL_MODERATION_ACTION_LABELS,
  SOCIAL_POST_STATUS_LABELS,
  formatRelativeTime,
  mapSocialErrorMessage,
} from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const LOG_PAGE_SIZE = 20

const TARGET_TYPE_OPTIONS = [
  { value: '', label: 'Tất cả' },
  { value: 'POST', label: 'Bài viết (POST)' },
  { value: 'COMMENT', label: 'Bình luận (COMMENT)' },
]

const ACTION_BADGE_CLASSES = {
  HIDE: 'border-destructive/40 bg-destructive/10 text-destructive',
  RESOLVE_REPORT_HIDE: 'border-destructive/40 bg-destructive/10 text-destructive',
  ADMIN_DELETE_POST: 'border-destructive/40 bg-destructive/10 text-destructive',
  ADMIN_DELETE_COMMENT: 'border-destructive/40 bg-destructive/10 text-destructive',
  RESTORE:
    'border-emerald-300 bg-emerald-100/80 text-emerald-900 dark:border-emerald-700 dark:bg-emerald-950/60 dark:text-emerald-200',
  DISMISS_REPORT:
    'border-slate-300 bg-slate-100 text-slate-800 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300',
  PIN_POST:
    'border-primary/40 bg-primary/10 text-primary',
  UNPIN_POST:
    'border-slate-300 bg-slate-100 text-slate-800 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300',
  UPDATE_PRIORITY:
    'border-amber-300 bg-amber-100/80 text-amber-900 dark:border-amber-700 dark:bg-amber-950/60 dark:text-amber-200',
  RESET_PRIORITY:
    'border-slate-300 bg-slate-100 text-slate-800 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300',
}

function parsePositiveIntegerInput(rawValue) {
  const trimmed = String(rawValue ?? '').trim()
  if (!trimmed) {
    return { valid: true, value: '' }
  }
  if (!/^\d+$/.test(trimmed)) {
    return { valid: false, value: '' }
  }
  const num = Number(trimmed)
  if (!Number.isSafeInteger(num) || num <= 0) {
    return { valid: false, value: '' }
  }
  return { valid: true, value: trimmed }
}

function formatLogDateTime(isoString) {
  if (!isoString) return '—'
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return '—'
  const relative = formatRelativeTime(isoString)
  const absolute = date.toLocaleString('vi-VN')
  return relative ? `${relative} (${absolute})` : absolute
}

function formatTargetStatus(targetType, status) {
  if (!status) return '—'
  if (targetType === 'POST') {
    return SOCIAL_POST_STATUS_LABELS[status] || status
  }
  if (targetType === 'COMMENT') {
    return SOCIAL_COMMENT_STATUS_LABELS[status] || status
  }
  return status
}

export function AdminSocialModerationLogsSection() {
  const targetTypeId = useId()
  const targetIdInputId = useId()
  const actorUserIdInputId = useId()

  const [draftFilters, setDraftFilters] = useState({
    targetType: '',
    targetId: '',
    actorUserId: '',
  })
  const [appliedFilters, setAppliedFilters] = useState({
    targetType: '',
    targetId: '',
    actorUserId: '',
  })
  const [filterError, setFilterError] = useState(null)
  const [page, setPage] = useState(0)

  const logsQuery = useAdminSocialModerationLogsQuery({
    targetType: appliedFilters.targetType,
    targetId: appliedFilters.targetId,
    actorUserId: appliedFilters.actorUserId,
    page,
    size: LOG_PAGE_SIZE,
  })

  const pageData = logsQuery.data
  const logs = pageData?.content || []
  const totalElements = pageData?.totalElements ?? 0
  const totalPages = pageData?.totalPages ?? 0
  const effectivePage =
    totalPages > 0 ? Math.min(pageData?.number ?? page, totalPages - 1) : 0

  useEffect(() => {
    if (!pageData || logsQuery.isFetching) return undefined
    const targetPage = totalPages > 0 ? Math.min(page, totalPages - 1) : 0
    if (page === targetPage) return undefined

    const frameId = window.requestAnimationFrame(() => {
      setPage(targetPage)
    })
    return () => window.cancelAnimationFrame(frameId)
  }, [logsQuery.isFetching, page, pageData, totalPages])

  const hasAppliedFilters = Boolean(
    appliedFilters.targetType || appliedFilters.targetId || appliedFilters.actorUserId,
  )

  const handleApplyFilters = (event) => {
    event.preventDefault()
    const parsedTarget = parsePositiveIntegerInput(draftFilters.targetId)
    if (!parsedTarget.valid) {
      setFilterError('Target ID phải là số nguyên dương.')
      return
    }
    const parsedActor = parsePositiveIntegerInput(draftFilters.actorUserId)
    if (!parsedActor.valid) {
      setFilterError('Actor User ID phải là số nguyên dương.')
      return
    }

    setFilterError(null)
    setAppliedFilters({
      targetType: draftFilters.targetType,
      targetId: parsedTarget.value,
      actorUserId: parsedActor.value,
    })
    setPage(0)
  }

  const handleResetFilters = () => {
    setFilterError(null)
    setDraftFilters({ targetType: '', targetId: '', actorUserId: '' })
    setAppliedFilters({ targetType: '', targetId: '', actorUserId: '' })
    setPage(0)
  }

  return (
    <div className="space-y-4">
      <Card className="border-border/80 bg-card shadow-xs">
        <CardContent className="p-4 sm:p-5">
          <form onSubmit={handleApplyFilters} className="space-y-4" noValidate>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-sm font-semibold text-foreground">
                <Filter className="size-4 text-primary" aria-hidden="true" />
                <span>Bộ lọc nhật ký kiểm duyệt</span>
              </div>
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={logsQuery.isFetching}
                onClick={() => logsQuery.refetch()}
                className="cursor-pointer"
              >
                <RefreshCw
                  className={cn('size-3.5', logsQuery.isFetching && 'animate-spin')}
                  aria-hidden="true"
                />
                Làm mới
              </Button>
            </div>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
              <div className="space-y-1.5">
                <Label htmlFor={targetTypeId} className="text-xs font-medium">
                  Loại mục tiêu
                </Label>
                <select
                  id={targetTypeId}
                  value={draftFilters.targetType}
                  onChange={(event) =>
                    setDraftFilters((prev) => ({
                      ...prev,
                      targetType: event.target.value,
                    }))
                  }
                  className="flex h-9 w-full rounded-md border border-input bg-background px-3 py-1 text-sm text-foreground shadow-xs focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none"
                >
                  {TARGET_TYPE_OPTIONS.map((option) => (
                    <option key={option.value || 'ALL'} value={option.value}>
                      {option.label}
                    </option>
                  ))}
                </select>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor={targetIdInputId} className="text-xs font-medium">
                  Target ID
                </Label>
                <Input
                  id={targetIdInputId}
                  type="text"
                  inputMode="numeric"
                  value={draftFilters.targetId}
                  onChange={(event) => {
                    setDraftFilters((prev) => ({ ...prev, targetId: event.target.value }))
                    if (filterError) setFilterError(null)
                  }}
                  placeholder="Ví dụ: 42"
                />
              </div>

              <div className="space-y-1.5">
                <Label htmlFor={actorUserIdInputId} className="text-xs font-medium">
                  Actor User ID
                </Label>
                <Input
                  id={actorUserIdInputId}
                  type="text"
                  inputMode="numeric"
                  value={draftFilters.actorUserId}
                  onChange={(event) => {
                    setDraftFilters((prev) => ({
                      ...prev,
                      actorUserId: event.target.value,
                    }))
                    if (filterError) setFilterError(null)
                  }}
                  placeholder="Ví dụ: 1"
                />
              </div>
            </div>

            {filterError && (
              <p role="alert" className="text-xs text-destructive">
                {filterError}
              </p>
            )}

            <div className="flex flex-wrap items-center justify-between gap-3">
              <div className="flex flex-wrap items-center gap-1.5 text-xs text-muted-foreground">
                <span>Đang áp dụng:</span>
                {!hasAppliedFilters ? (
                  <Badge variant="secondary">Tất cả nhật ký</Badge>
                ) : (
                  <>
                    {appliedFilters.targetType && (
                      <Badge variant="secondary">
                        Loại: {appliedFilters.targetType}
                      </Badge>
                    )}
                    {appliedFilters.targetId && (
                      <Badge variant="secondary">
                        Target #{appliedFilters.targetId}
                      </Badge>
                    )}
                    {appliedFilters.actorUserId && (
                      <Badge variant="secondary">
                        Admin #{appliedFilters.actorUserId}
                      </Badge>
                    )}
                  </>
                )}
              </div>

              <div className="flex items-center gap-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={logsQuery.isFetching}
                  onClick={handleResetFilters}
                  className="cursor-pointer"
                >
                  <RotateCcw className="size-3.5" aria-hidden="true" />
                  Đặt lại
                </Button>
                <Button
                  type="submit"
                  size="sm"
                  disabled={logsQuery.isFetching}
                  className="cursor-pointer"
                >
                  Áp dụng
                </Button>
              </div>
            </div>
          </form>
        </CardContent>
      </Card>

      {logsQuery.isLoading ? (
        <div className="space-y-3">
          {Array.from({ length: 3 }).map((_, idx) => (
            <Card key={idx} className="border-border/80">
              <CardContent className="space-y-2.5 p-4">
                <div className="flex items-center justify-between gap-2">
                  <Skeleton className="h-5 w-44" />
                  <Skeleton className="h-4 w-32" />
                </div>
                <Skeleton className="h-10 w-full rounded-lg" />
              </CardContent>
            </Card>
          ))}
        </div>
      ) : logsQuery.isError ? (
        <Alert variant="destructive" className="rounded-2xl">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertTitle>Không thể tải nhật ký kiểm duyệt</AlertTitle>
          <AlertDescription className="mt-1 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <span>
              {mapSocialErrorMessage(
                logsQuery.error,
                'Đã xảy ra lỗi khi tải nhật ký kiểm duyệt Social.',
              )}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => logsQuery.refetch()}
              className="w-fit cursor-pointer bg-card"
            >
              <RefreshCw className="size-3.5" aria-hidden="true" />
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : logs.length === 0 ? (
        <Card className="border-dashed border-border bg-card/60">
          <CardContent className="flex flex-col items-center justify-center px-6 py-12 text-center">
            <div className="mb-3 flex size-12 items-center justify-center rounded-2xl bg-muted text-muted-foreground">
              <Inbox className="size-6" aria-hidden="true" />
            </div>
            <h2 className="text-base font-semibold text-foreground">
              Chưa có nhật ký kiểm duyệt phù hợp
            </h2>
            <p className="mt-1 max-w-md text-sm text-muted-foreground">
              {hasAppliedFilters
                ? 'Không tìm thấy bản ghi nhật ký nào khớp với bộ lọc hiện tại.'
                : 'Chưa có thao tác kiểm duyệt Social nào được ghi nhận.'}
            </p>
            {hasAppliedFilters && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handleResetFilters}
                className="mt-4 cursor-pointer"
              >
                <RotateCcw className="size-3.5" aria-hidden="true" />
                Xóa bộ lọc
              </Button>
            )}
          </CardContent>
        </Card>
      ) : (
        <div className="space-y-3">
          {logs.map((log) => {
            const isPost = log.targetType === 'POST'
            const actionLabel =
              SOCIAL_MODERATION_ACTION_LABELS[log.action] || log.action
            const beforeLabel = formatTargetStatus(log.targetType, log.statusBefore)
            const afterLabel = formatTargetStatus(log.targetType, log.statusAfter)

            return (
              <Card key={log.id} className="border-border/80 bg-card shadow-xs">
                <CardContent className="space-y-3 p-4">
                  <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-xs font-semibold text-foreground">
                        Nhật ký #{log.id}
                      </span>
                      <Badge variant="outline" className="gap-1">
                        {isPost ? (
                          <FileText className="size-3.5 text-primary" aria-hidden="true" />
                        ) : (
                          <MessageSquare
                            className="size-3.5 text-primary"
                            aria-hidden="true"
                          />
                        )}
                        <span>
                          {isPost ? 'Bài viết' : 'Bình luận'} #{log.targetId}
                        </span>
                      </Badge>
                      <Badge
                        variant="outline"
                        className={cn(
                          'text-xs font-medium',
                          ACTION_BADGE_CLASSES[log.action],
                        )}
                      >
                        {actionLabel}
                      </Badge>
                    </div>

                    <span className="text-xs text-muted-foreground tabular-nums">
                      {formatLogDateTime(log.createdAt)}
                    </span>
                  </div>

                  <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-muted-foreground">
                    <span className="inline-flex items-center gap-1">
                      <Shield className="size-3.5 text-primary" aria-hidden="true" />
                      Admin #{log.actorUserId}
                    </span>
                    <span className="inline-flex items-center gap-1">
                      <User className="size-3.5" aria-hidden="true" />
                      Tác giả #{log.targetAuthorUserId}
                    </span>
                    {log.reportId != null && (
                      <span className="inline-flex items-center gap-1 font-medium text-foreground">
                        <ClipboardList className="size-3.5 text-primary" aria-hidden="true" />
                        Báo cáo #{log.reportId}
                      </span>
                    )}
                    {(log.statusBefore || log.statusAfter) && (
                      <span className="inline-flex items-center gap-1.5 text-foreground">
                        <Badge variant="secondary" className="text-[11px]">
                          {beforeLabel}
                        </Badge>
                        <ArrowRight className="size-3 text-muted-foreground" aria-hidden="true" />
                        <Badge variant="secondary" className="text-[11px]">
                          {afterLabel}
                        </Badge>
                      </span>
                    )}
                  </div>

                  {log.reason && (
                    <div className="rounded-lg border border-border/70 bg-muted/30 px-3 py-2">
                      <p className="text-[11px] font-medium text-muted-foreground">
                        Lý do / Ghi chú
                      </p>
                      <p className="mt-0.5 whitespace-pre-wrap break-words text-sm text-foreground">
                        {log.reason}
                      </p>
                    </div>
                  )}
                </CardContent>
              </Card>
            )
          })}

          <AdminSocialPagination
            page={effectivePage}
            totalPages={totalPages}
            totalElements={totalElements}
            size={pageData?.size ?? LOG_PAGE_SIZE}
            itemLabel="nhật ký"
            isFetching={logsQuery.isFetching}
            onPageChange={setPage}
          />
        </div>
      )}
    </div>
  )
}
