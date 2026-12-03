import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, CheckCircle2, KeyRound, Loader2, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { Label } from '@/components/ui/label'
import { authApi } from '@/features/auth/api/authApi'
import { PasswordInput } from '@/features/auth/components/PasswordInput'
import { changePasswordSchema } from '@/features/auth/schemas/authSchemas'

const CHANGE_PASSWORD_ERROR_MESSAGES = {
  INVALID_CURRENT_PASSWORD: 'Mật khẩu hiện tại không chính xác.',
  PASSWORD_CONFIRMATION_MISMATCH: 'Mật khẩu xác nhận không khớp với mật khẩu mới.',
  PASSWORD_UNCHANGED: 'Mật khẩu mới phải khác mật khẩu hiện tại.',
  ACCOUNT_NOT_ACTIVE: 'Tài khoản hiện không ở trạng thái hoạt động.',
  UNAUTHORIZED: 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
}

export function ChangePasswordForm() {
  const [submitting, setSubmitting] = useState(false)
  const [serverError, setServerError] = useState(null)
  const [successMessage, setSuccessMessage] = useState(null)

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: {
      currentPassword: '',
      newPassword: '',
      confirmPassword: '',
    },
  })

  const isBusy = isSubmitting || submitting

  const onSubmit = async (values) => {
    if (submitting) return
    setSubmitting(true)
    setServerError(null)
    setSuccessMessage(null)

    try {
      await authApi.changePassword({
        currentPassword: values.currentPassword,
        newPassword: values.newPassword,
        confirmPassword: values.confirmPassword,
      })
      reset({
        currentPassword: '',
        newPassword: '',
        confirmPassword: '',
      })
      setSuccessMessage('Đổi mật khẩu thành công. Phiên đăng nhập hiện tại vẫn được giữ nguyên.')
    } catch (err) {
      const code = err?.errorCode
      const mappedMessage = CHANGE_PASSWORD_ERROR_MESSAGES[code] || err?.message

      if (code === 'INVALID_CURRENT_PASSWORD') {
        setError('currentPassword', { type: 'server', message: mappedMessage })
      } else if (code === 'PASSWORD_CONFIRMATION_MISMATCH') {
        setError('confirmPassword', { type: 'server', message: mappedMessage })
      } else if (code === 'PASSWORD_UNCHANGED') {
        setError('newPassword', { type: 'server', message: mappedMessage })
      }

      if (err?.fieldErrors) {
        for (const [field, msg] of Object.entries(err.fieldErrors)) {
          if (
            field === 'currentPassword' ||
            field === 'newPassword' ||
            field === 'confirmPassword'
          ) {
            setError(field, { type: 'server', message: msg })
          }
        }
      }

      setServerError(mappedMessage || 'Không thể đổi mật khẩu. Vui lòng thử lại.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-5">
        <div className="flex items-center gap-3">
          <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
            <KeyRound className="size-5" aria-hidden="true" />
          </span>
          <div>
            <CardTitle className="text-xl">Đổi mật khẩu</CardTitle>
            <CardDescription className="mt-0.5">
              Để bảo mật tài khoản, vui lòng không chia sẻ mật khẩu cho người khác
            </CardDescription>
          </div>
        </div>
      </CardHeader>

      <CardContent className="pt-6">
        <form onSubmit={handleSubmit(onSubmit)} className="max-w-lg space-y-5">
          {successMessage && (
            <Alert className="border-emerald-500/40 bg-emerald-500/10 text-emerald-700 dark:text-emerald-400">
              <CheckCircle2 className="size-4" aria-hidden="true" />
              <AlertDescription className="flex items-center justify-between gap-2">
                <span>{successMessage}</span>
                <button
                  type="button"
                  aria-label="Đóng thông báo"
                  onClick={() => setSuccessMessage(null)}
                  className="cursor-pointer rounded p-1 hover:bg-emerald-500/15"
                >
                  <X className="size-3.5" aria-hidden="true" />
                </button>
              </AlertDescription>
            </Alert>
          )}

          {serverError && (
            <Alert variant="destructive">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription>{serverError}</AlertDescription>
            </Alert>
          )}

          <div className="space-y-1.5">
            <Label htmlFor="change-current-password">Mật khẩu hiện tại</Label>
            <PasswordInput
              id="change-current-password"
              autoComplete="current-password"
              disabled={isBusy}
              placeholder="Nhập mật khẩu hiện tại"
              aria-invalid={Boolean(errors.currentPassword)}
              {...register('currentPassword')}
            />
            {errors.currentPassword && (
              <p role="alert" className="text-xs text-destructive">
                {errors.currentPassword.message}
              </p>
            )}
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="change-new-password">Mật khẩu mới</Label>
            <PasswordInput
              id="change-new-password"
              autoComplete="new-password"
              disabled={isBusy}
              placeholder="Từ 8 đến 72 ký tự"
              aria-invalid={Boolean(errors.newPassword)}
              {...register('newPassword')}
            />
            {errors.newPassword ? (
              <p role="alert" className="text-xs text-destructive">
                {errors.newPassword.message}
              </p>
            ) : (
              <p className="text-xs text-muted-foreground">
                Mật khẩu mới có độ dài từ 8 đến 72 ký tự và phải khác mật khẩu hiện tại.
              </p>
            )}
          </div>

          <div className="space-y-1.5">
            <Label htmlFor="change-confirm-password">Xác nhận mật khẩu mới</Label>
            <PasswordInput
              id="change-confirm-password"
              autoComplete="new-password"
              disabled={isBusy}
              placeholder="Nhập lại mật khẩu mới"
              aria-invalid={Boolean(errors.confirmPassword)}
              {...register('confirmPassword')}
            />
            {errors.confirmPassword && (
              <p role="alert" className="text-xs text-destructive">
                {errors.confirmPassword.message}
              </p>
            )}
          </div>

          <div className="border-t border-border/60 pt-4">
            <Button
              type="submit"
              disabled={isBusy}
              className="min-w-[160px] cursor-pointer"
            >
              {isBusy && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
              Đổi mật khẩu
            </Button>
          </div>
        </form>
      </CardContent>
    </Card>
  )
}
