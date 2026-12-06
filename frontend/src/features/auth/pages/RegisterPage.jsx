import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import {
  AlertCircle,
  ArrowRight,
  Eye,
  EyeOff,
  Loader2,
  Lock,
  Mail,
  Phone,
  User,
} from 'lucide-react'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { authApi } from '@/features/auth/api/authApi'
import { registerSchema } from '@/features/auth/schemas/authSchemas'
import { cn } from '@/lib/utils'

const REGISTER_FIELDS = new Set(['fullName', 'email', 'phone', 'password'])

function getPasswordStrength(value) {
  if (!value) return null
  if (value.length < 8) {
    return { level: 1, label: 'Chưa đủ 8 ký tự', barClass: 'bg-red-500', textClass: 'text-red-600' }
  }
  let score = 1
  if (value.length >= 12) score += 1
  if (/[a-z]/.test(value) && /[A-Z]/.test(value)) score += 1
  if (/\d/.test(value) && /[^A-Za-z0-9]/.test(value)) score += 1

  if (score <= 1) {
    return { level: 1, label: 'Yếu', barClass: 'bg-red-500', textClass: 'text-red-600' }
  }
  if (score === 2) {
    return { level: 2, label: 'Trung bình', barClass: 'bg-amber-500', textClass: 'text-amber-600' }
  }
  if (score === 3) {
    return { level: 3, label: 'Khá', barClass: 'bg-blue-500', textClass: 'text-blue-600' }
  }
  return { level: 4, label: 'Mạnh', barClass: 'bg-emerald-500', textClass: 'text-emerald-600' }
}

export function RegisterPage() {
  const navigate = useNavigate()
  const [serverError, setServerError] = useState('')
  const [shakeKey, setShakeKey] = useState(0)
  const [showPassword, setShowPassword] = useState(false)
  const [showConfirmPassword, setShowConfirmPassword] = useState(false)
  const [capsLockOn, setCapsLockOn] = useState(false)
  const [passwordPreview, setPasswordPreview] = useState('')

  const {
    register,
    handleSubmit,
    setError,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(registerSchema),
    defaultValues: {
      fullName: '',
      email: '',
      phone: '',
      password: '',
      confirmPassword: '',
    },
  })

  const registerMutation = useMutation({
    mutationFn: authApi.register,
    onSuccess: (response) => {
      navigate('/login', {
        replace: true,
        state: { registeredEmail: response.data.email },
      })
    },
    onError: (error) => {
      if (error?.errorCode === 'EMAIL_ALREADY_EXISTS') {
        setError('email', {
          type: 'server',
          message: 'Email này đã tồn tại trong hệ thống',
        })
      }
      if (error?.fieldErrors) {
        for (const [field, message] of Object.entries(error.fieldErrors)) {
          if (REGISTER_FIELDS.has(field)) {
            setError(field, { type: 'server', message })
          }
        }
      }
      if (error?.status === 409 || error?.errorCode === 'EMAIL_ALREADY_EXISTS') {
        setServerError('Email này đã được đăng ký. Vui lòng sử dụng email khác hoặc đăng nhập.')
      } else {
        setServerError(error?.message || 'Đăng ký thất bại. Vui lòng kiểm tra lại thông tin.')
      }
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
    const trimmedPhone = values.phone?.trim()
    registerMutation.mutate({
      fullName: values.fullName.trim(),
      email: values.email.trim(),
      phone: trimmedPhone ? trimmedPhone : undefined,
      password: values.password,
    })
  }

  const inputBaseClass =
    'h-11 w-full rounded-xl border border-slate-200 bg-slate-50/60 pl-10 pr-4 text-sm text-slate-900 placeholder:text-slate-400 outline-none transition-all duration-200 focus:border-blue-600 focus:bg-white focus:ring-4 focus:ring-blue-600/12 disabled:opacity-60'
  const passwordField = register('password')
  const passwordStrength = getPasswordStrength(passwordPreview)

  return (
    <AuthLayout
      activeTab="register"
      title="Tạo tài khoản SmartShop"
      subtitle="Đăng ký tài khoản khách hàng (Customer) để bắt đầu mua sắm."
    >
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
        {/* Full Name */}
        <div>
          <label
            htmlFor="register-fullName"
            className="block text-sm font-medium text-slate-700"
          >
            Họ và tên
          </label>
          <div className="relative mt-1.5 group">
            <User
              className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400 transition-colors group-focus-within:text-blue-600"
              aria-hidden="true"
            />
            <input
              id="register-fullName"
              type="text"
              autoComplete="name"
              placeholder="Nguyễn Văn A"
              disabled={registerMutation.isPending}
              aria-invalid={Boolean(errors.fullName)}
              className={cn(
                inputBaseClass,
                errors.fullName && 'border-red-400 focus:border-red-500 focus:ring-red-500/15',
              )}
              {...register('fullName')}
            />
          </div>
          {errors.fullName ? (
            <p className="mt-1.5 text-xs font-medium text-red-600" role="alert">
              {errors.fullName.message}
            </p>
          ) : null}
        </div>

        {/* Email */}
        <div>
          <label
            htmlFor="register-email"
            className="block text-sm font-medium text-slate-700"
          >
            Email
          </label>
          <div className="relative mt-1.5 group">
            <Mail
              className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400 transition-colors group-focus-within:text-blue-600"
              aria-hidden="true"
            />
            <input
              id="register-email"
              type="email"
              autoComplete="email"
              placeholder="ban@email.com"
              disabled={registerMutation.isPending}
              aria-invalid={Boolean(errors.email)}
              className={cn(
                inputBaseClass,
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

        {/* Phone */}
        <div>
          <label
            htmlFor="register-phone"
            className="block text-sm font-medium text-slate-700"
          >
            Số điện thoại{' '}
            <span className="text-xs font-normal text-slate-400">(tùy chọn)</span>
          </label>
          <div className="relative mt-1.5 group">
            <Phone
              className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400 transition-colors group-focus-within:text-blue-600"
              aria-hidden="true"
            />
            <input
              id="register-phone"
              type="tel"
              autoComplete="tel"
              placeholder="0901234567"
              disabled={registerMutation.isPending}
              aria-invalid={Boolean(errors.phone)}
              className={cn(
                inputBaseClass,
                errors.phone && 'border-red-400 focus:border-red-500 focus:ring-red-500/15',
              )}
              {...register('phone')}
            />
          </div>
          {errors.phone ? (
            <p className="mt-1.5 text-xs font-medium text-red-600" role="alert">
              {errors.phone.message}
            </p>
          ) : null}
        </div>

        {/* Password */}
        <div>
          <label
            htmlFor="register-password"
            className="block text-sm font-medium text-slate-700"
          >
            Mật khẩu
          </label>
          <div className="relative mt-1.5 group">
            <Lock
              className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400 transition-colors group-focus-within:text-blue-600"
              aria-hidden="true"
            />
            <input
              id="register-password"
              type={showPassword ? 'text' : 'password'}
              autoComplete="new-password"
              placeholder="Tối thiểu 8 ký tự"
              disabled={registerMutation.isPending}
              aria-invalid={Boolean(errors.password)}
              onKeyUp={handleKeyEvent}
              onKeyDown={handleKeyEvent}
              className={cn(
                inputBaseClass,
                'pr-11',
                errors.password && 'border-red-400 focus:border-red-500 focus:ring-red-500/15',
              )}
              {...passwordField}
              onChange={(event) => {
                passwordField.onChange(event)
                setPasswordPreview(event.target.value)
              }}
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
          {passwordStrength ? (
            <div className="mt-2 space-y-1">
              <div className="grid grid-cols-4 gap-1.5">
                {Array.from({ length: 4 }).map((_, idx) => (
                  <span
                    key={idx}
                    className={cn(
                      'h-1 rounded-full transition-colors',
                      idx < passwordStrength.level ? passwordStrength.barClass : 'bg-slate-200',
                    )}
                  />
                ))}
              </div>
              <p className={cn('text-[11px] font-medium', passwordStrength.textClass)}>
                Độ mạnh mật khẩu: {passwordStrength.label}
              </p>
            </div>
          ) : null}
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

        {/* Confirm Password */}
        <div>
          <label
            htmlFor="register-confirmPassword"
            className="block text-sm font-medium text-slate-700"
          >
            Xác nhận mật khẩu
          </label>
          <div className="relative mt-1.5 group">
            <Lock
              className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400 transition-colors group-focus-within:text-blue-600"
              aria-hidden="true"
            />
            <input
              id="register-confirmPassword"
              type={showConfirmPassword ? 'text' : 'password'}
              autoComplete="new-password"
              placeholder="Nhập lại mật khẩu"
              disabled={registerMutation.isPending}
              aria-invalid={Boolean(errors.confirmPassword)}
              className={cn(
                inputBaseClass,
                'pr-11',
                errors.confirmPassword && 'border-red-400 focus:border-red-500 focus:ring-red-500/15',
              )}
              {...register('confirmPassword')}
            />
            <button
              type="button"
              onClick={() => setShowConfirmPassword((prev) => !prev)}
              aria-label={showConfirmPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
              className="absolute right-2.5 top-1/2 -translate-y-1/2 cursor-pointer rounded-lg p-1.5 text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-700"
            >
              {showConfirmPassword ? (
                <EyeOff className="h-4 w-4" aria-hidden="true" />
              ) : (
                <Eye className="h-4 w-4" aria-hidden="true" />
              )}
            </button>
          </div>
          {errors.confirmPassword ? (
            <p className="mt-1.5 text-xs font-medium text-red-600" role="alert">
              {errors.confirmPassword.message}
            </p>
          ) : null}
        </div>

        {/* Submit Button with Shimmer */}
        <button
          type="submit"
          disabled={registerMutation.isPending}
          className="group relative mt-2 flex h-11 w-full cursor-pointer items-center justify-center gap-2 overflow-hidden rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 px-5 text-sm font-semibold text-white shadow-md shadow-blue-600/25 transition-all duration-200 hover:shadow-lg hover:shadow-blue-600/30 active:scale-[0.985] disabled:cursor-not-allowed disabled:opacity-70"
        >
          <span
            className="pointer-events-none absolute inset-0 -translate-x-full bg-gradient-to-r from-transparent via-white/25 to-transparent transition-transform duration-700 ease-out group-hover:translate-x-full"
            aria-hidden="true"
          />
          {registerMutation.isPending ? (
            <>
              <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
              <span>Đang tạo tài khoản...</span>
            </>
          ) : (
            <>
              <span>Đăng ký tài khoản</span>
              <ArrowRight
                className="h-4 w-4 transition-transform duration-200 group-hover:translate-x-0.5"
                aria-hidden="true"
              />
            </>
          )}
        </button>
      </form>

      <p className="mt-6 text-center text-sm text-slate-500">
        Đã có tài khoản?{' '}
        <Link
          to="/login"
          className="font-semibold text-blue-600 transition-colors hover:text-blue-700 hover:underline"
        >
          Đăng nhập ngay
        </Link>
      </p>
    </AuthLayout>
  )
}
