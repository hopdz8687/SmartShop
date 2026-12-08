import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { AlertCircle, ArrowLeft, Loader2 } from 'lucide-react'
import { AuthLayout } from '@/components/layout/AuthLayout'
import { authApi } from '@/features/auth/api/authApi'
import { useAuth } from '@/hooks/useAuth'

function mapGoogleAuthError(error) {
  switch (error?.errorCode) {
    case 'GOOGLE_EMAIL_NOT_VERIFIED':
      return 'Email Google của bạn chưa được Google xác minh.'
    case 'ACCOUNT_NOT_ACTIVE':
      return 'Tài khoản SmartShop của bạn hiện không hoạt động hoặc đã bị khóa.'
    case 'GOOGLE_OAUTH_STATE_INVALID':
      return 'Phiên đăng nhập Google đã hết hạn hoặc không hợp lệ. Vui lòng thử lại.'
    case 'GOOGLE_ACCOUNT_MISMATCH':
      return 'Email này đã được liên kết với một tài khoản Google khác.'
    case 'GOOGLE_AUTH_NOT_CONFIGURED':
      return 'Đăng nhập bằng Google hiện chưa được cấu hình trên máy chủ.'
    case 'GOOGLE_TOKEN_INVALID':
    case 'GOOGLE_AUTH_FAILED':
      return 'Không thể xác thực tài khoản Google. Vui lòng thử lại.'
    default:
      return error?.message || 'Đăng nhập bằng Google thất bại. Vui lòng thử lại.'
  }
}

export function GoogleCallbackPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const { setSession } = useAuth()
  const hasStartedRef = useRef(false)
  const [errorMessage, setErrorMessage] = useState('')

  useEffect(() => {
    if (hasStartedRef.current) return
    hasStartedRef.current = true

    const oauthError = searchParams.get('error')
    const code = searchParams.get('code')
    const state = searchParams.get('state')

    const storedState = sessionStorage.getItem('smartshop_google_oauth_state')
    const redirectTarget = sessionStorage.getItem('smartshop_google_oauth_redirect') || '/account'
    sessionStorage.removeItem('smartshop_google_oauth_state')
    sessionStorage.removeItem('smartshop_google_oauth_redirect')

    if (oauthError) {
      queueMicrotask(() => {
        setErrorMessage(
          oauthError === 'access_denied'
            ? 'Bạn đã hủy đăng nhập bằng Google.'
            : 'Google từ chối yêu cầu xác thực. Vui lòng thử lại.',
        )
      })
      return
    }

    if (!code || !state) {
      queueMicrotask(() => {
        setErrorMessage('Thiếu thông tin xác thực từ Google. Vui lòng thử lại.')
      })
      return
    }

    if (!storedState || storedState !== state) {
      queueMicrotask(() => {
        setErrorMessage('Phiên xác thực Google không hợp lệ hoặc đã hết hạn. Vui lòng thử lại.')
      })
      return
    }

    authApi
      .googleCallback({ code, state })
      .then((response) => {
        const { accessToken, user } = response?.data || {}
        if (!accessToken || !user) {
          throw new Error('Phản hồi đăng nhập không hợp lệ.')
        }
        setSession(accessToken, user)
        navigate(redirectTarget, { replace: true })
      })
      .catch((err) => {
        setErrorMessage(mapGoogleAuthError(err))
      })
  }, [navigate, searchParams, setSession])

  return (
    <AuthLayout
      activeTab="login"
      title="Đăng nhập bằng Google"
      subtitle="Đang hoàn tất xác thực tài khoản SmartShop của bạn."
    >
      {errorMessage ? (
        <div className="mt-6 space-y-5">
          <div
            role="alert"
            className="flex items-start gap-2.5 rounded-xl border border-red-200 bg-red-50/90 px-4 py-3.5 text-sm text-red-700"
          >
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" aria-hidden="true" />
            <span>{errorMessage}</span>
          </div>
          <Link
            to="/login"
            className="inline-flex h-11 w-full items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 px-5 text-sm font-semibold text-white shadow-md shadow-blue-600/25 transition-all hover:opacity-95"
          >
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            <span>Quay lại trang đăng nhập</span>
          </Link>
        </div>
      ) : (
        <div className="mt-8 flex flex-col items-center justify-center gap-3 py-8 text-center">
          <Loader2 className="h-8 w-8 animate-spin text-blue-600" aria-hidden="true" />
          <p className="text-sm font-medium text-slate-700">
            Đang xác minh tài khoản Google...
          </p>
        </div>
      )}
    </AuthLayout>
  )
}
