import { useId, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, Eye, EyeOff, KeyRound, Loader2 } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'
import { adminResetPasswordSchema } from '@/features/admin/schemas/adminUserSchemas'

function PasswordFormContent({
  user,
  isSubmitting,
  errorMessage,
  onClose,
  onSubmit,
}) {
  const newPasswordId = useId()
  const confirmPasswordId = useId()
  const [showNewPassword, setShowNewPassword] = useState(false)
  const [showConfirmPassword, setShowConfirmPassword] = useState(false)
  const [pendingValues, setPendingValues] = useState(null)

  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(adminResetPasswordSchema),
    defaultValues: {
      newPassword: '',
      confirmPassword: '',
    },
  })

  const handleStageOneSubmit = (values) => {
    setPendingValues(values)
  }

  const handleConfirmReset = () => {
    if (!user || !pendingValues || isSubmitting) return
    onSubmit?.({
      userId: user.id,
      payload: {
        newPassword: pendingValues.newPassword,
        confirmPassword: pendingValues.confirmPassword,
      },
    })
  }

  if (pendingValues) {
    return (
      <div className="mt-4 space-y-4">
        <Alert className="border-warning/40 bg-warning/10">
          <KeyRound className="size-4 text-warning" aria-hidden="true" />
          <AlertDescription className="text-xs text-foreground">
            Xác nhận đặt lại mật khẩu mới cho tài khoản{' '}
            <span className="font-semibold">{user?.email}</span>? Tất cả phiên đăng nhập hiện
            tại của tài khoản này sẽ bị vô hiệu hóa ngay lập tức.
          </AlertDescription>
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
            onClick={() => setPendingValues(null)}
          >
            Quay lại
          </Button>
          <Button
            type="button"
            className="min-h-10 gap-1.5"
            disabled={isSubmitting}
            onClick={handleConfirmReset}
          >
            {isSubmitting && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
            Xác nhận đặt mật khẩu
          </Button>
        </div>
      </div>
    )
  }

  return (
    <form onSubmit={handleSubmit(handleStageOneSubmit)} className="mt-4 space-y-4" noValidate>
      <div className="space-y-1.5">
        <Label htmlFor={newPasswordId}>Mật khẩu mới</Label>
        <div className="relative">
          <Input
            id={newPasswordId}
            type={showNewPassword ? 'text' : 'password'}
            autoComplete="new-password"
            disabled={isSubmitting}
            placeholder="Nhập mật khẩu mới (8–72 ký tự)"
            className="pr-10"
            {...register('newPassword')}
          />
          <button
            type="button"
            aria-label={showNewPassword ? 'Ẩn mật khẩu mới' : 'Hiện mật khẩu mới'}
            className="absolute inset-y-0 right-0 flex items-center px-3 text-muted-foreground hover:text-foreground"
            onClick={() => setShowNewPassword((prev) => !prev)}
          >
            {showNewPassword ? (
              <EyeOff className="size-4" aria-hidden="true" />
            ) : (
              <Eye className="size-4" aria-hidden="true" />
            )}
          </button>
        </div>
        {errors.newPassword && (
          <p className="text-xs text-destructive">{errors.newPassword.message}</p>
        )}
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={confirmPasswordId}>Xác nhận mật khẩu mới</Label>
        <div className="relative">
          <Input
            id={confirmPasswordId}
            type={showConfirmPassword ? 'text' : 'password'}
            autoComplete="new-password"
            disabled={isSubmitting}
            placeholder="Nhập lại mật khẩu mới"
            className="pr-10"
            {...register('confirmPassword')}
          />
          <button
            type="button"
            aria-label={showConfirmPassword ? 'Ẩn xác nhận mật khẩu' : 'Hiện xác nhận mật khẩu'}
            className="absolute inset-y-0 right-0 flex items-center px-3 text-muted-foreground hover:text-foreground"
            onClick={() => setShowConfirmPassword((prev) => !prev)}
          >
            {showConfirmPassword ? (
              <EyeOff className="size-4" aria-hidden="true" />
            ) : (
              <Eye className="size-4" aria-hidden="true" />
            )}
          </button>
        </div>
        {errors.confirmPassword && (
          <p className="text-xs text-destructive">{errors.confirmPassword.message}</p>
        )}
      </div>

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
        <Button type="submit" className="min-h-10" disabled={isSubmitting}>
          Tiếp tục
        </Button>
      </div>
    </form>
  )
}

export function AdminUserPasswordDialog({
  open,
  user,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onSubmit,
}) {
  return (
    <AdminUserModalFrame
      open={open}
      title={user ? `Đặt lại mật khẩu #${user.id}` : 'Đặt lại mật khẩu'}
      description={
        user
          ? `Tạo mật khẩu mới cho ${user.fullName} (${user.email}).`
          : 'Tạo mật khẩu mới cho tài khoản.'
      }
      isBusy={isSubmitting}
      onClose={onClose}
    >
      {open && (
        <PasswordFormContent
          key={user?.id || 'pwd-form'}
          user={user}
          isSubmitting={isSubmitting}
          errorMessage={errorMessage}
          onClose={onClose}
          onSubmit={onSubmit}
        />
      )}
    </AdminUserModalFrame>
  )
}
