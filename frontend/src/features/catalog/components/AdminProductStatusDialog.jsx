import { useId, useState } from 'react'
import { AlertCircle, Loader2 } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'
import { ADMIN_PRODUCT_STATUS_OPTIONS } from '@/features/catalog/utils/adminProductFormatters'

const MAX_REASON_LENGTH = 1000
const STATUS_CHOICES = ADMIN_PRODUCT_STATUS_OPTIONS.filter((opt) => opt.value !== '')

function StatusForm({ product, isSubmitting, errorMessage, onClose, onSave }) {
  const statusId = useId()
  const reasonId = useId()
  const [nextStatus, setNextStatus] = useState(product.status || 'ACTIVE')
  const [reason, setReason] = useState('')
  const [localError, setLocalError] = useState(null)

  const hasChanged = nextStatus !== product.status

  const handleSubmit = (event) => {
    event.preventDefault()
    if (isSubmitting || product.deletedAt) return
    setLocalError(null)
    if (!hasChanged) {
      setLocalError('Vui lòng chọn trạng thái khác với hiện tại.')
      return
    }
    if (reason.trim().length > MAX_REASON_LENGTH) {
      setLocalError('Lý do không được vượt quá 1.000 ký tự.')
      return
    }
    onSave?.({ status: nextStatus, reason: reason.trim() || undefined })
  }

  const displayError = localError || errorMessage

  return (
    <form onSubmit={handleSubmit} className="space-y-4">
      {displayError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="text-xs">{displayError}</AlertDescription>
        </Alert>
      )}

      <div className="space-y-1.5">
        <Label htmlFor={statusId} className="text-sm font-medium">
          Trạng thái mới
        </Label>
        <select
          id={statusId}
          value={nextStatus}
          onChange={(e) => setNextStatus(e.target.value)}
          disabled={isSubmitting}
          className="h-10 w-full rounded-lg border border-input bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        >
          {STATUS_CHOICES.map((opt) => (
            <option key={opt.value} value={opt.value}>
              {opt.label} ({opt.value})
            </option>
          ))}
        </select>
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={reasonId} className="text-sm font-medium">
          Lý do thay đổi (tùy chọn)
        </Label>
        <textarea
          id={reasonId}
          rows={3}
          maxLength={MAX_REASON_LENGTH}
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          disabled={isSubmitting}
          placeholder="Nhập ghi chú kiểm duyệt..."
          className="w-full rounded-lg border border-input bg-background px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
        />
      </div>

      <div className="flex items-center justify-end gap-2 border-t border-border/70 pt-3">
        <Button type="button" variant="outline" onClick={onClose} disabled={isSubmitting}>
          Hủy
        </Button>
        <Button type="submit" disabled={isSubmitting || !hasChanged} className="gap-1.5">
          {isSubmitting && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
          Cập nhật trạng thái
        </Button>
      </div>
    </form>
  )
}

export function AdminProductStatusDialog({
  product,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onSave,
}) {
  if (!product) return null

  return (
    <AdminUserModalFrame
      open={Boolean(product)}
      title={`Đổi trạng thái Sản phẩm #${product.id}`}
      description={product.name}
      maxWidthClass="max-w-md"
      onClose={isSubmitting ? undefined : onClose}
    >
      <StatusForm
        key={product.id}
        product={product}
        isSubmitting={isSubmitting}
        errorMessage={errorMessage}
        onClose={onClose}
        onSave={onSave}
      />
    </AdminUserModalFrame>
  )
}
