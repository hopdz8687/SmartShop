import { useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { motion, useReducedMotion } from 'framer-motion'
import {
  AlertCircle,
  AlertTriangle,
  ArrowRight,
  CheckCircle2,
  Clock,
  Loader2,
  RefreshCw,
  RotateCcw,
  ShieldCheck,
  XCircle,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import {
  useRetryVnPayPaymentMutation,
  useVnPayReturnVerifyQuery,
} from '@/features/payment/hooks/useVnPay'
import { mapVnPayErrorMessage } from '@/features/payment/utils/vnpayFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

export function VnPayReturnPage() {
  const shouldReduceMotion = useReducedMotion()
  const [searchParams] = useSearchParams()
  const [retryError, setRetryError] = useState('')

  const queryParams = useMemo(
    () => Object.fromEntries(searchParams.entries()),
    [searchParams],
  )
  const hasRequiredParams = Boolean(queryParams.vnp_TxnRef && queryParams.vnp_SecureHash)

  const verifyQuery = useVnPayReturnVerifyQuery(queryParams, {
    enabled: hasRequiredParams,
  })
  const retryMutation = useRetryVnPayPaymentMutation()

  const handleRetryPayment = async () => {
    const orderId = verifyQuery.data?.orderId
    if (!orderId || retryMutation.isPending) return
    setRetryError('')
    try {
      const result = await retryMutation.mutateAsync(orderId)
      if (result?.paymentUrl) {
        window.location.assign(result.paymentUrl)
      } else {
        setRetryError('Không nhận được liên kết thanh toán từ máy chủ.')
      }
    } catch (err) {
      setRetryError(mapVnPayErrorMessage(err))
    }
  }

  const data = verifyQuery.data

  const renderStatusBanner = () => {
    if (!data) return null

    if (data.paymentConfirmed || data.transactionStatus === 'SUCCEEDED') {
      return (
        <Card className="border-emerald-200 bg-emerald-50/50 shadow-xs">
          <CardContent className="flex flex-col items-center gap-3 py-8 text-center">
            <span className="flex size-14 items-center justify-center rounded-full bg-emerald-100 text-emerald-700">
              <CheckCircle2 className="size-8" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-xl font-bold text-foreground">
                Thanh toán VNPay đã được xác nhận
              </h1>
              <p className="mt-1 text-sm text-muted-foreground">
                Hệ thống đã ghi nhận xác nhận IPN hợp lệ từ VNPay cho đơn hàng{' '}
                <strong className="font-mono text-foreground">{data.orderCode}</strong>.
              </p>
            </div>
          </CardContent>
        </Card>
      )
    }

    if (data.pendingConfirmation || data.transactionStatus === 'PENDING') {
      return (
        <Card className="border-blue-200 bg-blue-50/50 shadow-xs">
          <CardContent className="flex flex-col items-center gap-3 py-8 text-center">
            <span className="flex size-14 items-center justify-center rounded-full bg-blue-100 text-blue-700">
              <Clock className="size-8" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-xl font-bold text-foreground">
                Đang chờ xác nhận thanh toán từ VNPay
              </h1>
              <p className="mt-1 max-w-lg text-sm text-muted-foreground">
                Giao dịch đang chờ thông báo IPN chính thức từ VNPay. Trang kết quả trả về chỉ mang
                tính tham chiếu và không tự đánh dấu đơn hàng đã thanh toán.
              </p>
            </div>
            <div className="mt-2 flex flex-wrap justify-center gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => verifyQuery.refetch()}
                disabled={verifyQuery.isFetching}
                className="cursor-pointer bg-background"
              >
                <RefreshCw
                  className={`mr-1.5 size-4 ${verifyQuery.isFetching ? 'animate-spin' : ''}`}
                  aria-hidden="true"
                />
                Kiểm tra lại trạng thái
              </Button>
            </div>
          </CardContent>
        </Card>
      )
    }

    if (data.transactionStatus === 'RECONCILIATION_REQUIRED') {
      return (
        <Card className="border-amber-200 bg-amber-50/50 shadow-xs">
          <CardContent className="flex flex-col items-center gap-3 py-8 text-center">
            <span className="flex size-14 items-center justify-center rounded-full bg-amber-100 text-amber-800">
              <AlertTriangle className="size-8" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-xl font-bold text-foreground">
                Giao dịch đang chờ Admin đối soát
              </h1>
              <p className="mt-1 max-w-lg text-sm text-muted-foreground">
                Giao dịch VNPay cần được quản trị viên kiểm tra thủ công trước khi cập nhật trạng
                thái thanh toán. Vui lòng theo dõi thêm trong chi tiết đơn hàng.
              </p>
            </div>
          </CardContent>
        </Card>
      )
    }

    if (data.transactionStatus === 'RECONCILED') {
      return (
        <Card className="border-border bg-muted/40 shadow-xs">
          <CardContent className="flex flex-col items-center gap-3 py-8 text-center">
            <span className="flex size-14 items-center justify-center rounded-full bg-secondary text-primary">
              <ShieldCheck className="size-8" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-xl font-bold text-foreground">Giao dịch đã được đối soát</h1>
              <p className="mt-1 max-w-lg text-sm text-muted-foreground">
                Vui lòng xem trạng thái thanh toán cập nhật mới nhất trong chi tiết đơn hàng của
                bạn.
              </p>
            </div>
          </CardContent>
        </Card>
      )
    }

    // FAILED / EXPIRED / CANCELLED
    return (
      <Card className="border-red-200 bg-red-50/40 shadow-xs">
        <CardContent className="flex flex-col items-center gap-3 py-8 text-center">
          <span className="flex size-14 items-center justify-center rounded-full bg-red-100 text-red-700">
            <XCircle className="size-8" aria-hidden="true" />
          </span>
          <div>
            <h1 className="text-xl font-bold text-foreground">
              {data.transactionStatus === 'EXPIRED'
                ? 'Giao dịch VNPay đã hết hạn'
                : data.transactionStatus === 'CANCELLED'
                  ? 'Giao dịch VNPay đã bị hủy'
                  : 'Thanh toán VNPay không thành công'}
            </h1>
            <p className="mt-1 max-w-lg text-sm text-muted-foreground">
              Đơn hàng của bạn chưa được ghi nhận thanh toán. Nếu vẫn trong thời hạn thanh toán,
              bạn có thể tạo giao dịch mới để thanh toán lại.
            </p>
          </div>
          <Button
            type="button"
            onClick={handleRetryPayment}
            disabled={retryMutation.isPending}
            className="mt-2 cursor-pointer"
          >
            {retryMutation.isPending ? (
              <Loader2 className="mr-2 size-4 animate-spin" aria-hidden="true" />
            ) : (
              <RotateCcw className="mr-2 size-4" aria-hidden="true" />
            )}
            Thanh toán lại qua VNPay
          </Button>
        </CardContent>
      </Card>
    )
  }

  return (
    <AppShell>
      <motion.div
        initial={shouldReduceMotion ? false : { opacity: 0, y: 6 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: shouldReduceMotion ? 0 : 0.2 }}
        className="mx-auto max-w-2xl space-y-6"
      >
        {!hasRequiredParams ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Thiếu thông tin xác minh VNPay</AlertTitle>
            <AlertDescription className="mt-1 space-y-3">
              <p>Liên kết trả về từ VNPay không chứa đủ tham số xác thực hợp lệ.</p>
              <Button asChild variant="outline" size="sm" className="bg-background">
                <Link to="/orders">Về danh sách đơn hàng</Link>
              </Button>
            </AlertDescription>
          </Alert>
        ) : verifyQuery.isLoading ? (
          <Card className="border-border shadow-xs">
            <CardContent className="space-y-4 p-8">
              <Skeleton className="mx-auto size-14 rounded-full" />
              <Skeleton className="mx-auto h-6 w-64" />
              <Skeleton className="mx-auto h-4 w-80" />
              <div className="space-y-2 pt-4">
                <Skeleton className="h-10 w-full" />
                <Skeleton className="h-10 w-full" />
              </div>
            </CardContent>
          </Card>
        ) : verifyQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể xác minh kết quả thanh toán VNPay</AlertTitle>
            <AlertDescription className="mt-1 space-y-3">
              <p>{mapVnPayErrorMessage(verifyQuery.error)}</p>
              <div className="flex flex-wrap gap-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => verifyQuery.refetch()}
                  className="cursor-pointer bg-background"
                >
                  Thử lại
                </Button>
                <Button asChild variant="outline" size="sm" className="bg-background">
                  <Link to="/orders">Đơn mua của tôi</Link>
                </Button>
              </div>
            </AlertDescription>
          </Alert>
        ) : (
          <>
            {renderStatusBanner()}

            {retryError && (
              <Alert variant="destructive">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Không thể khởi tạo thanh toán lại</AlertTitle>
                <AlertDescription>{retryError}</AlertDescription>
              </Alert>
            )}

            {data && (
              <Card className="border-border shadow-xs">
                <CardHeader className="border-b border-border/70 pb-3">
                  <CardTitle className="text-base">Chi tiết xác minh giao dịch</CardTitle>
                  <CardDescription>
                    Dữ liệu được đối chiếu trực tiếp từ cơ sở dữ liệu SmartShop.
                  </CardDescription>
                </CardHeader>
                <CardContent className="pt-3">
                  <dl className="divide-y divide-border/60 text-sm">
                    <div className="flex justify-between gap-4 py-2.5">
                      <dt className="text-muted-foreground">Mã giao dịch (txnRef)</dt>
                      <dd className="font-mono font-semibold text-foreground">{data.txnRef}</dd>
                    </div>
                    <div className="flex justify-between gap-4 py-2.5">
                      <dt className="text-muted-foreground">Đơn hàng</dt>
                      <dd className="font-mono font-medium text-foreground">
                        {data.orderCode} (#{data.orderId})
                      </dd>
                    </div>
                    <div className="flex justify-between gap-4 py-2.5">
                      <dt className="text-muted-foreground">Số tiền</dt>
                      <dd className="font-bold text-primary tabular-nums">
                        {formatCurrency(data.amount)}
                      </dd>
                    </div>
                    <div className="flex justify-between gap-4 py-2.5">
                      <dt className="text-muted-foreground">Trạng thái giao dịch</dt>
                      <dd className="font-semibold text-foreground">{data.transactionStatus}</dd>
                    </div>
                    {data.gatewayResponseCode && (
                      <div className="flex justify-between gap-4 py-2.5">
                        <dt className="text-muted-foreground">Mã phản hồi VNPay (DB)</dt>
                        <dd className="font-mono text-foreground">{data.gatewayResponseCode}</dd>
                      </div>
                    )}
                    {data.paidAt && (
                      <div className="flex justify-between gap-4 py-2.5">
                        <dt className="text-muted-foreground">Thời điểm xác nhận PAID</dt>
                        <dd className="text-foreground">{formatDateTime(data.paidAt)}</dd>
                      </div>
                    )}
                    <div className="flex justify-between gap-4 py-2.5">
                      <dt className="text-muted-foreground">Hạn giao dịch</dt>
                      <dd className="text-foreground">{formatDateTime(data.expiresAt)}</dd>
                    </div>
                  </dl>

                  <div className="mt-5 flex flex-wrap items-center justify-end gap-3 border-t border-border pt-4">
                    <Button asChild variant="outline">
                      <Link to="/orders">Đơn mua của tôi</Link>
                    </Button>
                    <Button asChild>
                      <Link to={`/orders/${data.orderId}`}>
                        Xem chi tiết đơn hàng
                        <ArrowRight className="ml-1.5 size-4" aria-hidden="true" />
                      </Link>
                    </Button>
                  </div>
                </CardContent>
              </Card>
            )}
          </>
        )}
      </motion.div>
    </AppShell>
  )
}
