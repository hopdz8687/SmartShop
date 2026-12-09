import { useId, useState } from 'react'
import { AlertCircle, AlertTriangle, Loader2, Trash2 } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'

const MAX_REASON_LENGTH = 1000

function DeleteFormContent({
  target,
  isSubmitting,
  errorMessage,
  onClose,
  onConfirm,
}) {
  const reasonId = useId()
  const [reason, setReason] = useState('')
  const [localError, setLocalError] = useState(null)

  const isComment = target.mode === 'comment'
  const hasReplies =
    isComment &&
    ((target.comment?.replyCount ?? 0) > 0 ||
      (Array.isArray(target.comment?.replies) && target.comment.replies.length > 0))

  const handleSubmit = (event) => {
    event.preventDefault()
    if (isSubmitting) return
    setLocalError(null)
    if (reason.trim().length > MAX_REASON_LENGTH) {
      setLocalError('Lý do xóa không được vượt quá 1.000 ký tự.')
      return
    }
    onConfirm?.(reason.trim() || undefined)
  }

  const displayError = localError || errorMessage

  return (
    <form onSubmit={handleSubmit} className="space-y-4">
      <Alert variant="destructive">
        <AlertTriangle className="size-4" aria-hidden="true" />
        <AlertDescription className="space-y-1.5 text-xs leading-relaxed">
          {isComment ? (
            <>
              <p className="font-semibold">
                Thao tác này sẽ xóa vĩnh viễn (Hard Delete) bình luận #{target.comment?.id} khỏi hệ thống.
              </p>
              {hasReplies && (
                <p>
                  Đây là bình luận gốc có phản hồi: toàn bộ bình luận con (replies) và lượt thích thuộc nhánh này cũng sẽ bị xóa theo.
                </p>
              )}
              <p>
                Media đính kèm (nếu có) sẽ được tách liên kết và chuyển vào cơ chế Media Cleanup ở Backend; Frontend không xóa trực tiếp file trên R2.
              </p>
            </>
          ) : (
            <>
              <p className="font-semibold">
                Thao tác này là Hard Delete: Video #{target.video?.id} sẽ bị xóa vĩnh viễn khỏi hệ thống và không thể khôi phục.
              </p>
              <p>
                Toàn bộ lượt thích, bình luận và phản hồi liên quan sẽ bị xóa cùng giao dịch; nhật ký kiểm duyệt vẫn được giữ lại để truy vết.
              </p>
              <p>
                Tệp media sẽ được xử lý qua cơ chế Media Cleanup / Delete Outbox ở Backend (chỉ xóa vật lý trên R2 sau khi Safety Gate xác nhận đủ điều kiện).
              </p>
            </>
          )}
        </AlertDescription>
      </Alert>

      {displayError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="text-xs">{displayError}</AlertDescription>
        </Alert>
      )}

      <div className="space-y-1.5">
        <Label htmlFor={reasonId} className="text-sm font-medium">
          Lý do xóa (tùy chọn)
        </Label>
        <textarea
          id={reasonId}
          rows={3}
          maxLength={MAX_REASON_LENGTH}
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          disabled={isSubmitting}
          placeholder="Nhập lý do vi phạm hoặc ghi chú kiểm duyệt..."
          className="w-full rounded-lg border border-input bg-background px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        />
      </div>

      <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border/70 pt-3">
        <Button
          type="button"
          variant="outline"
          onClick={onClose}
          disabled={isSubmitting}
          className="cursor-pointer"
        >
          Hủy
        </Button>
        <Button
          type="submit"
          variant="destructive"
          disabled={isSubmitting}
          className="cursor-pointer gap-1.5"
        >
          {isSubmitting ? (
            <Loader2 className="size-4 animate-spin" aria-hidden="true" />
          ) : (
            <Trash2 className="size-4" aria-hidden="true" />
          )}
          {isComment ? 'Xóa bình luận' : 'Xác nhận xóa Video'}
        </Button>
      </div>
    </form>
  )
}

export function AdminVideoDeleteDialog({
  target,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  if (!target) return null
  const isComment = target.mode === 'comment'

  return (
    <AdminUserModalFrame
      open={Boolean(target)}
      title={
        isComment
          ? `Xóa bình luận #${target.comment?.id}`
          : `Xóa Video #${target.video?.id}`
      }
      description={
        isComment
          ? `Thuộc Video #${target.videoId}`
          : target.video?.captionPreview || 'Xác nhận xóa vĩnh viễn video'
      }
      maxWidthClass="max-w-lg"
      onClose={isSubmitting ? undefined : onClose}
    >
      <DeleteFormContent
        key={isComment ? `comment-${target.comment?.id}` : `video-${target.video?.id}`}
        target={target}
        isSubmitting={isSubmitting}
        errorMessage={errorMessage}
        onClose={onClose}
        onConfirm={onConfirm}
      />
    </AdminUserModalFrame>
  )
}
