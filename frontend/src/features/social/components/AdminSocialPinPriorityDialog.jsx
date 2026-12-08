import { useId, useState } from 'react'
import { AlertCircle, AlertTriangle, Loader2, Pin, RotateCcw } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'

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
  post,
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

  const initialPinned = Boolean(post.pinned)
  const initialLevel = Number.isInteger(post.priorityLevel) ? post.priorityLevel : 0
  const initialUntilInput = toDatetimeLocalValue(post.priorityUntil)

  const [pinned, setPinned] = useState(initialPinned)
  const [priorityLevelInput, setPriorityLevelInput] = useState(String(initialLevel))
  const [priorityUntilInput, setPriorityUntilInput] = useState(initialUntilInput)
  const [clearPriorityUntil, setClearPriorityUntil] = useState(false)
  const [reason, setReason] = useState('')
  const [localError, setLocalError] = useState(null)
  const [confirmingReset, setConfirmingReset] = useState(false)

  const isHiddenPost = post.status === 'HIDDEN'
  const hasExistingPriority =
    initialPinned || initialLevel > 0 || Boolean(post.priorityUntil)

  const handleSubmit = (event) => {
    event.preventDefault()
    if (isSubmitting || isHiddenPost) return
    setLocalError(null)

    const trimmedLevel = priorityLevelInput.trim()
    if (!/^\d+$/.test(trimmedLevel)) {
      setLocalError('Mức độ ưu tiên phải là số nguyên từ 0 đến 1000.')
      return
    }
    const parsedLevel = Number(trimmedLevel)
    if (!Number.isSafeInteger(parsedLevel) || parsedLevel < 0 || parsedLevel > 1000) {
      setLocalError('Mức độ ưu tiên phải nằm trong khoảng từ 0 đến 1000.')
      return
    }

    if (reason.trim().length > MAX_REASON_LENGTH) {
      setLocalError(`Lý do không được vượt quá ${MAX_REASON_LENGTH.toLocaleString('vi-VN')} ký tự.`)
      return
    }

    let nextUntilBackend = null
    const untilInputChanged = priorityUntilInput !== initialUntilInput

    if (!clearPriorityUntil && priorityUntilInput) {
      nextUntilBackend = toBackendLocalDateTime(priorityUntilInput)
      if (!nextUntilBackend) {
        setLocalError('Định dạng thời hạn ưu tiên không hợp lệ.')
        return
      }
      if (untilInputChanged || !post.priorityUntil) {
        const nowHcm = getNowHoChiMinhLocalString()
        if (nextUntilBackend <= nowHcm) {
          setLocalError(
            'Thời hạn ưu tiên phải lớn hơn thời điểm hiện tại (giờ Việt Nam Asia/Ho_Chi_Minh).',
          )
          return
        }
      }
    }

    const noChanges =
      pinned === initialPinned &&
      parsedLevel === initialLevel &&
      !clearPriorityUntil &&
      !untilInputChanged

    if (noChanges) {
      setLocalError('Chưa có thay đổi nào so với cấu hình Pin/Priority hiện tại.')
      return
    }

    const payload = {
      postId: post.id,
      pinned,
      priorityLevel: parsedLevel,
      clearPriorityUntil,
      reason: reason.trim() || undefined,
    }

    if (!clearPriorityUntil && untilInputChanged && nextUntilBackend) {
      payload.priorityUntil = nextUntilBackend
    }

    onSave(payload)
  }

  const handleConfirmReset = () => {
    if (isSubmitting) return
    setLocalError(null)
    if (reason.trim().length > MAX_REASON_LENGTH) {
      setLocalError(`Lý do không được vượt quá ${MAX_REASON_LENGTH.toLocaleString('vi-VN')} ký tự.`)
      return
    }
    onReset({
      postId: post.id,
      reason: reason.trim() || undefined,
    })
  }

  const displayedError = localError || errorMessage

  return (
    <form onSubmit={handleSubmit} className="space-y-4 pt-3">
      {isHiddenPost && (
        <Alert className="border-amber-300 bg-amber-50 text-amber-950 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-100">
          <AlertTriangle className="size-4" aria-hidden="true" />
          <AlertDescription className="space-y-1 text-xs">
            <p>
              Bài viết đang ở trạng thái <strong>Đã ẩn (HIDDEN)</strong>. Hệ thống không cho phép
              bật ghim hoặc chỉnh mức ưu tiên khi bài viết đang bị ẩn.
            </p>
            <p>
              {hasExistingPriority
                ? 'Bạn chỉ có thể dùng nút Reset Priority bên dưới để xóa cấu hình ưu tiên cũ. Nếu muốn ghim hoặc nâng ưu tiên lại, vui lòng khôi phục bài viết trước bằng chức năng RESTORE hiện có (tại tab Báo cáo).'
                : 'Bài viết này hiện không có cấu hình Pin/Priority nào. Nếu muốn ghim hoặc nâng ưu tiên, vui lòng khôi phục bài viết trước bằng chức năng RESTORE hiện có (tại tab Báo cáo).'}
            </p>
          </AlertDescription>
        </Alert>
      )}

      <div className="flex items-center justify-between rounded-xl border border-border/70 bg-muted/20 p-3">
        <div>
          <Label htmlFor={pinnedId} className="text-sm font-medium text-foreground">
            Ghim bài viết
          </Label>
          <p className="text-xs text-muted-foreground">
            Bài viết được ghim sẽ đứng trước nhóm không ghim trên feed RANKED và LATEST.
          </p>
        </div>
        <input
          id={pinnedId}
          type="checkbox"
          checked={pinned}
          disabled={isSubmitting || isHiddenPost}
          onChange={(event) => setPinned(event.target.checked)}
          className="size-4 cursor-pointer accent-primary disabled:cursor-not-allowed disabled:opacity-50"
        />
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={levelId} className="text-xs font-medium text-muted-foreground">
          Mức độ ưu tiên (0 – 1000)
        </Label>
        <Input
          id={levelId}
          type="number"
          min={0}
          max={1000}
          step={1}
          disabled={isSubmitting || isHiddenPost}
          value={priorityLevelInput}
          onChange={(event) => setPriorityLevelInput(event.target.value)}
        />
        <p className="text-[11px] text-muted-foreground">
          Trong cùng nhóm ghim/không ghim, mức ưu tiên cao hơn sẽ hiển thị trước.
        </p>
      </div>

      <div className="space-y-2 rounded-xl border border-border/70 bg-muted/20 p-3">
        <div className="space-y-1.5">
          <Label htmlFor={untilId} className="text-xs font-medium text-muted-foreground">
            Thời hạn ưu tiên chung (giờ Việt Nam Asia/Ho_Chi_Minh)
          </Label>
          <Input
            id={untilId}
            type="datetime-local"
            disabled={isSubmitting || isHiddenPost || clearPriorityUntil}
            value={clearPriorityUntil ? '' : priorityUntilInput}
            onChange={(event) => setPriorityUntilInput(event.target.value)}
          />
          <p className="text-[11px] text-muted-foreground">
            Để trống (<code>null</code>) nghĩa là hiệu lực <strong>vô thời hạn</strong> cho đến khi
            Admin thay đổi hoặc đặt lại.
          </p>
        </div>

        {(post.priorityUntil || priorityUntilInput) && (
          <label
            htmlFor={clearUntilId}
            className="flex cursor-pointer items-center gap-2 pt-1 text-xs text-foreground"
          >
            <input
              id={clearUntilId}
              type="checkbox"
              checked={clearPriorityUntil}
              disabled={isSubmitting || isHiddenPost}
              onChange={(event) => setClearPriorityUntil(event.target.checked)}
              className="size-3.5 accent-primary disabled:cursor-not-allowed disabled:opacity-50"
            />
            <span>Xóa thời hạn hiện tại (chuyển về hiệu lực vô thời hạn)</span>
          </label>
        )}
      </div>

      {(!isHiddenPost || hasExistingPriority) && (
        <div className="space-y-1.5">
          <Label htmlFor={reasonId} className="text-xs font-medium text-muted-foreground">
            Lý do / Ghi chú kiểm duyệt (tùy chọn)
          </Label>
          <textarea
            id={reasonId}
            rows={3}
            maxLength={MAX_REASON_LENGTH}
            disabled={isSubmitting}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
            placeholder="Nhập lý do ghim, thay đổi ưu tiên hoặc đặt lại..."
            className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm shadow-xs focus-visible:ring-1 focus-visible:ring-ring focus-visible:outline-none"
          />
          <div className="text-right text-[11px] text-muted-foreground">
            {reason.length}/{MAX_REASON_LENGTH}
          </div>
        </div>
      )}

      {displayedError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="text-xs">{displayedError}</AlertDescription>
        </Alert>
      )}

      {confirmingReset && (
        <Alert className="border-amber-300 bg-amber-50 text-amber-950 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-100">
          <AlertTriangle className="size-4" aria-hidden="true" />
          <AlertDescription className="space-y-2 text-xs">
            <p>
              Xác nhận <strong>đặt lại mặc định</strong>: thao tác này sẽ bỏ ghim (
              <code>pinned = false</code>), đưa mức ưu tiên về <code>0</code> và xóa thời hạn (
              <code>priorityUntil = null</code>).
            </p>
            <div className="flex flex-wrap gap-2">
              <Button
                type="button"
                size="sm"
                variant="destructive"
                disabled={isSubmitting}
                onClick={handleConfirmReset}
                className="cursor-pointer"
              >
                {isSubmitting && <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />}
                Xác nhận đặt lại
              </Button>
              <Button
                type="button"
                size="sm"
                variant="outline"
                disabled={isSubmitting}
                onClick={() => setConfirmingReset(false)}
                className="cursor-pointer bg-card"
              >
                Hủy
              </Button>
            </div>
          </AlertDescription>
        </Alert>
      )}

      <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/60 pt-3">
        {hasExistingPriority ? (
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={isSubmitting || confirmingReset}
            onClick={() => setConfirmingReset(true)}
            className="cursor-pointer gap-1.5 text-amber-700 hover:text-amber-800 dark:text-amber-300"
          >
            <RotateCcw className="size-3.5" aria-hidden="true" />
            Reset Priority
          </Button>
        ) : (
          <span />
        )}

        <div className="flex items-center gap-2">
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={isSubmitting}
            onClick={onClose}
            className="cursor-pointer"
          >
            Đóng
          </Button>
          {!isHiddenPost && (
            <Button
              type="submit"
              size="sm"
              disabled={isSubmitting}
              className="cursor-pointer gap-1.5"
            >
              {isSubmitting ? (
                <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
              ) : (
                <Pin className="size-3.5" aria-hidden="true" />
              )}
              Lưu thay đổi
            </Button>
          )}
        </div>
      </div>
    </form>
  )
}

export function AdminSocialPinPriorityDialog({
  open,
  post,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onSave,
  onReset,
}) {
  const formKey = post
    ? `${post.id}-${post.pinned}-${post.priorityLevel ?? 0}-${post.priorityUntil ?? 'none'}`
    : 'empty'

  return (
    <AdminUserModalFrame
      open={open && Boolean(post)}
      title={post ? `Chỉnh Pin / Priority bài viết #${post.id}` : 'Chỉnh Pin / Priority'}
      description="Áp dụng cho bảng tin công khai RANKED và LATEST; không thay đổi thứ tự trên trang cá nhân."
      isBusy={isSubmitting}
      maxWidthClass="max-w-lg"
      onClose={onClose}
    >
      {post ? (
        <PinPriorityFormContent
          key={formKey}
          post={post}
          isSubmitting={isSubmitting}
          errorMessage={errorMessage}
          onClose={onClose}
          onSave={onSave}
          onReset={onReset}
        />
      ) : null}
    </AdminUserModalFrame>
  )
}
