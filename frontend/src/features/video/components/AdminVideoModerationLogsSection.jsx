import { useState } from 'react'
import { AlertCircle, ClipboardList, RefreshCw, RotateCcw } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminVideoPagination } from '@/features/video/components/AdminVideoPagination'
import { useAdminVideoModerationLogsQuery } from '@/features/video/hooks/useAdminVideos'
import {
  VIDEO_MODERATION_ACTION_LABELS,
  VIDEO_MODERATION_TARGET_LABELS,
  formatAdminVideoDateTime,
  mapAdminVideoErrorMessage,
} from '@/features/video/utils/adminVideoFormatters'

const LOG_PAGE_SIZE = 20

const TARGET_TYPE_OPTIONS = [
  { value: '', label: 'Tất cả đối tượng' },
  { value: 'VIDEO', label: VIDEO_MODERATION_TARGET_LABELS.VIDEO },
  { value: 'VIDEO_COMMENT', label: VIDEO_MODERATION_TARGET_LABELS.VIDEO_COMMENT },
]

const ACTION_OPTIONS = [
  { value: '', label: 'Tất cả hành động' },
  { value: 'ADMIN_DELETE_VIDEO', label: VIDEO_MODERATION_ACTION_LABELS.ADMIN_DELETE_VIDEO },
  { value: 'ADMIN_DELETE_COMMENT', label: VIDEO_MODERATION_ACTION_LABELS.ADMIN_DELETE_COMMENT },
  { value: 'PIN_VIDEO', label: VIDEO_MODERATION_ACTION_LABELS.PIN_VIDEO },
  { value: 'UNPIN_VIDEO', label: VIDEO_MODERATION_ACTION_LABELS.UNPIN_VIDEO },
  { value: 'UPDATE_PRIORITY', label: VIDEO_MODERATION_ACTION_LABELS.UPDATE_PRIORITY },
  { value: 'RESET_PRIORITY', label: VIDEO_MODERATION_ACTION_LABELS.RESET_PRIORITY },
]

export function AdminVideoModerationLogsSection() {
  const [targetType, setTargetType] = useState('')
  const [targetIdInput, setTargetIdInput] = useState('')
  const [actorUserIdInput, setActorUserIdInput] = useState('')
  const [action, setAction] = useState('')
  const [page, setPage] = useState(0)

  const logsQuery = useAdminVideoModerationLogsQuery({
    targetType,
    targetId: targetIdInput,
    actorUserId: actorUserIdInput,
    action,
    page,
    size: LOG_PAGE_SIZE,
  })

  const pageData = logsQuery.data
  const logs = pageData?.content || []
  const hasFilters = Boolean(targetType || targetIdInput || actorUserIdInput || action)

  const handleReset = () => {
    setTargetType('')
    setTargetIdInput('')
    setActorUserIdInput('')
    setAction('')
    setPage(0)
  }

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-1 gap-3 rounded-xl border border-border/80 bg-card p-4 sm:grid-cols-2 lg:grid-cols-5">
        <select
          value={targetType}
          onChange={(e) => {
            setTargetType(e.target.value)
            setPage(0)
          }}
          aria-label="Lọc theo loại đối tượng"
          className="h-10 rounded-lg border border-input bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          {TARGET_TYPE_OPTIONS.map((opt) => (
            <option key={opt.value || 'all'} value={opt.value}>
              {opt.label}
            </option>
          ))}
        </select>

        <select
          value={action}
          onChange={(e) => {
            setAction(e.target.value)
            setPage(0)
          }}
          aria-label="Lọc theo hành động"
          className="h-10 rounded-lg border border-input bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          {ACTION_OPTIONS.map((opt) => (
            <option key={opt.value || 'all'} value={opt.value}>
              {opt.label}
            </option>
          ))}
        </select>

        <Input
          type="number"
          min="1"
          inputMode="numeric"
          value={targetIdInput}
          onChange={(e) => {
            setTargetIdInput(e.target.value)
            setPage(0)
          }}
          placeholder="Target ID..."
          aria-label="Lọc theo Target ID"
          className="h-10"
        />

        <Input
          type="number"
          min="1"
          inputMode="numeric"
          value={actorUserIdInput}
          onChange={(e) => {
            setActorUserIdInput(e.target.value)
            setPage(0)
          }}
          placeholder="Admin User ID..."
          aria-label="Lọc theo Admin User ID"
          className="h-10"
        />

        <div className="flex items-center gap-2">
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => logsQuery.refetch()}
            disabled={logsQuery.isFetching}
            className="h-10 flex-1 cursor-pointer gap-1.5"
          >
            <RefreshCw
              className={`size-4 ${logsQuery.isFetching ? 'animate-spin' : ''}`}
              aria-hidden="true"
            />
            Làm mới
          </Button>
          {hasFilters && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={handleReset}
              className="h-10 cursor-pointer px-2.5"
              title="Xóa bộ lọc"
            >
              <RotateCcw className="size-4" aria-hidden="true" />
            </Button>
          )}
        </div>
      </div>

      {logsQuery.isLoading ? (
        <div className="space-y-3">
          {Array.from({ length: 4 }).map((_, idx) => (
            <Skeleton key={idx} className="h-28 w-full rounded-xl" />
          ))}
        </div>
      ) : logsQuery.isError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="flex items-center justify-between gap-2">
            <span>
              {mapAdminVideoErrorMessage(
                logsQuery.error,
                'Không thể tải nhật ký kiểm duyệt video.',
              )}
            </span>
            <Button type="button" variant="outline" size="sm" onClick={() => logsQuery.refetch()}>
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : logs.length === 0 ? (
        <Card className="border-dashed border-border">
          <CardContent className="flex flex-col items-center justify-center py-12 text-center">
            <ClipboardList className="mb-3 size-8 text-muted-foreground/60" aria-hidden="true" />
            <p className="text-sm font-semibold text-foreground">
              Chưa có nhật ký kiểm duyệt phù hợp
            </p>
            <p className="mt-1 text-xs text-muted-foreground">
              Các thao tác xóa video, xóa bình luận và chỉnh Pin/Priority sẽ được ghi lại tại đây.
            </p>
          </CardContent>
        </Card>
      ) : (
        <div className="space-y-3">
          {logs.map((log) => (
            <Card key={log.id} className="border-border/80">
              <CardContent className="space-y-2 p-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="rounded-full bg-primary/12 px-2.5 py-0.5 text-xs font-semibold text-primary">
                      {VIDEO_MODERATION_ACTION_LABELS[log.action] || log.action}
                    </span>
                    <span className="rounded-full bg-muted px-2.5 py-0.5 text-xs font-medium text-foreground">
                      {VIDEO_MODERATION_TARGET_LABELS[log.targetType] || log.targetType} #{log.targetId}
                    </span>
                    <span className="text-xs text-muted-foreground">Log #{log.id}</span>
                  </div>
                  <span className="text-xs text-muted-foreground">
                    {formatAdminVideoDateTime(log.createdAt)}
                  </span>
                </div>

                <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
                  <span>
                    Admin thực hiện:{' '}
                    <strong className="text-foreground">
                      {log.actorName || `User #${log.actorUserId}`}
                    </strong>{' '}
                    (#{log.actorUserId})
                  </span>
                  <span>
                    Tác giả nội dung:{' '}
                    <strong className="text-foreground">
                      {log.targetAuthorName || `User #${log.targetAuthorUserId}`}
                    </strong>{' '}
                    (#{log.targetAuthorUserId})
                  </span>
                </div>

                {(log.beforeState || log.afterState) && (
                  <div className="grid grid-cols-1 gap-2 rounded-lg bg-muted/35 p-2.5 text-xs sm:grid-cols-2">
                    <div>
                      <span className="font-medium text-muted-foreground">Trước: </span>
                      <span className="break-words text-foreground">{log.beforeState || '—'}</span>
                    </div>
                    <div>
                      <span className="font-medium text-muted-foreground">Sau: </span>
                      <span className="break-words text-foreground">{log.afterState || '—'}</span>
                    </div>
                  </div>
                )}

                {log.reason && (
                  <p className="text-xs text-foreground">
                    <span className="font-medium text-muted-foreground">Lý do: </span>
                    {log.reason}
                  </p>
                )}
              </CardContent>
            </Card>
          ))}

          <AdminVideoPagination
            page={pageData?.number ?? page}
            totalPages={pageData?.totalPages ?? 0}
            totalElements={pageData?.totalElements ?? 0}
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
