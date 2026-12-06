import { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { AlertCircle, ArrowRight, CheckCircle2, Loader2 } from 'lucide-react'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { authApi } from '@/features/auth/api/authApi'
import { PasswordInput } from '@/features/auth/components/PasswordInput'
import { resetPasswordSchema } from '@/features/auth/schemas/authSchemas'

function getResetPasswordErrorMessage(error) {
  if (error?.errorCode === 'INVALID_OR_EXPIRED_RESET_TOKEN') {
    return 'Liên kết đặt lại mật khẩu không hợp lệ, đã hết hạn hoặc đã được sử dụng.'
  }
  if (error?.errorCode === 'PASSWORD_CONFIRMATION_MISMATCH') {
    return 'Mật khẩu xác nhận không khớp.'
  }
  return error?.message || 'Không thể đặt lại mật khẩu. Vui lòng thử lại.'
}

export function ResetPasswordPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()

  const [resetToken] = useState(() => searchParams.get('token')?.trim() || '')
  const [verifyState, setVerifyState] = useState(() =>
    searchParams.get('token')?.trim() ? 'verifying' : 'missing',
  )
  const [verifyError, setVerifyError] = useState('')
  const [submitError, setSubmitError] = useState('')
  const [isResetSuccess, setIsResetSuccess] = useState(false)

  useEffect(() => {
    if (searchParams.has('token')) {
      navigate('/reset-password', { replace: true })
    }
  }, [searchParams, navigate])

  useEffect(() => {
    if (!resetToken) return undefined
    let cancelled = false

    authApi
      .verifyResetToken(resetToken)
      .then(() => {
        if (!cancelled) {
          setVerifyState('valid')
          setVerifyError('')
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setVerifyState('invalid')
          setVerifyError(getResetPasswordErrorMessage(error))
        }
      })

    return () => {
      cancelled = true
    }
  }, [resetToken])

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(resetPasswordSchema),
    defaultValues: {
      newPassword: '',
      confirmPassword: '',
    },
  })

  const resetMutation = useMutation({
    mutationFn: authApi.resetPassword,
    onSuccess: () => {
      setSubmitError('')
      setIsResetSuccess(true)
    },
    onError: (error) => {
      if (error?.fieldErrors) {
        for (const [field, message] of Object.entries(error.fieldErrors)) {
          if (field === 'newPassword' || field === 'confirmPassword') {
            setError(field, { type: 'server', message })
          }
        }
      }
      setSubmitError(getResetPasswordErrorMessage(error))
    },
  })

  const onSubmit = (values) => {
    if (!resetToken || resetMutation.isPending) return
    setSubmitError('')
    resetMutation.mutate({
      token: resetToken,
      newPassword: values.newPassword,
      confirmPassword: values.confirmPassword,
    })
  }

  return (
    <AuthLayout
      activeTab="reset"
      title="Đặt lại mật khẩu"
      subtitle="Nhập mật khẩu mới để khôi phục quyền truy cập tài khoản SmartShop."
    >
      {verifyState === 'verifying' ? (
        <div className="mt-6 flex flex-col items-center gap-3 py-6 text-center text-sm text-slate-600">
          <Loader2 className="h-6 w-6 animate-spin text-blue-600" aria-hidden="true" />
          <span>Đang xác minh liên kết đặt lại mật khẩu...</span>
        </div>
      ) : verifyState === 'missing' || verifyState === 'invalid' ? (
        <div className="mt-5 space-y-5">
          <div
            role="alert"
            className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50/90 px-3.5 py-3 text-sm text-red-700"
          >
            <AlertCircle
              className="mt-0.5 h-4 w-4 shrink-0 text-red-600"
              aria-hidden="true"
            />
            <span>
              {verifyState === 'missing'
                ? 'Liên kết đặt lại mật khẩu thiếu mã xác thực hoặc không hợp lệ.'
                : verifyError ||
                  'Liên kết đặt lại mật khẩu không hợp lệ, đã hết hạn hoặc đã được sử dụng.'}
            </span>
          </div>

          <Link
            to="/forgot-password"
            className="flex h-11 w-full items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 px-5 text-sm font-semibold text-white shadow-md shadow-blue-600/25 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-lg hover:shadow-blue-600/35"
          >
            <span>Yêu cầu liên kết mới</span>
            <ArrowRight className="h-4 w-4" aria-hidden="true" />
          </Link>

          <p className="text-center text-sm text-slate-500">
            <Link
              to="/login"
              className="font-semibold text-blue-600 transition-colors hover:text-blue-700 hover:underline"
            >
              Quay lại đăng nhập
            </Link>
          </p>
        </div>
      ) : isResetSuccess ? (
        <div className="mt-5 space-y-5">
          <div
            role="status"
            className="flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50/90 px-3.5 py-3 text-sm text-emerald-800"
          >
            <CheckCircle2
              className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600"
              aria-hidden="true"
            />
            <span>
              Đặt lại mật khẩu thành công! Tất cả phiên đăng nhập trước đó đã được vô hiệu
              hóa. Vui lòng đăng nhập bằng mật khẩu mới.
            </span>
          </div>

          <Link
            to="/login"
            className="flex h-11 w-full items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 px-5 text-sm font-semibold text-white shadow-md shadow-blue-600/25 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-lg hover:shadow-blue-600/35"
          >
            <span>Đăng nhập ngay</span>
            <ArrowRight className="h-4 w-4" aria-hidden="true" />
          </Link>
        </div>
      ) : (
        <>
          {submitError ? (
            <div
              role="alert"
              className="mt-5 flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50/90 px-3.5 py-3 text-sm text-red-700"
            >
              <AlertCircle
                className="mt-0.5 h-4 w-4 shrink-0 text-red-600"
                aria-hidden="true"
              />
              <div>
                <p>{submitError}</p>
                <Link
                  to="/forgot-password"
                  className="mt-1 inline-block text-xs font-semibold underline hover:text-red-800"
                >
                  Yêu cầu liên kết mới
                </Link>
              </div>
            </div>
          ) : null}

          <form onSubmit={handleSubmit(onSubmit)} className="mt-6 space-y-4" noValidate>
            <div>
              <label
                htmlFor="reset-new-password"
                className="block text-sm font-medium text-slate-700"
              >
                Mật khẩu mới
              </label>
              <div className="mt-1.5">
                <PasswordInput
                  id="reset-new-password"
                  autoComplete="new-password"
                  placeholder="Nhập mật khẩu mới (8–72 ký tự)"
                  disabled={resetMutation.isPending}
                  aria-invalid={Boolean(errors.newPassword)}
                  className="h-11 rounded-xl border-slate-200 bg-slate-50/60"
                  {...register('newPassword')}
                />
              </div>
              {errors.newPassword ? (
                <p className="mt-1.5 text-xs font-medium text-red-600" role="alert">
                  {errors.newPassword.message}
                </p>
              ) : null}
            </div>

            <div>
              <label
                htmlFor="reset-confirm-password"
                className="block text-sm font-medium text-slate-700"
              >
                Xác nhận mật khẩu mới
              </label>
              <div className="mt-1.5">
                <PasswordInput
                  id="reset-confirm-password"
                  autoComplete="new-password"
                  placeholder="Nhập lại mật khẩu mới"
                  disabled={resetMutation.isPending}
                  aria-invalid={Boolean(errors.confirmPassword)}
                  className="h-11 rounded-xl border-slate-200 bg-slate-50/60"
                  {...register('confirmPassword')}
                />
              </div>
              {errors.confirmPassword ? (
                <p className="mt-1.5 text-xs font-medium text-red-600" role="alert">
                  {errors.confirmPassword.message}
                </p>
              ) : null}
            </div>

            <button
              type="submit"
              disabled={resetMutation.isPending}
              className="group relative mt-2 flex h-11 w-full cursor-pointer items-center justify-center gap-2 overflow-hidden rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 px-5 text-sm font-semibold text-white shadow-md shadow-blue-600/25 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-lg hover:shadow-blue-600/35 active:scale-[0.97] active:translate-y-0 disabled:cursor-not-allowed disabled:opacity-70"
            >
              {resetMutation.isPending ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                  <span>Đang cập nhật mật khẩu...</span>
                </>
              ) : (
                <>
                  <span>Đặt lại mật khẩu</span>
                  <ArrowRight
                    className="h-4 w-4 transition-transform duration-200 group-hover:translate-x-1"
                    aria-hidden="true"
                  />
                </>
              )}
            </button>
          </form>
        </>
      )}
    </AuthLayout>
  )
}
