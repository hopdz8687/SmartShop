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

function mapVerifyError(error) {
  switch (error?.errorCode) {
    case 'EMAIL_VERIFICATION_FORBIDDEN':
      return 'Liên kết xác minh này không thuộc về tài khoản đang đăng nhập.'
    case 'INVALID_OR_EXPIRED_EMAIL_VERIFICATION_TOKEN':
      return 'Liên kết xác minh email không hợp lệ, đã hết hạn hoặc đã được sử dụng.'
    default:
      return error?.message || 'Không thể xác minh email. Vui lòng quay lại trang tài khoản để gửi liên kết mới.'
  }
}

export function VerifyEmailPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const { updateCurrentUser } = useAuth()

  const [verifyToken] = useState(() => searchParams.get('token')?.trim() || '')
  const [status, setStatus] = useState(() =>
    searchParams.get('token')?.trim() ? 'verifying' : 'missing',
  )
  const [errorMessage, setErrorMessage] = useState('')
  const submittedRef = useRef(false)
  const updateCurrentUserRef = useRef(updateCurrentUser)

  useEffect(() => {
    updateCurrentUserRef.current = updateCurrentUser
  }, [updateCurrentUser])

  useEffect(() => {
    if (searchParams.has('token')) {
      navigate('/verify-email', { replace: true })
    }
  }, [searchParams, navigate])

  useEffect(() => {
    if (!verifyToken || submittedRef.current) return
    submittedRef.current = true

    authApi
      .confirmEmailVerification(verifyToken)
      .then((res) => {
        if (res?.data) {
          updateCurrentUserRef.current?.(res.data)
        }
        setStatus('success')
      })
      .catch((error) => {
        setErrorMessage(mapVerifyError(error))
        setStatus('error')
      })
  }, [verifyToken])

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
                <CardTitle className="text-xl">Xác minh địa chỉ email</CardTitle>
                <CardDescription>
                  Xác thực quyền sở hữu địa chỉ email cho tài khoản SmartShop
                </CardDescription>
              </div>
            </div>
          </CardHeader>

          <CardContent className="space-y-5 pt-6">
            {status === 'verifying' ? (
              <div className="flex flex-col items-center gap-3 py-6 text-center text-sm text-muted-foreground">
                <Loader2 className="size-7 animate-spin text-primary" aria-hidden="true" />
                <p>Đang xác minh email của bạn...</p>
              </div>
            ) : status === 'success' ? (
              <div className="space-y-5">
                <Alert className="border-emerald-200 bg-emerald-50/80 text-emerald-900">
                  <CheckCircle2 className="size-4 text-emerald-600" aria-hidden="true" />
                  <AlertDescription>
                    Email của bạn đã được xác minh thành công!
                  </AlertDescription>
                </Alert>
                <Button asChild className="w-full">
                  <Link to="/account">
                    <ArrowLeft className="size-4" aria-hidden="true" />
                    Quay về trang tài khoản
                  </Link>
                </Button>
              </div>
            ) : (
              <div className="space-y-5">
                <Alert variant="destructive">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription>
                    {status === 'missing'
                      ? 'Liên kết xác minh email thiếu mã xác thực hoặc không hợp lệ.'
                      : errorMessage}
                  </AlertDescription>
                </Alert>
                <p className="text-xs text-muted-foreground">
                  Bạn có thể quay lại trang tài khoản để yêu cầu gửi lại email xác minh mới.
                </p>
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
