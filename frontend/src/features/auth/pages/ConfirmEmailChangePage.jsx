import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { AlertCircle, ArrowLeft, CheckCircle2, Loader2, MailCheck } from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { authApi } from '@/features/auth/api/authApi'
import { useAuth } from '@/hooks/useAuth'

function mapConfirmChangeError(error) {
  switch (error?.errorCode) {
    case 'EMAIL_CHANGE_FORBIDDEN':
      return 'Liên kết xác nhận đổi email này không thuộc về tài khoản đang đăng nhập.'
    case 'EMAIL_ALREADY_EXISTS':
      return 'Địa chỉ email mới đã được tài khoản khác sử dụng trước khi bạn xác nhận.'
    case 'INVALID_OR_EXPIRED_EMAIL_CHANGE_TOKEN':
      return 'Liên kết xác nhận đổi email không hợp lệ, đã hết hạn, đã bị hủy hoặc đã được sử dụng.'
    default:
      return error?.message || 'Không thể xác nhận thay đổi email. Vui lòng thử lại sau.'
  }
}

export function ConfirmEmailChangePage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const { logout } = useAuth()

  const [changeToken] = useState(() => searchParams.get('token')?.trim() || '')
  const [status, setStatus] = useState(() =>
    searchParams.get('token')?.trim() ? 'confirming' : 'missing',
  )
  const [errorMessage, setErrorMessage] = useState('')
  const submittedRef = useRef(false)
  const logoutRef = useRef(logout)

  useEffect(() => {
    logoutRef.current = logout
  }, [logout])

  useEffect(() => {
    if (searchParams.has('token')) {
      navigate('/confirm-email-change', { replace: true })
    }
  }, [searchParams, navigate])

  useEffect(() => {
    if (!changeToken || submittedRef.current) return
    submittedRef.current = true

    authApi
      .confirmEmailChange(changeToken)
      .then(async () => {
        setStatus('success')
        await logoutRef.current?.()
        navigate('/login', {
          replace: true,
          state: { emailChangedSuccess: true },
        })
      })
      .catch((error) => {
        setErrorMessage(mapConfirmChangeError(error))
        setStatus('error')
      })
  }, [changeToken, navigate])

  return (
    <AppShell>
      <div className="mx-auto max-w-lg py-6">
        <Card className="border-border/80 shadow-sm">
          <CardHeader className="border-b border-border/60 pb-4">
            <div className="flex items-center gap-2.5">
              <div className="flex size-9 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <MailCheck className="size-5" aria-hidden="true" />
              </div>
              <div>
                <CardTitle className="text-xl">Xác nhận thay đổi email</CardTitle>
                <CardDescription>
                  Hoàn tất thay đổi địa chỉ email đăng nhập tài khoản SmartShop
                </CardDescription>
              </div>
            </div>
          </CardHeader>

          <CardContent className="space-y-5 pt-6">
            {status === 'confirming' ? (
              <div className="flex flex-col items-center gap-3 py-6 text-center text-sm text-muted-foreground">
                <Loader2 className="size-7 animate-spin text-primary" aria-hidden="true" />
                <p>Đang xác nhận thay đổi email...</p>
              </div>
            ) : status === 'success' ? (
              <div className="space-y-5">
                <Alert className="border-emerald-200 bg-emerald-50/80 text-emerald-900">
                  <CheckCircle2 className="size-4 text-emerald-600" aria-hidden="true" />
                  <AlertDescription>
                    Email của bạn đã được thay đổi thành công. Vui lòng đăng nhập lại bằng địa
                    chỉ email mới.
                  </AlertDescription>
                </Alert>
                <Button asChild className="w-full">
                  <Link to="/login" replace state={{ emailChangedSuccess: true }}>
                    Đăng nhập lại
                  </Link>
                </Button>
              </div>
            ) : (
              <div className="space-y-5">
                <Alert variant="destructive">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription>
                    {status === 'missing'
                      ? 'Liên kết xác nhận đổi email thiếu mã xác thực hoặc không hợp lệ.'
                      : errorMessage}
                  </AlertDescription>
                </Alert>
                <Button asChild variant="outline" className="w-full">
                  <Link to="/account">
                    <ArrowLeft className="size-4" aria-hidden="true" />
                    Quay lại trang tài khoản
                  </Link>
                </Button>
              </div>
            )}
          </CardContent>
        </Card>
      </div>
    </AppShell>
  )
}
