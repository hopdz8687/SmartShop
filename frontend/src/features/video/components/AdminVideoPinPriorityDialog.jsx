import { useId, useState } from 'react'
import { AlertCircle, AlertTriangle, Loader2, Pin, RotateCcw } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'
import { isVideoPriorityExpired } from '@/features/video/utils/adminVideoFormatters'

const MAX_REASON_LENGTH = 1000

function toDatetimeLocalValue(isoString) {
  if (!isoString || typeof isoString !== 'string') return ''
  const match = isoString.match(/^(\d{4}-\d{2}-\d{2}T\d{2}:\d{2})/)
  return match ? match[1] : ''
}

function toBackendLocalDateTime(datetimeLocalValue) {
  if (!datetimeLocalValue || typeof datetimeLocalValue !== 'string') return null
  const trimmed = datetimeLocalValue.trim()
  if (!trimmed) return null
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/.test(trimmed)) {
    return `${trimmed}:00`
  }
  if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}$/.test(trimmed)) {
    return trimmed
  }
  return null
}

function getNowHoChiMinhLocalString() {
  const formatted = new Intl.DateTimeFormat('sv-SE', {
    timeZone: 'Asia/Ho_Chi_Minh',
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  }).format(new Date())
  return formatted.replace(' ', 'T')
}

function PinPriorityFormContent({
  video,
  isSubmitting,
  errorMessage,
  onClose,
  onSave,
  onReset,
}) {
  const pinnedId = useId()
  const levelId = useId()
  const untilId = useId()
  const clearUntilId = useId()
  const reasonId = useId()

  const initialPinned = Boolean(video.pinned)
  const initialLevel = Number.isInteger(video.priorityLevel) ? video.priorityLevel : 0
  const initialUntilInput = toDatetimeLocalValue(video.priorityUntil)

  const [pinned, setPinned] = useState(initialPinned)
  const [priorityLevelInput, setPriorityLevelInput] = useState(String(initialLevel))
  const [priorityUntilInput, setPriorityUntilInput] = useState(initialUntilInput)
  const [clearPriorityUntil, setClearPriorityUntil] = useState(false)
  const [reason, setReason] = useState('')
  const [localError, setLocalError] = useState(null)
  const [confirmingReset, setConfirmingReset] = useState(false)

  const expired = isVideoPriorityExpired(video)
  const hasExistingPriority =
    initialPinned || initialLevel > 0 || Boolean(video.priorityUntil)

  const trimmedLevel = priorityLevelInput.trim()
  const parsedLevel = /^\d+$/.test(trimmedLevel) ? Number(trimmedLevel) : NaN
  const untilChanged = clearPriorityUntil
    ? Boolean(initialUntilInput)
    : priorityUntilInput !== initialUntilInput

  const hasChanges =
    pinned !== initialPinned ||
    parsedLevel !== initialLevel ||
    untilChanged

  const handleSubmit = (event) => {
    event.preventDefault()
    if (isSubmitting) return
    setLocalError(null)

    if (!/^\d+$/.test(trimmedLevel)) {
      setLocalError('Mức ưu tiên phải là số nguyên từ 0 đến 1000.')
      return
    }
    const level = Number(trimmedLevel)
    if (!Number.isInteger(level) || level < 0 || level > 1000) {
      setLocalError('Mức ưu tiên phải nằm trong khoảng 0–1000.')
      return
    }

    if (reason.trim().length > MAX_REASON_LENGTH) {
      setLocalError('Lý do không được vượt quá 1.000 ký tự.')
      return
    }

    let nextPriorityUntil = null
    if (!clearPriorityUntil && priorityUntilInput) {
      nextPriorityUntil = toBackendLocalDateTime(priorityUntilInput)
      if (!nextPriorityUntil) {
        setLocalError('Định dạng thời hạn ưu tiên không hợp lệ.')
        return
      }
      if (untilChanged && nextPriorityUntil <= getNowHoChiMinhLocalString()) {
        setLocalError('Thời hạn ưu tiên phải lớn hơn thời điểm hiện tại (giờ Việt Nam).')
        return
      }
    }

    if (!hasChanges) {
      setLocalError('Chưa có thay đổi nào so với cấu hình hiện tại.')
      return
    }

    const payload = {
      pinned,
      priorityLevel: level,
      reason: reason.trim() || undefined,
    }
    if (clearPriorityUntil) {
      payload.clearPriorityUntil = true
    } else if (untilChanged && nextPriorityUntil) {
      payload.priorityUntil = nextPriorityUntil
    }

    onSave?.(payload)
  }

  const handleResetConfirm = () => {
    if (isSubmitting) return
    setLocalError(null)
    if (reason.trim().length > MAX_REASON_LENGTH) {
      setLocalError('Lý do không được vượt quá 1.000 ký tự.')
      return
    }
    onReset?.(reason.trim() || undefined)
  }

  const displayError = localError || errorMessage

  return (
    <form onSubmit={handleSubmit} className="space-y-4">
      {expired && (
        <Alert className="border-amber-500/40 bg-amber-500/10 text-amber-800 dark:text-amber-300">
          <AlertTriangle className="size-4" aria-hidden="true" />
          <AlertDescription className="text-xs">
            Cấu hình Pin/Priority hiện tại của video đã hết hạn nên không còn tác dụng trên Public Video Feed.
          </AlertDescription>
        </Alert>
      )}

      {displayError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="text-xs">{displayError}</AlertDescription>
        </Alert>
      )}

      <div className="flex items-center justify-between rounded-lg border border-border/80 bg-muted/30 p-3">
        <div className="space-y-0.5">
          <Label htmlFor={pinnedId} className="text-sm font-medium text-foreground">
            Ghim video (is_pinned)
          </Label>
          <p className="text-xs text-muted-foreground">
            Video được ghim luôn đứng trước nhóm không ghim trên Public Video Feed.
          </p>
        </div>
        <input
          id={pinnedId}
          type="checkbox"
          checked={pinned}
          onChange={(e) => setPinned(e.target.checked)}
          disabled={isSubmitting}
          className="size-4 cursor-pointer accent-primary"
        />
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={levelId} className="text-sm font-medium">
          Mức ưu tiên (0 – 1000)
        </Label>
        <Input
          id={levelId}
          type="number"
          min={0}
          max={1000}
          step={1}
          value={priorityLevelInput}
          onChange={(e) => setPriorityLevelInput(e.target.value)}
          disabled={isSubmitting}
        />
        <p className="text-xs text-muted-foreground">
          Trong cùng nhóm ghim hoặc không ghim, video có mức ưu tiên cao hơn đứng trước.
        </p>
      </div>

      <div className="space-y-2 rounded-lg border border-border/80 p-3">
        <div className="space-y-1.5">
          <Label htmlFor={untilId} className="text-sm font-medium">
            Thời hạn ưu tiên (tùy chọn)
          </Label>
          <Input
            id={untilId}
            type="datetime-local"
            value={clearPriorityUntil ? '' : priorityUntilInput}
            onChange={(e) => {
              setClearPriorityUntil(false)
              setPriorityUntilInput(e.target.value)
            }}
            disabled={isSubmitting || clearPriorityUntil}
          />
          <p className="text-xs text-muted-foreground">
            Để trống hoặc xóa thời hạn nghĩa là cấu hình có hiệu lực vô thời hạn.
          </p>
        </div>

        {(initialUntilInput || priorityUntilInput) && (
          <label
            htmlFor={clearUntilId}
            className="flex cursor-pointer items-center gap-2 text-xs text-foreground"
          >
            <input
              id={clearUntilId}
              type="checkbox"
              checked={clearPriorityUntil}
              onChange={(e) => setClearPriorityUntil(e.target.checked)}
              disabled={isSubmitting}
              className="size-3.5 accent-primary"
            />
            Xóa thời hạn hiện tại (chuyển về vô thời hạn)
          </label>
        )}
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={reasonId} className="text-sm font-medium">
          Lý do thay đổi (tùy chọn)
        </Label>
        <textarea
          id={reasonId}
          rows={2}
          maxLength={MAX_REASON_LENGTH}
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          disabled={isSubmitting}
          placeholder="Nhập lý do ghi nhận vào nhật ký kiểm duyệt..."
          className="w-full rounded-lg border border-input bg-background px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        />
      </div>

      {hasExistingPriority && (
        <div className="rounded-lg border border-border/80 bg-muted/25 p-3">
          {!confirmingReset ? (
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="text-xs text-muted-foreground">
                Đặt lại toàn bộ cấu hình về mặc định (<code className="text-foreground">pinned=false</code>,{' '}
                <code className="text-foreground">priority=0</code>, <code className="text-foreground">until=null</code>).
              </div>
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={isSubmitting}
                onClick={() => setConfirmingReset(true)}
                className="cursor-pointer gap-1.5 text-xs"
              >
                <RotateCcw className="size-3.5" aria-hidden="true" />
                Reset Priority
              </Button>
            </div>
          ) : (
            <div className="space-y-2">
              <p className="text-xs font-medium text-foreground">
                Xác nhận đặt lại Pin và Priority của video #{video.id} về mặc định?
              </p>
              <div className="flex flex-wrap items-center gap-2">
                <Button
                  type="button"
                  variant="destructive"
                  size="sm"
                  disabled={isSubmitting}
                  onClick={handleResetConfirm}
                  className="cursor-pointer gap-1.5 text-xs"
                >
                  {isSubmitting && <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />}
                  Xác nhận Reset
                </Button>
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  disabled={isSubmitting}
                  onClick={() => setConfirmingReset(false)}
                  className="cursor-pointer text-xs"
                >
                  Hủy
                </Button>
              </div>
            </div>
          )}
        </div>
      )}

      <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border/70 pt-3">
        <Button
          type="button"
          variant="outline"
          onClick={onClose}
          disabled={isSubmitting}
          className="cursor-pointer"
        >
          Đóng
        </Button>
        <Button
          type="submit"
          disabled={isSubmitting || !hasChanges}
          className="cursor-pointer gap-1.5"
        >
          {isSubmitting ? (
            <Loader2 className="size-4 animate-spin" aria-hidden="true" />
          ) : (
            <Pin className="size-4" aria-hidden="true" />
          )}
          Lưu thay đổi
        </Button>
      </div>
    </form>
  )
}

export function AdminVideoPinPriorityDialog({
  video,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onSave,
  onReset,
}) {
  if (!video) return null

  return (
    <AdminUserModalFrame
      open={Boolean(video)}
      title={`Pin & Ưu tiên Video #${video.id}`}
      description="Áp dụng cho Public Video Feed. Không thay đổi thứ tự trên trang Video cá nhân."
      maxWidthClass="max-w-lg"
      onClose={isSubmitting ? undefined : onClose}
    >
      <PinPriorityFormContent
        key={video.id}
        video={video}
        isSubmitting={isSubmitting}
        errorMessage={errorMessage}
        onClose={onClose}
        onSave={onSave}
        onReset={onReset}
      />
    </AdminUserModalFrame>
  )
}
