import { useId, useState } from 'react'
import { AlertCircle, AlertTriangle, Loader2, Trash2 } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'

const MAX_REASON_LENGTH = 1000

function DeleteForm({ product, isSubmitting, errorMessage, onClose, onConfirm }) {
  const reasonId = useId()
  const [reason, setReason] = useState('')
  const [localError, setLocalError] = useState(null)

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
          <p className="font-semibold">
            Xác nhận xóa mềm sản phẩm #{product.id} ({product.name})?
          </p>
          <p>
            Sản phẩm sẽ chuyển sang <strong>INACTIVE</strong>, gán <code>deletedAt</code> và <strong>không hỗ trợ khôi phục</strong>. Cấu hình Pin / Priority cũng sẽ được đặt lại.
          </p>
          <p>
            Các biến thể (<code>ProductVariant</code>), ảnh legacy (<code>product_images</code>) và lịch sử đơn hàng được giữ nguyên an toàn.
          </p>
          <p>
            Liên kết <code>MediaLink</code> của sản phẩm sẽ được tách và đưa vào hàng đợi <strong>Media Cleanup / Delete Outbox</strong> ở Backend (không xóa vật lý R2 trực tiếp từ Frontend).
          </p>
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
          Lý do xóa mềm (tùy chọn)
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

      <div className="flex items-center justify-end gap-2 border-t border-border/70 pt-3">
        <Button type="button" variant="outline" onClick={onClose} disabled={isSubmitting}>
          Hủy
        </Button>
        <Button type="submit" variant="destructive" disabled={isSubmitting} className="gap-1.5">
          {isSubmitting ? (
            <Loader2 className="size-4 animate-spin" aria-hidden="true" />
          ) : (
            <Trash2 className="size-4" aria-hidden="true" />
          )}
          Xác nhận xóa mềm
        </Button>
      </div>
    </form>
  )
}

export function AdminProductDeleteDialog({
  product,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  if (!product) return null

  return (
    <AdminUserModalFrame
      open={Boolean(product)}
      title={`Xóa mềm Sản phẩm #${product.id}`}
      description={product.name}
      maxWidthClass="max-w-lg"
      onClose={isSubmitting ? undefined : onClose}
    >
      <DeleteForm
        key={product.id}
        product={product}
        isSubmitting={isSubmitting}
        errorMessage={errorMessage}
        onClose={onClose}
        onConfirm={onConfirm}
      />
    </AdminUserModalFrame>
  )
}
