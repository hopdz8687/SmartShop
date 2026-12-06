import { useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import {
  AlertCircle,
  ArrowRight,
  CheckCircle2,
  Eye,
  EyeOff,
  Loader2,
  Lock,
  Mail,
} from 'lucide-react'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { authApi } from '@/features/auth/api/authApi'
import { loginSchema } from '@/features/auth/schemas/authSchemas'
import { useAuth } from '@/hooks/useAuth'
import { cn } from '@/lib/utils'

function getLoginErrorMessage(error) {
  if (error?.status === 401 || error?.errorCode === 'INVALID_CREDENTIALS') {
    return 'Email hoặc mật khẩu không chính xác.'
  }
  if (error?.status === 403 || error?.errorCode === 'ACCOUNT_NOT_ACTIVE') {
    return 'Tài khoản hiện không ở trạng thái hoạt động hoặc đã bị khóa.'
  }
  return error?.message || 'Đăng nhập thất bại. Vui lòng thử lại.'
}

export function LoginPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const { setSession } = useAuth()
  const [serverError, setServerError] = useState('')
  const [shakeKey, setShakeKey] = useState(0)
  const [showPassword, setShowPassword] = useState(false)
  const [capsLockOn, setCapsLockOn] = useState(false)

  const registeredEmail = location.state?.registeredEmail || ''
  const emailChangedSuccess = Boolean(location.state?.emailChangedSuccess)
  const redirectTarget = location.state?.from
    ? `${location.state.from.pathname}${location.state.from.search || ''}`
    : '/account'

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(loginSchema),
    defaultValues: {
      email: registeredEmail,
      password: '',
    },
  })

  const loginMutation = useMutation({
    mutationFn: authApi.login,
    onSuccess: (response) => {
      const { accessToken, user } = response.data
      setSession(accessToken, user)
      navigate(redirectTarget, { replace: true })
    },
    onError: (error) => {
      if (error?.fieldErrors) {
        for (const [field, message] of Object.entries(error.fieldErrors)) {
          if (field === 'email' || field === 'password') {
            setError(field, { type: 'server', message })
          }
        }
      }
      setServerError(getLoginErrorMessage(error))
      setShakeKey((prev) => prev + 1)
    },
  })

  const handleKeyEvent = (event) => {
    if (typeof event.getModifierState === 'function') {
      setCapsLockOn(event.getModifierState('CapsLock'))
    }
  }

  const onSubmit = (values) => {
    setServerError('')
    loginMutation.mutate({
      email: values.email.trim(),
      password: values.password,
    })
  }

  return (
    <AuthLayout
      activeTab="login"
      title="Chào mừng trở lại"
      subtitle="Nhập tài khoản để tiếp tục mua sắm và theo dõi đơn hàng."
    >
      {registeredEmail ? (
        <div
          role="status"
          className="mt-5 flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50/90 px-3.5 py-3 text-sm text-emerald-800"
        >
          <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
          <span>Đăng ký thành công! Vui lòng đăng nhập bằng tài khoản vừa tạo.</span>
        </div>
      ) : null}

      {emailChangedSuccess ? (
        <div
          role="status"
          className="mt-5 flex items-start gap-2.5 rounded-xl border border-emerald-200 bg-emerald-50/90 px-3.5 py-3 text-sm text-emerald-800"
        >
          <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
          <span>
            Email của bạn đã được thay đổi thành công. Vui lòng đăng nhập lại bằng địa chỉ
            email mới.
          </span>
        </div>
      ) : null}

      {serverError ? (
        <div
          key={shakeKey}
          role="alert"
          className="animate-auth-shake mt-5 flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50/90 px-3.5 py-3 text-sm text-red-700"
        >
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" aria-hidden="true" />
          <span>{serverError}</span>
        </div>
      ) : null}

      <form onSubmit={handleSubmit(onSubmit)} className="mt-6 space-y-4" noValidate>
        {/* Email */}
        <div>
          <label
            htmlFor="login-email"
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
              id="login-email"
              type="email"
              autoComplete="email"
              placeholder="ban@email.com"
              disabled={loginMutation.isPending}
              aria-invalid={Boolean(errors.email)}
              className={cn(
                'h-11 w-full rounded-xl border border-slate-200 bg-slate-50/60 pl-10 pr-4 text-sm text-slate-900 placeholder:text-slate-400 outline-none transition-all duration-200 hover:border-slate-300 focus:border-blue-600 focus:bg-white focus:ring-4 focus:ring-blue-600/12 disabled:opacity-60',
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

        {/* Password */}
        <div>
          <div className="flex items-center justify-between gap-2">
            <label
              htmlFor="login-password"
              className="block text-sm font-medium text-slate-700"
            >
              Mật khẩu
            </label>
            <Link
              to="/forgot-password"
              className="text-xs font-medium text-blue-600 transition-colors hover:text-blue-700 hover:underline"
            >
              Quên mật khẩu?
            </Link>
          </div>
          <div className="relative mt-1.5 group">
            <Lock
              className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400 transition-all duration-200 group-focus-within:scale-110 group-focus-within:text-blue-600"
              aria-hidden="true"
            />
            <input
              id="login-password"
              type={showPassword ? 'text' : 'password'}
              autoComplete="current-password"
              placeholder="Nhập mật khẩu"
              disabled={loginMutation.isPending}
              aria-invalid={Boolean(errors.password)}
              onKeyUp={handleKeyEvent}
              onKeyDown={handleKeyEvent}
              className={cn(
                'h-11 w-full rounded-xl border border-slate-200 bg-slate-50/60 pl-10 pr-11 text-sm text-slate-900 placeholder:text-slate-400 outline-none transition-all duration-200 hover:border-slate-300 focus:border-blue-600 focus:bg-white focus:ring-4 focus:ring-blue-600/12 disabled:opacity-60',
                errors.password && 'border-red-400 focus:border-red-500 focus:ring-red-500/15',
              )}
              {...register('password')}
            />
            <button
              type="button"
              onClick={() => setShowPassword((prev) => !prev)}
              aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 cursor-pointer rounded-lg p-1.5 text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-700"
            >
              {showPassword ? (
                <EyeOff className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Eye className="h-4 w-4" aria-hidden="true" />
              )}
            </button>
          </div>

          {errors.password ? (
            <p className="mt-1.5 text-xs font-medium text-red-600" role="alert">
              {errors.password.message}
            </p>
          ) : null}

          {capsLockOn ? (
            <p className="mt-1.5 flex items-center gap-1 text-xs font-medium text-amber-600">
              <AlertCircle className="h-3.5 w-3.5" aria-hidden="true" />
              Phím Caps Lock đang bật
            </p>
          ) : null}
        </div>

        {/* Submit Button with Shimmer */}
        <button
          type="submit"
          disabled={loginMutation.isPending}
          className="group relative mt-2 flex h-11 w-full cursor-pointer items-center justify-center gap-2 overflow-hidden rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 px-5 text-sm font-semibold text-white shadow-md shadow-blue-600/25 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-lg hover:shadow-blue-600/35 active:scale-[0.97] active:translate-y-0 disabled:cursor-not-allowed disabled:opacity-70"
        >
          <span
            className="pointer-events-none absolute inset-0 -translate-x-full bg-gradient-to-r from-transparent via-white/25 to-transparent transition-transform duration-700 ease-out group-hover:translate-x-full"
            aria-hidden="true"
          />
          {loginMutation.isPending ? (
            <>
              <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              <span>Đang đăng nhập...</span>
            </>
          ) : (
            <>
              <span>Đăng nhập</span>
              <ArrowRight
                className="h-4 w-4 transition-transform duration-200 group-hover:translate-x-1"
                aria-hidden="true"
              />
            </>
          )}
        </button>
      </form>

      <p className="mt-6 text-center text-sm text-slate-500">
        Chưa có tài khoản?{' '}
        <Link
          to="/register"
          className="font-semibold text-blue-600 transition-colors hover:text-blue-700 hover:underline"
        >
          Đăng ký ngay
        </Link>
      </p>
    </AuthLayout>
  )
}
