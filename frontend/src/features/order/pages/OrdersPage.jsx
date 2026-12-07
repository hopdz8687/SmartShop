import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  ArrowRight,
  CheckCircle2,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  Layers,
  Package,
  ReceiptText,
  ShoppingBag,
  Store,
  Truck,
  XCircle,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader } from '@/components/ui/card'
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

const INITIAL_VISIBLE_ITEMS = 2

const ORDER_STATUS_TABS = [
  { key: 'ALL', label: 'Tất cả' },
  { key: 'PENDING', label: 'Chờ xác nhận' },
  { key: 'AWAITING_PICKUP', label: 'Chờ lấy hàng' },
  { key: 'SHIPPED', label: 'Đang giao' },
  { key: 'DELIVERED', label: 'Đã giao' },
  { key: 'CANCELLED', label: 'Đã hủy' },
]

function OrderItemThumb({ src, alt }) {
  const [failedSrc, setFailedSrc] = useState(null)
  const showImage = Boolean(src && failedSrc !== src)

  return (
    <div className="size-16 shrink-0 overflow-hidden rounded-lg border border-border bg-muted/30">
      {showImage ? (
        <img
          src={src}
          alt={alt}
          className="h-full w-full object-cover"
          onError={() => setFailedSrc(src)}
        />
      ) : (
        <div className="flex h-full w-full items-center justify-center text-muted-foreground/50">
          <Package className="size-6" aria-hidden="true" />
        </div>
      )}
    </div>
  )
}

function ShopOrderCard({ sellerOrder, onRequestCancel }) {
  const [itemsExpanded, setItemsExpanded] = useState(false)

  const items = sellerOrder.items || []
  const totalItemQuantity = items.reduce((sum, item) => sum + (item.quantity || 0), 0)
  const hasMoreItems = items.length > INITIAL_VISIBLE_ITEMS
  const visibleItems =
    hasMoreItems && !itemsExpanded ? items.slice(0, INITIAL_VISIBLE_ITEMS) : items

  const storeIdNum = Number(sellerOrder.storeId)
  const storePath =
    Number.isInteger(storeIdNum) && storeIdNum > 0 ? `/stores/${storeIdNum}` : null
  const parentOrderPath = `/orders/${sellerOrder.parentOrderId}`
  const siblingCount = Number(sellerOrder.siblingCount ?? 1)

  return (
    <motion.div
      initial={{ opacity: 0, y: 6 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.18 }}
    >
      <Card className="overflow-hidden border-border/80 shadow-sm transition-shadow hover:shadow-md">
        {/* Card Header: Shop Identity, Shop Order Code, Parent Reference, Status */}
        <CardHeader className="space-y-2.5 border-b border-border/60 bg-muted/20 px-4 py-3.5 sm:px-5">
          <div className="flex flex-wrap items-start justify-between gap-2.5">
            <div className="min-w-0 space-y-1">
              <div className="flex flex-wrap items-center gap-2">
                <span className="flex size-6 shrink-0 items-center justify-center rounded-md bg-primary/10 text-primary">
                  <Store className="size-3.5" aria-hidden="true" />
                </span>
                {storePath ? (
                  <Link
                    to={storePath}
                    className="truncate text-sm font-bold text-foreground transition-colors hover:text-primary hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                  >
                    {sellerOrder.storeName}
                  </Link>
                ) : (
                  <span className="truncate text-sm font-bold text-foreground">
                    {sellerOrder.storeName}
                  </span>
                )}
                <span className="rounded-md border border-border/70 bg-background px-1.5 py-0.5 font-mono text-[11px] font-medium text-muted-foreground">
                  {sellerOrder.sellerOrderCode}
                </span>
              </div>

              <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1 text-xs text-muted-foreground">
                <span className="tabular-nums">
                  Ngày đặt:{' '}
                  {formatDateTime(sellerOrder.createdAt || sellerOrder.parentOrderCreatedAt)}
                </span>
                <span aria-hidden="true" className="text-border">
                  •
                </span>
                <span className="inline-flex flex-wrap items-center gap-1">
                  <span>Đơn đặt hàng:</span>
                  <Link
                    to={parentOrderPath}
                    className="font-mono font-medium text-foreground/90 underline-offset-2 hover:text-primary hover:underline"
                  >
                    {sellerOrder.parentOrderCode}
                  </Link>
                </span>
                {siblingCount > 1 && (
                  <span className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-blue-50 px-2 py-0.5 text-[11px] font-medium text-blue-700">
                    <Layers className="size-3" aria-hidden="true" />
                    Cùng đơn đặt hàng ({siblingCount} shop)
                  </span>
                )}
              </div>
            </div>

            <div className="shrink-0">
              <OrderStatusBadge status={sellerOrder.status} />
            </div>
          </div>
        </CardHeader>

        <CardContent className="space-y-4 px-4 py-4 sm:px-5">
          {/* Products List */}
          <div className="divide-y divide-border/50">
            {visibleItems.map((item) => (
              <div
                key={item.id}
                className="flex items-start gap-3 py-2.5 first:pt-0 last:pb-0"
              >
                <OrderItemThumb src={item.productImage} alt={item.productName} />

                <div className="min-w-0 flex-1 space-y-1">
                  <p className="line-clamp-2 text-sm font-medium text-foreground">
                    {item.productName}
                  </p>
                  {item.variantDescription && (
                    <p className="truncate text-xs text-muted-foreground">
                      Phân loại: {item.variantDescription}
                    </p>
                  )}
                  <div className="flex flex-wrap items-center justify-between gap-2 pt-0.5">
                    <span className="text-xs text-muted-foreground tabular-nums">
                      x{item.quantity}
                      {item.unitPrice !== undefined && item.unitPrice !== null
                        ? ` • ${formatCurrency(item.unitPrice)}`
                        : ''}
                    </span>
                    <span className="text-sm font-semibold text-foreground tabular-nums sm:hidden">
                      {formatCurrency(item.subtotal)}
                    </span>
                  </div>
                </div>

                <div className="hidden shrink-0 text-right sm:block">
                  <p className="text-sm font-semibold text-foreground tabular-nums">
                    {formatCurrency(item.subtotal)}
                  </p>
                </div>
              </div>
            ))}
          </div>

          {hasMoreItems && (
            <button
              type="button"
              onClick={() => setItemsExpanded((prev) => !prev)}
              aria-expanded={itemsExpanded}
              className="inline-flex cursor-pointer items-center gap-1 text-xs font-medium text-primary hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
            >
              {itemsExpanded ? (
                <>
                  Thu gọn sản phẩm <ChevronUp className="size-3.5" aria-hidden="true" />
                </>
              ) : (
                <>
                  Xem thêm {items.length - INITIAL_VISIBLE_ITEMS} sản phẩm{' '}
                  <ChevronDown className="size-3.5" aria-hidden="true" />
                </>
              )}
            </button>
          )}

          {/* Payment & Shipment Summary */}
          <div className="flex flex-wrap items-center gap-2 rounded-xl border border-border/60 bg-muted/20 px-3 py-2.5 text-xs">
            {sellerOrder.payment && (
              <PaymentStatusBadge
                status={sellerOrder.payment.paymentStatus}
                method={sellerOrder.payment.paymentMethod}
              />
            )}

            {sellerOrder.shipment ? (
              <div className="flex flex-wrap items-center gap-2">
                <ShipmentStatusBadge status={sellerOrder.shipment.shipmentStatus} />
                {sellerOrder.shipment.providerName && (
                  <span className="inline-flex items-center gap-1 text-muted-foreground">
                    <Truck className="size-3.5 shrink-0" aria-hidden="true" />
                    {sellerOrder.shipment.providerName}
                  </span>
                )}
                {sellerOrder.shipment.trackingCode && (
                  <TrackingCodeBadge trackingCode={sellerOrder.shipment.trackingCode} />
                )}
              </div>
            ) : (
              <span className="inline-flex items-center gap-1 rounded-full border border-border bg-background px-2.5 py-0.5 text-[11px] font-medium text-muted-foreground">
                <Truck className="size-3 shrink-0" aria-hidden="true" />
                {sellerOrder.status === 'CANCELLED'
                  ? 'Đã hủy trước khi bàn giao ĐVVC'
                  : 'Chưa bàn giao ĐVVC'}
              </span>
            )}
          </div>

          {/* Shop Order Total & Actions */}
          <div className="flex flex-col gap-3 border-t border-border/60 pt-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex flex-wrap items-baseline justify-between gap-2 sm:justify-start">
              <span className="text-xs text-muted-foreground">
                Tổng tiền shop ({totalItemQuantity} sản phẩm):
              </span>
              <span className="text-base font-bold text-primary tabular-nums sm:text-lg">
                {formatCurrency(sellerOrder.totalAmount)}
              </span>
            </div>

            <div className="flex flex-col-reverse gap-2 sm:flex-row sm:items-center">
              {sellerOrder.status === 'PENDING' && (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => onRequestCancel(sellerOrder)}
                  className="w-full cursor-pointer border-red-200 text-red-600 hover:bg-red-50 hover:text-red-700 sm:w-fit"
                >
                  <XCircle className="size-3.5" aria-hidden="true" />
                  Hủy đơn
                </Button>
              )}
              <Button asChild variant="outline" size="sm" className="w-full sm:w-fit">
                <Link to={parentOrderPath}>
                  Xem chi tiết
                  <ArrowRight className="size-3.5" aria-hidden="true" />
                </Link>
              </Button>
            </div>
          </div>
        </CardContent>
      </Card>
    </motion.div>
  )
}

export function OrdersPage() {
  const queryClient = useQueryClient()
  const [statusGroup, setStatusGroup] = useState('ALL')
  const [page, setPage] = useState(0)
  const [cancelTarget, setCancelTarget] = useState(null)
  const [cancelError, setCancelError] = useState(null)
  const [feedback, setFeedback] = useState(null)

  const ordersQuery = useQuery({
    queryKey: ['orders', 'my', 'seller-orders', { page, statusGroup }],
    queryFn: async () => {
      const res = await orderApi.getMySellerOrders({ page, size: 10, statusGroup })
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
  const sellerOrders = pageData?.content || []
  const totalPages = pageData?.totalPages ?? 0
  const statusCounts = pageData?.statusCounts
  const totalAllOrders = statusCounts?.ALL ?? pageData?.totalElements ?? 0

  const handleSelectTab = (nextStatusGroup) => {
    if (nextStatusGroup === statusGroup) return
    setStatusGroup(nextStatusGroup)
    setPage(0)
  }

  return (
    <AppShell>
      <div className="space-y-5 sm:space-y-6">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div className="flex items-start gap-3">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-secondary text-primary">
              <ReceiptText className="size-5" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-xl font-bold tracking-tight text-foreground sm:text-2xl">
                Đơn mua của tôi
              </h1>
              <p className="mt-0.5 text-sm text-muted-foreground">
                Theo dõi từng đơn hàng theo cửa hàng, tiến trình vận chuyển và thanh toán COD / VNPay.
              </p>
            </div>
          </div>
          {pageData && (
            <span className="inline-flex w-fit items-center rounded-full border border-border bg-muted/40 px-3 py-1 text-xs font-semibold text-foreground tabular-nums">
              Tổng cộng {totalAllOrders} đơn shop
            </span>
          )}
        </div>

        {/* Status Filter Tabs (Shopee-style horizontal bar) */}
        <div className="rounded-xl border border-border/80 bg-card shadow-xs">
          <nav
            aria-label="Lọc đơn hàng theo trạng thái"
            className="flex flex-nowrap items-center overflow-x-auto px-2 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
          >
            {ORDER_STATUS_TABS.map((tab) => {
              const isActive = statusGroup === tab.key
              const count = statusCounts?.[tab.key]
              return (
                <button
                  key={tab.key}
                  type="button"
                  onClick={() => handleSelectTab(tab.key)}
                  aria-current={isActive ? 'page' : undefined}
                  className={`relative inline-flex shrink-0 cursor-pointer items-center gap-1.5 border-b-2 px-3.5 py-3 text-sm whitespace-nowrap transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring ${
                    isActive
                      ? 'border-primary font-semibold text-primary'
                      : 'border-transparent font-medium text-muted-foreground hover:text-foreground'
                  }`}
                >
                  <span>{tab.label}</span>
                  {typeof count === 'number' && (
                    <span
                      className={`inline-flex min-w-5 items-center justify-center rounded-full px-1.5 py-0.5 text-[11px] font-semibold tabular-nums ${
                        isActive
                          ? 'bg-primary/10 text-primary'
                          : 'bg-muted text-muted-foreground'
                      }`}
                    >
                      {count}
                    </span>
                  )}
                </button>
              )
            })}
          </nav>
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
                  <div className="flex items-center justify-between gap-2">
                    <Skeleton className="h-5 w-48" />
                    <Skeleton className="h-5 w-24 rounded-full" />
                  </div>
                </CardHeader>
                <CardContent className="space-y-3 pt-4">
                  <div className="flex items-center gap-3">
                    <Skeleton className="size-16 shrink-0 rounded-lg" />
                    <div className="flex-1 space-y-2">
                      <Skeleton className="h-4 w-3/4" />
                      <Skeleton className="h-3.5 w-1/3" />
                    </div>
                  </div>
                  <div className="flex items-center justify-between pt-2">
                    <Skeleton className="h-6 w-36" />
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
        ) : sellerOrders.length === 0 ? (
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
                    {statusGroup === 'ALL'
                      ? 'Bạn chưa có đơn hàng nào'
                      : 'Chưa có đơn hàng ở trạng thái này'}
                  </h2>
                  <p className="text-sm text-muted-foreground">
                    {statusGroup === 'ALL'
                      ? 'Khi bạn đặt hàng thành công, toàn bộ thông tin đơn hàng theo từng cửa hàng sẽ hiển thị tại đây.'
                      : 'Hãy chuyển sang tab khác hoặc xem tất cả đơn hàng của bạn.'}
                  </p>
                </div>
                {statusGroup === 'ALL' ? (
                  <Button asChild className="mt-1">
                    <Link to="/products">
                      <ShoppingBag className="size-4" aria-hidden="true" />
                      Khám phá sản phẩm
                    </Link>
                  </Button>
                ) : (
                  <Button
                    type="button"
                    variant="outline"
                    onClick={() => handleSelectTab('ALL')}
                    className="mt-1 cursor-pointer"
                  >
                    Xem tất cả đơn hàng
                  </Button>
                )}
              </CardContent>
            </Card>
          </motion.div>
        ) : (
          <div className="space-y-4">
            {sellerOrders.map((sellerOrder) => (
              <ShopOrderCard
                key={sellerOrder.id}
                sellerOrder={sellerOrder}
                onRequestCancel={(so) => {
                  setCancelError(null)
                  setCancelTarget({
                    id: so.id,
                    label: `${so.sellerOrderCode} (${so.storeName})`,
                  })
                }}
              />
            ))}

            {totalPages > 1 && (
              <div className="flex items-center justify-between border-t border-border/60 pt-4">
                <span className="text-xs text-muted-foreground tabular-nums">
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
