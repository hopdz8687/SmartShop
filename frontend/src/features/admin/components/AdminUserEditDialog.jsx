import { useEffect, useId } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, Loader2 } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { UserRoleBadges } from '@/features/admin/components/AdminUserBadges'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'
import { adminUpdateUserSchema } from '@/features/admin/schemas/adminUserSchemas'

export function AdminUserEditDialog({
  open,
  user,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onSubmit,
}) {
  const fullNameId = useId()
  const emailId = useId()

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(adminUpdateUserSchema),
    defaultValues: {
      fullName: user?.fullName || '',
      email: user?.email || '',
    },
  })

  useEffect(() => {
    if (open && user) {
      reset({
        fullName: user.fullName || '',
        email: user.email || '',
      })
    }
  }, [open, user, reset])

  const handleFormSubmit = (values) => {
    if (!user || isSubmitting) return
    onSubmit?.({
      userId: user.id,
      payload: {
        fullName: values.fullName.trim(),
        email: values.email.trim(),
      },
    })
  }

  return (
    <AdminUserModalFrame
      open={open}
      title={user ? `Chỉnh sửa tài khoản #${user.id}` : 'Chỉnh sửa tài khoản'}
      description="Cập nhật họ tên và địa chỉ email. Vai trò tài khoản không thể thay đổi."
      isBusy={isSubmitting}
      onClose={onClose}
    >
      <form onSubmit={handleSubmit(handleFormSubmit)} className="mt-4 space-y-4" noValidate>
        <div className="space-y-1.5">
          <Label htmlFor={fullNameId}>Họ và tên</Label>
          <Input
            id={fullNameId}
            disabled={isSubmitting}
            placeholder="Nhập họ và tên"
            {...register('fullName')}
          />
          {errors.fullName && (
            <p className="text-xs text-destructive">{errors.fullName.message}</p>
          )}
        </div>

        <div className="space-y-1.5">
          <Label htmlFor={emailId}>Email</Label>
          <Input
            id={emailId}
            type="email"
            disabled={isSubmitting}
            placeholder="user@example.com"
            {...register('email')}
          />
          {errors.email && <p className="text-xs text-destructive">{errors.email.message}</p>}
        </div>

        <div className="rounded-xl border border-border/70 bg-muted/20 p-3">
          <p className="text-xs font-medium text-muted-foreground">
            Vai trò hiện tại (chỉ xem, không được phép chỉnh sửa)
          </p>
          <div className="mt-1.5">
            <UserRoleBadges roles={user?.roles} />
          </div>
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
          <Button type="submit" className="min-h-10 gap-1.5" disabled={isSubmitting}>
            {isSubmitting && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
            Lưu thay đổi
          </Button>
        </div>
      </form>
    </AdminUserModalFrame>
  )
}
