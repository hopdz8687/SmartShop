import { useEffect, useId, useMemo, useRef, useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { AnimatePresence, motion, useReducedMotion } from 'framer-motion'
import { AlertCircle, Loader2, Mail, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { authApi } from '@/features/auth/api/authApi'
import { PasswordInput } from '@/features/auth/components/PasswordInput'
import { createChangeEmailSchema } from '@/features/auth/schemas/authSchemas'

function mapEmailChangeError(error) {
  switch (error?.errorCode) {
    case 'LOCAL_PASSWORD_REQUIRED':
      return 'Tài khoản chưa thiết lập mật khẩu cục bộ nên không thể thay đổi email qua bước xác thực này.'
    case 'INVALID_CURRENT_PASSWORD':
      return 'Mật khẩu hiện tại không chính xác.'
    case 'EMAIL_UNCHANGED':
      return 'Email mới phải khác email hiện tại.'
    case 'EMAIL_ALREADY_EXISTS':
      return 'Địa chỉ email này đã được tài khoản khác sử dụng.'
    case 'EMAIL_CHANGE_COOLDOWN':
      return error?.message || 'Vui lòng chờ ít giây trước khi gửi lại yêu cầu đổi email.'
    case 'EMAIL_CHANGE_RATE_LIMIT':
      return 'Bạn đã đạt giới hạn tối đa 5 lần yêu cầu đổi email trong 1 giờ. Vui lòng thử lại sau.'
    case 'EMAIL_CHANGE_UNAVAILABLE':
      return 'Dịch vụ gửi email hiện tạm thời không khả dụng. Vui lòng thử lại sau.'
    default:
      return error?.message || 'Không thể gửi yêu cầu thay đổi email. Vui lòng thử lại.'
  }
}

function ChangeEmailFormContent({
  currentEmail,
  initialNewEmail,
  onClose,
  onSuccess,
}) {
  const newEmailId = useId()
  const passwordId = useId()
  const [serverError, setServerError] = useState('')

  const schema = useMemo(() => createChangeEmailSchema(currentEmail), [currentEmail])

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(schema),
    defaultValues: {
      newEmail: initialNewEmail || '',
      currentPassword: '',
    },
  })

  const requestMutation = useMutation({
    mutationFn: authApi.requestEmailChange,
    onSuccess: (response) => {
      setServerError('')
      onSuccess?.(response?.data)
    },
    onError: (error) => {
      if (error?.errorCode === 'INVALID_CURRENT_PASSWORD') {
        setError('currentPassword', {
          type: 'server',
          message: 'Mật khẩu hiện tại không chính xác.',
        })
      } else if (
        error?.errorCode === 'EMAIL_UNCHANGED' ||
        error?.errorCode === 'EMAIL_ALREADY_EXISTS'
      ) {
        setError('newEmail', {
          type: 'server',
          message: mapEmailChangeError(error),
        })
      } else if (error?.fieldErrors) {
        for (const [field, msg] of Object.entries(error.fieldErrors)) {
          if (field === 'newEmail' || field === 'currentPassword') {
            setError(field, { type: 'server', message: msg })
          }
        }
      }
      setServerError(mapEmailChangeError(error))
    },
  })

  const onSubmit = (values) => {
    if (requestMutation.isPending) return
    setServerError('')
    requestMutation.mutate({
      newEmail: values.newEmail.trim(),
      currentPassword: values.currentPassword,
    })
  }

  return (
    <form onSubmit={handleSubmit(onSubmit)} className="mt-4 space-y-4" noValidate>
      <div className="rounded-lg border border-border/70 bg-muted/40 px-3.5 py-2.5 text-xs text-muted-foreground">
        Email hiện tại:{' '}
        <span className="font-semibold text-foreground">{currentEmail}</span>
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={newEmailId}>Email mới</Label>
        <div className="relative">
          <Mail
            className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            id={newEmailId}
            type="email"
            autoComplete="email"
            placeholder="email-moi@example.com"
            disabled={requestMutation.isPending}
            aria-invalid={Boolean(errors.newEmail)}
            className="pl-9"
            {...register('newEmail')}
          />
        </div>
        {errors.newEmail && (
          <p role="alert" className="text-xs text-destructive">
            {errors.newEmail.message}
          </p>
        )}
      </div>

      <div className="space-y-1.5">
        <Label htmlFor={passwordId}>Mật khẩu hiện tại</Label>
        <PasswordInput
          id={passwordId}
          autoComplete="current-password"
          placeholder="Nhập mật khẩu hiện tại để xác thực"
          disabled={requestMutation.isPending}
          aria-invalid={Boolean(errors.currentPassword)}
          {...register('currentPassword')}
        />
        {errors.currentPassword && (
          <p role="alert" className="text-xs text-destructive">
            {errors.currentPassword.message}
          </p>
        )}
      </div>

      {serverError && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="text-xs">{serverError}</AlertDescription>
        </Alert>
      )}

      <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border/60 pt-3.5">
        <Button
          type="button"
          variant="outline"
          disabled={requestMutation.isPending}
          onClick={onClose}
        >
          Hủy
        </Button>
        <Button type="submit" disabled={requestMutation.isPending} className="gap-1.5">
          {requestMutation.isPending && (
            <Loader2 className="size-4 animate-spin" aria-hidden="true" />
          )}
          Gửi liên kết xác nhận
        </Button>
      </div>
    </form>
  )
}

export function ChangeEmailDialog({
  open,
  currentEmail = '',
  initialNewEmail = '',
  onClose,
  onSuccess,
}) {
  const titleId = useId()
  const descId = useId()
  const shouldReduceMotion = useReducedMotion()
  const closeRef = useRef(onClose)
  const previousFocusRef = useRef(null)

  useEffect(() => {
    closeRef.current = onClose
  }, [onClose])

  useEffect(() => {
    if (!open) return undefined
    previousFocusRef.current = document.activeElement
    const onKeyDown = (event) => {
      if (event.key === 'Escape') {
        closeRef.current?.()
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => {
      window.removeEventListener('keydown', onKeyDown)
      if (previousFocusRef.current instanceof HTMLElement) {
        previousFocusRef.current.focus()
      }
    }
  }, [open])

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4 backdrop-blur-[2px]"
          initial={shouldReduceMotion ? false : { opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={shouldReduceMotion ? undefined : { opacity: 0 }}
          onClick={() => onClose?.()}
        >
          <motion.div
            role="dialog"
            aria-modal="true"
            aria-labelledby={titleId}
            aria-describedby={descId}
            className="w-full max-w-md rounded-2xl border border-border bg-card p-5 shadow-xl sm:p-6"
            initial={shouldReduceMotion ? false : { opacity: 0, scale: 0.97, y: 8 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={shouldReduceMotion ? undefined : { opacity: 0, scale: 0.97, y: 8 }}
            transition={{ duration: 0.16 }}
            onClick={(event) => event.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-3 border-b border-border/60 pb-3.5">
              <div>
                <h2 id={titleId} className="text-lg font-semibold text-foreground">
                  Thay đổi địa chỉ email
                </h2>
                <p id={descId} className="mt-1 text-xs text-muted-foreground">
                  Email hiện tại vẫn được giữ nguyên cho đến khi bạn xác nhận liên kết gửi
                  tới email mới.
                </p>
              </div>
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                aria-label="Đóng hộp thoại"
                onClick={onClose}
              >
                <X className="size-4" aria-hidden="true" />
              </Button>
            </div>

            <ChangeEmailFormContent
              key={`${currentEmail}-${initialNewEmail}`}
              currentEmail={currentEmail}
              initialNewEmail={initialNewEmail}
              onClose={onClose}
              onSuccess={onSuccess}
            />
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}
