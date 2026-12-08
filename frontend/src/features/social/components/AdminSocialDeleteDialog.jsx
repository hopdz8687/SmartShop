import { useId, useState } from 'react'
import { AlertCircle, AlertTriangle, Loader2, Trash2 } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'

const MAX_REASON_LENGTH = 1000

function DeleteDialogContent({
  targetType,
  target,
  isSubmitting,
  errorMessage,
  onClose,
  onConfirm,
}) {
  const reasonId = useId()
  const [reason, setReason] = useState('')
  const [localError, setLocalError] = useState(null)

  const isPost = targetType === 'POST'
  const previewText = isPost ? target.contentPreview ?? target.content : target.content

  const handleSubmit = (event) => {
    event.preventDefault()
    if (isSubmitting) return
    setLocalError(null)
    if (reason.trim().length > MAX_REASON_LENGTH) {
      setLocalError(`Lý do không được vượt quá ${MAX_REASON_LENGTH.toLocaleString('vi-VN')} ký tự.`)
      return
    }
    onConfirm({
      targetId: target.id,
      postId: isPost ? target.id : target.postId,
      reason: reason.trim() || undefined,
    })
  }

  const displayedError = localError || errorMessage

  return (
    <form onSubmit={handleSubmit} className="space-y-4 pt-3">
      <Alert variant="destructive" className="border-destructive/40 bg-destructive/5">
        <AlertTriangle className="size-4" aria-hidden="true" />
        <AlertDescription className="space-y-1.5 text-xs leading-relaxed">
          {isPost ? (
            <>
              <p>
                Thao tác này sẽ chuyển <strong>Bài viết #{target.id}</strong> sang trạng thái{' '}
                <strong>DELETED</strong> (xóa mềm) và gỡ trạng thái ghim/ưu tiên nếu có.
              </p>
              <p>
                Media đính kèm sẽ được tách liên kết và xử lý qua{' '}
                <strong>Media Cleanup / Delete Outbox</strong> ở backend (giao diện không xóa trực
                tiếp file trên R2). Báo cáo và nhật ký kiểm duyệt vẫn được giữ lại.
              </p>
            </>
          ) : (
            <>
              <p>
                Thao tác này sẽ xóa <strong>Bình luận #{target.id}</strong> (trạng thái{' '}
                <strong>DELETED</strong>) và{' '}
                <strong>toàn bộ bình luận phản hồi (replies) chưa bị xóa</strong> thuộc nhánh con của
                nó.
              </p>
              <p>
                Media đính kèm trong bình luận và các replies bị xóa sẽ được xử lý qua cơ chế
                cleanup backend; <code>commentCount</code> của bài viết được backend tự động cập
                nhật.
              </p>
            </>
          )}
        </AlertDescription>
      </Alert>

      <div className="space-y-1 rounded-xl border border-border/70 bg-muted/20 p-3 text-xs">
        <div className="text-muted-foreground">
          Tác giả:{' '}
          <strong className="text-foreground">
            {target.author?.fullName || `Người dùng #${target.author?.id ?? '?'}`}
          </strong>
        </div>
        <p className="line-clamp-3 text-foreground whitespace-pre-wrap break-words">
          {previewText ? previewText : '(Nội dung chỉ có media)'}
        </p>
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={reasonId} className="text-xs font-medium text-muted-foreground">
          Lý do xóa (tùy chọn, tối đa 1.000 ký tự)
        </Label>
        <textarea
          id={reasonId}
          rows={3}
          maxLength={MAX_REASON_LENGTH}
          disabled={isSubmitting}
          value={reason}
          onChange={(event) => setReason(event.target.value)}
          placeholder="Nhập lý do xóa nội dung vi phạm..."
          className="w-full rounded-md border border-input bg-background px-3 py-2 text-sm shadow-xs focus-visible:ring-1 focus-visible:ring-ring focus-visible:outline-none"
        />
        <div className="text-right text-[11px] text-muted-foreground">
          {reason.length}/{MAX_REASON_LENGTH}
        </div>
      </div>

      {displayedError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="text-xs">{displayedError}</AlertDescription>
        </Alert>
      )}

      <div className="flex items-center justify-end gap-2 border-t border-border/60 pt-3">
        <Button
          type="button"
          variant="outline"
          size="sm"
          disabled={isSubmitting}
          onClick={onClose}
          className="cursor-pointer"
        >
          Hủy
        </Button>
        <Button
          type="submit"
          variant="destructive"
          size="sm"
          disabled={isSubmitting}
          className="cursor-pointer gap-1.5"
        >
          {isSubmitting ? (
            <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
          ) : (
            <Trash2 className="size-3.5" aria-hidden="true" />
          )}
          {isPost ? 'Xác nhận xóa bài viết' : 'Xác nhận xóa bình luận'}
        </Button>
      </div>
    </form>
  )
}

export function AdminSocialDeleteDialog({
  open,
  targetType = 'POST',
  target = null,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  const isPost = targetType === 'POST'
  const title = target
    ? isPost
      ? `Xóa bài viết #${target.id}`
      : `Xóa bình luận #${target.id}`
    : 'Xác nhận xóa nội dung'

  return (
    <AdminUserModalFrame
      open={open && Boolean(target)}
      title={title}
      description="Hành động quản trị này sẽ được ghi vào nhật ký kiểm duyệt."
      isBusy={isSubmitting}
      maxWidthClass="max-w-md"
      onClose={onClose}
    >
      {target ? (
        <DeleteDialogContent
          key={`${targetType}-${target.id}`}
          targetType={targetType}
          target={target}
          isSubmitting={isSubmitting}
          errorMessage={errorMessage}
          onClose={onClose}
          onConfirm={onConfirm}
        />
      ) : null}
    </AdminUserModalFrame>
  )
}
