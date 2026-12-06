import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { AlertCircle, ArrowLeft, ArrowRight, CheckCircle2, Loader2, Mail } from 'lucide-react'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { authApi } from '@/features/auth/api/authApi'
import { forgotPasswordSchema } from '@/features/auth/schemas/authSchemas'
import { cn } from '@/lib/utils'

function getForgotPasswordErrorMessage(error) {
  if (error?.status === 429 || error?.errorCode === 'TOO_MANY_REQUESTS') {
    return 'Bạn đã gửi quá nhiều yêu cầu. Vui lòng thử lại sau ít phút.'
  }
  if (
    error?.status === 503 ||
    error?.errorCode === 'PASSWORD_RESET_UNAVAILABLE' ||
    error?.errorCode === 'EMAIL_DELIVERY_FAILED'
  ) {
    return 'Dịch vụ gửi email đặt lại mật khẩu hiện tạm thời không khả dụng. Vui lòng thử lại sau.'
  }
  return error?.message || 'Không thể xử lý yêu cầu lúc này. Vui lòng thử lại.'
}

export function ForgotPasswordPage() {
  const [serverError, setServerError] = useState('')
  const [isSubmitted, setIsSubmitted] = useState(false)

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(forgotPasswordSchema),
    defaultValues: { email: '' },
  })

  const forgotMutation = useMutation({
    mutationFn: authApi.forgotPassword,
    onSuccess: () => {
      setServerError('')
      setIsSubmitted(true)
    },
    onError: (error) => {
      if (error?.fieldErrors?.email) {
        setError('email', { type: 'server', message: error.fieldErrors.email })
      }
      setServerError(getForgotPasswordErrorMessage(error))
    },
  })

  const onSubmit = (values) => {
    if (forgotMutation.isPending) return
    setServerError('')
    forgotMutation.mutate({ email: values.email.trim() })
  }

  return (
    <AuthLayout
      activeTab="forgot"
      title="Quên mật khẩu"
      subtitle="Nhập địa chỉ email tài khoản để nhận liên kết đặt lại mật khẩu."
    >
      {isSubmitted ? (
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
              Nếu email tồn tại trong hệ thống và tài khoản đang hoạt động, chúng tôi đã gửi
              liên kết đặt lại mật khẩu. Vui lòng kiểm tra hộp thư đến hoặc thư mục spam.
            </span>
          </div>

          <Link
            to="/login"
            className="group flex h-11 w-full items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 px-5 text-sm font-semibold text-white shadow-md shadow-blue-600/25 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-lg hover:shadow-blue-600/35"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            <span>Quay lại đăng nhập</span>
          </Link>
        </div>
      ) : (
        <>
          {serverError ? (
            <div
              role="alert"
              className="mt-5 flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50/90 px-3.5 py-3 text-sm text-red-700"
            >
              <AlertCircle
                className="mt-0.5 h-4 w-4 shrink-0 text-red-600"
                aria-hidden="true"
              />
              <span>{serverError}</span>
            </div>
          ) : null}

          <form onSubmit={handleSubmit(onSubmit)} className="mt-6 space-y-4" noValidate>
            <div>
              <label
                htmlFor="forgot-email"
                className="block text-sm font-medium text-slate-700"
              >
                Email
              </label>
              <div className="relative mt-1.5 group">
                <Mail
                  className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400 transition-all duration-200 group-focus-within:scale-110 group-focus-within:text-blue-600"
                  aria-hidden="true"
                />
                <input
                  id="forgot-email"
                  type="email"
                  autoComplete="email"
                  placeholder="ban@example.com"
                  disabled={forgotMutation.isPending}
                  aria-invalid={Boolean(errors.email)}
                  className={cn(
                    'h-11 w-full rounded-xl border border-slate-200 bg-slate-50/60 pl-10 pr-3.5 text-sm text-slate-900 placeholder:text-slate-400 outline-none transition-all duration-200 hover:border-slate-300 focus:border-blue-600 focus:bg-white focus:ring-4 focus:ring-blue-600/12 disabled:opacity-60',
                    errors.email && 'border-red-400 focus:border-red-500 focus:ring-red-500/15',
                  )}
                  {...register('email')}
                />
              </div>
              {errors.email ? (
                <p className="mt-1.5 text-xs font-medium text-red-600" role="alert">
                  {errors.email.message}
                </p>
              ) : null}
            </div>

            <button
              type="submit"
              disabled={forgotMutation.isPending}
              className="group relative mt-2 flex h-11 w-full cursor-pointer items-center justify-center gap-2 overflow-hidden rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 px-5 text-sm font-semibold text-white shadow-md shadow-blue-600/25 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-lg hover:shadow-blue-600/35 active:scale-[0.97] active:translate-y-0 disabled:cursor-not-allowed disabled:opacity-70"
            >
              {forgotMutation.isPending ? (
                <>
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                  <span>Đang gửi yêu cầu...</span>
                </>
              ) : (
                <>
                  <span>Gửi liên kết đặt lại mật khẩu</span>
                  <ArrowRight
                    className="h-4 w-4 transition-transform duration-200 group-hover:translate-x-1"
                    aria-hidden="true"
                  />
                </>
              )}
            </button>
          </form>

          <p className="mt-6 text-center text-sm text-slate-500">
            Đã nhớ mật khẩu?{' '}
            <Link
              to="/login"
              className="font-semibold text-blue-600 transition-colors hover:text-blue-700 hover:underline"
            >
              Quay lại đăng nhập
            </Link>
          </p>
        </>
      )}
    </AuthLayout>
  )
}
