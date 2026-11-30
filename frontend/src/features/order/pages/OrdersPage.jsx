import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  ArrowRight,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Package,
  ReceiptText,
  ShoppingBag,
  Store,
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
import { orderApi } from '@/features/order/api/orderApi'
import { CancelOrderDialog } from '@/features/order/components/CancelOrderDialog'
import {
  OrderStatusBadge,
  PaymentStatusBadge,
  ShipmentStatusBadge,
} from '@/features/order/components/OrderStatusBadge'
import { TrackingCodeBadge } from '@/features/order/components/TrackingCodeBadge'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

export function OrdersPage() {
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [cancelTarget, setCancelTarget] = useState(null)
  const [cancelError, setCancelError] = useState(null)
  const [feedback, setFeedback] = useState(null)

  const ordersQuery = useQuery({
    queryKey: ['orders', 'my', page],
    queryFn: async () => {
      const res = await orderApi.getMyOrders({ page, size: 10 })
      return res.data
    },
  })

  const cancelMutation = useMutation({
    mutationFn: ({ sellerOrderId, payload }) =>
      orderApi.cancelSellerOrderByCustomer(sellerOrderId, payload),
    onMutate: () => {
      setCancelError(null)
      setFeedback(null)
    },
    onSuccess: (_res, vars) => {
      setCancelTarget(null)
      setFeedback({
        type: 'success',
        message: `Đã hủy đơn ${vars.label} thành công.`,
      })
      queryClient.invalidateQueries({ queryKey: ['orders', 'my'] })
      queryClient.invalidateQueries({ queryKey: ['orders', 'detail'] })
      queryClient.invalidateQueries({ queryKey: ['public', 'products'] })
    },
    onError: (err) => {
      setCancelError(err?.message || 'Không thể hủy đơn hàng này.')
    },
  })

  const pageData = ordersQuery.data
  const orders = pageData?.content || []
  const totalPages = pageData?.totalPages ?? 0

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div className="flex items-start gap-3">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-secondary text-primary">
              <ReceiptText className="size-5" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-2xl font-bold tracking-tight text-foreground">
                Đơn mua của tôi
              </h1>
              <p className="mt-0.5 text-sm text-muted-foreground">
                Theo dõi lịch sử đặt hàng, tiến trình vận chuyển theo từng cửa hàng và thanh toán COD / VNPay.
              </p>
            </div>
          </div>
          {pageData && (
            <span className="inline-flex w-fit items-center rounded-full border border-border bg-muted/40 px-3 py-1 text-xs font-semibold text-foreground tabular-nums">
              Tổng cộng {pageData.totalElements} đơn hàng
            </span>
          )}
        </div>

        <AnimatePresence>
          {feedback && (
            <motion.div
              initial={{ opacity: 0, y: -6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.18 }}
            >
              <Alert className="border-green-200 bg-green-50 text-green-800">
                <CheckCircle2 className="size-4" aria-hidden="true" />
                <AlertTitle>Thành công</AlertTitle>
                <AlertDescription className="text-green-800/90">
                  {feedback.message}
                </AlertDescription>
              </Alert>
            </motion.div>
          )}
        </AnimatePresence>

        {ordersQuery.isLoading ? (
          <div className="space-y-4" aria-busy="true" aria-label="Đang tải đơn hàng">
            {[1, 2, 3].map((idx) => (
              <Card key={idx} className="border-border/80 shadow-sm">
                <CardHeader className="border-b border-border/60 pb-3">
                  <div className="flex items-center justify-between">
                    <Skeleton className="h-5 w-40" />
                    <Skeleton className="h-5 w-24 rounded-full" />
                  </div>
                </CardHeader>
                <CardContent className="space-y-3 pt-4">
                  <Skeleton className="h-4 w-2/3" />
                  <div className="flex items-center justify-between pt-1">
                    <Skeleton className="h-6 w-32" />
                    <Skeleton className="h-8 w-28 rounded-lg" />
                  </div>
                </CardContent>
              </Card>
            ))}
          </div>
        ) : ordersQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải lịch sử đơn hàng</AlertTitle>
            <AlertDescription>
              {ordersQuery.error?.message || 'Vui lòng thử lại sau.'}
            </AlertDescription>
          </Alert>
        ) : orders.length === 0 ? (
          <motion.div
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.2 }}
          >
            <Card className="border-border/80 shadow-sm">
              <CardContent className="flex flex-col items-center justify-center gap-4 py-16 text-center">
                <span className="flex size-16 items-center justify-center rounded-full bg-secondary text-primary">
                  <ReceiptText className="size-8" aria-hidden="true" />
                </span>
                <div className="max-w-sm space-y-1">
                  <h2 className="text-lg font-semibold text-foreground">
                    Bạn chưa có đơn hàng nào
                  </h2>
                  <p className="text-sm text-muted-foreground">
                    Khi bạn đặt hàng thành công, toàn bộ thông tin đơn hàng sẽ hiển thị tại đây.
                  </p>
                </div>
                <Button asChild className="mt-1">
                  <Link to="/products">
                    <ShoppingBag className="size-4" aria-hidden="true" />
                    Khám phá sản phẩm
                  </Link>
                </Button>
              </CardContent>
            </Card>
          </motion.div>
        ) : (
          <div className="space-y-4">
            {orders.map((order) => {
              const sellerOrders = order.sellerOrders || []
              const totalItemsCount = sellerOrders.reduce(
                (sum, so) =>
                  sum +
                  (so.items || []).reduce((itemSum, item) => itemSum + item.quantity, 0),
                0,
              )

              return (
                <motion.div
                  key={order.id}
                  initial={{ opacity: 0, y: 6 }}
                  animate={{ opacity: 1, y: 0 }}
                  transition={{ duration: 0.18 }}
                >
                  <Card className="border-border/80 shadow-sm transition-shadow hover:shadow-md">
                    <CardHeader className="flex flex-col gap-2 border-b border-border/60 bg-muted/20 py-3.5 sm:flex-row sm:items-center sm:justify-between">
                      <div>
                        <CardTitle className="flex flex-wrap items-center gap-2 text-base">
                          <span className="font-mono">{order.orderCode}</span>
                          <OrderStatusBadge status={order.orderStatus} />
                        </CardTitle>
                        <CardDescription className="mt-0.5 text-xs">
                          Ngày đặt: {formatDateTime(order.createdAt)} • {totalItemsCount}{' '}
                          sản phẩm
                        </CardDescription>
                      </div>

                      <div className="text-left sm:text-right">
                        <p className="text-xs text-muted-foreground">Tổng thanh toán</p>
                        <p className="text-lg font-bold text-primary tabular-nums">
                          {formatCurrency(order.totalAmount)}
                        </p>
                      </div>
                    </CardHeader>

                    <CardContent className="space-y-4 pt-4">
                      <div className="space-y-2">
                        {sellerOrders.map((so) => (
                          <div
                            key={so.id}
                            className="flex flex-col gap-2.5 rounded-xl border border-border/70 bg-muted/20 px-3.5 py-3 sm:flex-row sm:items-center sm:justify-between"
                          >
                            <div className="min-w-0 space-y-1.5">
                              <div className="flex flex-wrap items-center gap-2 text-xs">
                                <Store className="size-3.5 shrink-0 text-primary" aria-hidden="true" />
                                <span className="font-semibold text-foreground">
                                  {so.storeName}
                                </span>
                                <span className="font-mono text-muted-foreground">
                                  ({so.sellerOrderCode})
                                </span>
                                <OrderStatusBadge status={so.status} />
                                {so.payment && (
                                  <PaymentStatusBadge
                                    status={so.payment.paymentStatus}
                                    method={so.payment.paymentMethod}
                                  />
                                )}
                              </div>

                              <div className="flex flex-wrap items-center gap-2 text-xs">
                                {so.shipment ? (
                                  <>
                                    <ShipmentStatusBadge status={so.shipment.shipmentStatus} />
                                    {so.shipment.providerName ? (
                                      <span className="text-muted-foreground">
                                        {so.shipment.providerName}
                                      </span>
                                    ) : null}
                                    {so.shipment.trackingCode ? (
                                      <TrackingCodeBadge trackingCode={so.shipment.trackingCode} />
                                    ) : null}
                                  </>
                                ) : so.status !== 'CANCELLED' ? (
                                  <span className="inline-flex items-center rounded-full border border-border bg-background px-2 py-0.5 text-[11px] font-medium text-muted-foreground">
                                    Chưa bàn giao ĐVVC
                                  </span>
                                ) : null}
                              </div>
                            </div>

                            <div className="flex items-center justify-between gap-3 sm:justify-end">
                              <span className="text-sm font-bold text-foreground tabular-nums">
                                {formatCurrency(so.totalAmount)}
                              </span>
                              {so.status === 'PENDING' && (
                                <Button
                                  type="button"
                                  variant="outline"
                                  size="sm"
                                  onClick={() => {
                                    setCancelError(null)
                                    setCancelTarget({
                                      id: so.id,
                                      label: `${so.sellerOrderCode} (${so.storeName})`,
                                    })
                                  }}
                                  className="h-7 cursor-pointer border-red-200 px-2.5 text-xs text-red-600 hover:bg-red-50 hover:text-red-700"
                                >
                                  <XCircle className="size-3.5" aria-hidden="true" />
                                  Hủy đơn
                                </Button>
                              )}
                            </div>
                          </div>
                        ))}
                      </div>

                      <div className="flex flex-col gap-3 border-t border-border/50 pt-3 sm:flex-row sm:items-center sm:justify-between">
                        <p className="flex items-center gap-1.5 text-xs text-muted-foreground min-w-0">
                          <Package className="size-3.5 shrink-0" aria-hidden="true" />
                          <span className="truncate">
                            Giao tới: {order.recipientName} ({order.recipientPhone}) —{' '}
                            {order.shippingProvince}
                          </span>
                        </p>

                        <Button asChild variant="outline" size="sm" className="w-full shrink-0 sm:w-fit">
                          <Link to={`/orders/${order.id}`}>
                            Xem chi tiết
                            <ArrowRight className="size-3.5" aria-hidden="true" />
                          </Link>
                        </Button>
                      </div>
                    </CardContent>
                  </Card>
                </motion.div>
              )
            })}

            {totalPages > 1 && (
              <div className="flex items-center justify-between border-t border-border/60 pt-4">
                <span className="text-xs text-muted-foreground">
                  Trang {page + 1} / {totalPages}
                </span>
                <div className="flex gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={page === 0}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    className="cursor-pointer"
                  >
                    <ChevronLeft className="size-4" aria-hidden="true" />
                    Trước
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={page + 1 >= totalPages}
                    onClick={() => setPage((p) => p + 1)}
                    className="cursor-pointer"
                  >
                    Sau
                    <ChevronRight className="size-4" aria-hidden="true" />
                  </Button>
                </div>
              </div>
            )}
          </div>
        )}
      </div>

      <CancelOrderDialog
        open={Boolean(cancelTarget)}
        onClose={() => {
          if (!cancelMutation.isPending) {
            setCancelTarget(null)
            setCancelError(null)
          }
        }}
        onConfirm={(payload) => {
          if (!cancelTarget) return
          cancelMutation.mutate({
            sellerOrderId: cancelTarget.id,
            label: cancelTarget.label,
            payload,
          })
        }}
        isPending={cancelMutation.isPending}
        error={cancelError}
        actor="CUSTOMER"
        targetLabel={cancelTarget?.label || ''}
      />
    </AppShell>
  )
}
