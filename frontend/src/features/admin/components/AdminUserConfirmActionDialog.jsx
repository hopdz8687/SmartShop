import { AlertCircle, AlertTriangle, Loader2, Lock, Trash2, Unlock } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'

const ACTION_CONFIG = {
  lock: {
    title: 'Khóa tài khoản',
    buttonLabel: 'Xác nhận khóa',
    buttonVariant: 'destructive',
    Icon: Lock,
    warningText:
      'Tài khoản sẽ chuyển sang trạng thái Đã khóa, mất quyền đăng nhập ngay lập tức và mọi JWT hiện tại sẽ bị vô hiệu hóa. Nếu là Seller, Shop và sản phẩm sẽ tạm ẩn khỏi hiển thị công khai.',
  },
  unlock: {
    title: 'Mở khóa tài khoản',
    buttonLabel: 'Xác nhận mở khóa',
    buttonVariant: 'default',
    Icon: Unlock,
    warningText:
      'Tài khoản sẽ được khôi phục về trạng thái Hoạt động. Người dùng cần đăng nhập lại để nhận phiên mới.',
  },
  delete: {
    title: 'Xóa tài khoản (xóa mềm)',
    buttonLabel: 'Xác nhận xóa tài khoản',
    buttonVariant: 'destructive',
    Icon: Trash2,
    warningText:
      'Cảnh báo: Thao tác này sẽ xóa mềm tài khoản, ẩn danh địa chỉ email và vô hiệu hóa toàn bộ phiên đăng nhập. Dữ liệu lịch sử đơn hàng, đánh giá và tin nhắn vẫn được giữ nguyên.',
  },
}

export function AdminUserConfirmActionDialog({
  open,
  actionType = 'lock',
  user,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  const config = ACTION_CONFIG[actionType] || ACTION_CONFIG.lock
  const ActionIcon = config.Icon

  return (
    <AdminUserModalFrame
      open={open}
      title={user ? `${config.title} #${user.id}` : config.title}
      description={user ? `${user.fullName} (${user.email})` : undefined}
      isBusy={isSubmitting}
      onClose={onClose}
    >
      <div className="mt-4 space-y-4">
        <Alert variant={actionType === 'unlock' ? 'default' : 'destructive'}>
          <AlertTriangle className="size-4" aria-hidden="true" />
          <AlertDescription className="text-xs">{config.warningText}</AlertDescription>
        </Alert>

        {errorMessage && (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertDescription className="text-xs">{errorMessage}</AlertDescription>
          </Alert>
        )}

        <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border/60 pt-3.5">
          <Button
            type="button"
            variant="outline"
            className="min-h-10"
            disabled={isSubmitting}
            onClick={onClose}
          >
            Hủy
          </Button>
          <Button
            type="button"
            variant={config.buttonVariant}
            className="min-h-10 gap-1.5"
            disabled={isSubmitting || !user}
            onClick={() => user && onConfirm?.(user.id)}
          >
            {isSubmitting ? (
              <Loader2 className="size-4 animate-spin" aria-hidden="true" />
            ) : (
              <ActionIcon className="size-4" aria-hidden="true" />
            )}
            {config.buttonLabel}
          </Button>
        </div>
      </div>
    </AdminUserModalFrame>
  )
}
