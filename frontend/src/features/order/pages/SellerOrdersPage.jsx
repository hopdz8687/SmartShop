import { useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  Check,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  ClipboardList,
  Loader2,
  MapPin,
  Package,
  PackageCheck,
  PackageOpen,
  RefreshCw,
  RotateCcw,
  Search,
  User as UserIcon,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { orderApi } from '@/features/order/api/orderApi'
import { CancelOrderDialog } from '@/features/order/components/CancelOrderDialog'
import { PaymentStatusBadge } from '@/features/order/components/OrderStatusBadge'

const SELLER_ORDER_TABS = [
  { key: 'ALL', label: 'Tất cả' },
  { key: 'PENDING', label: 'Chờ xác nhận' },
  { key: 'CONFIRMED', label: 'Đã xác nhận' },
  { key: 'PROCESSING', label: 'Đang chuẩn bị' },
  { key: 'SHIPPED', label: 'Đang giao' },
  { key: 'DELIVERED', label: 'Hoàn thành' },
  { key: 'CANCELLED', label: 'Đã hủy' },
]

const SELLER_STATUS_TEXT_MAP = {
  PENDING: { label: 'Chờ xác nhận', textClass: 'text-amber-600' },
  CONFIRMED: { label: 'Đã xác nhận', textClass: 'text-blue-600' },
  PROCESSING: { label: 'Đang xử lý', textClass: 'text-blue-600' },
  PARTIALLY_SHIPPED: { label: 'Giao một phần', textClass: 'text-blue-600' },
  SHIPPED: { label: 'Đang giao hàng', textClass: 'text-blue-600' },
  DELIVERED: { label: 'Hoàn thành', textClass: 'text-emerald-600' },
  CANCELLED: { label: 'Đã hủy', textClass: 'text-rose-600' },
}

function formatShortOrderDate(isoString) {
  if (!isoString) return ''
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return ''
  return date.toLocaleDateString('vi-VN', {
    day: 'numeric',
    month: 'numeric',
    year: '2-digit',
  })
}

function SellerOrderItemThumb({ src, alt }) {
  const [failedSrc, setFailedSrc] = useState(null)
  const showImage = Boolean(src && failedSrc !== src)

  return (
    <div className="h-16 w-16 shrink-0 overflow-hidden rounded-lg border border-slate-100 bg-slate-50 sm:h-[72px] sm:w-[72px]">
      {showImage ? (
        <img
          src={src}
          alt={alt}
          className="h-full w-full object-cover"
          onError={() => setFailedSrc(src)}
        />
      ) : (
        <div className="flex h-full w-full items-center justify-center text-slate-300">
          <Package className="size-6" aria-hidden="true" />
        </div>
      )}
    </div>
  )
}

function SellerOrderCard({
  order,
  isBusy,
  onConfirm,
  onStartProcessing,
  onRequestCancel,
}) {
  const navigate = useNavigate()
  const items = Array.isArray(order.items) ? order.items : []
  const totalQty = items.reduce((sum, i) => sum + (i.quantity || 0), 0)
  const firstItem = items[0] || null
  const otherItemCount = Math.max(0, items.length - 1)
  const detailPath = `/seller/orders/${order.id}`

  const isRefunded = order.payment?.paymentStatus === 'REFUNDED'
  const statusMeta = isRefunded
    ? { label: 'Đã hoàn tiền', textClass: 'text-rose-600' }
    : SELLER_STATUS_TEXT_MAP[order.status] || {
        label: order.status || 'Đang xử lý',
        textClass: 'text-slate-600',
      }

  const shortDate = formatShortOrderDate(order.createdAt)
  const paymentMethodLabel = order.payment?.paymentMethod || 'COD'
  const shippingFullAddress = [
    order.shippingAddress,
    order.shippingWard,
    order.shippingDistrict,
    order.shippingProvince,
  ]
    .filter(Boolean)
    .join(', ')

  return (
    <article className="overflow-hidden border-y border-slate-200/80 bg-white md:rounded-2xl md:border md:border-slate-200 md:shadow-xs">
      {/* Tầng 1: Header card có đường phân cách và nền nhẹ */}
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 bg-slate-50/60 px-3.5 py-3 md:px-5">
        <div className="flex min-w-0 flex-wrap items-center gap-2">
          <span className="font-mono text-sm font-semibold text-slate-900 break-all">
            {order.sellerOrderCode}
          </span>
          {order.orderCode ? (
            <span className="text-xs text-slate-500">
              · Đơn tổng <span className="font-mono text-slate-700">{order.orderCode}</span>
            </span>
          ) : null}
          {order.payment ? <PaymentStatusBadge status={order.payment.paymentStatus} /> : null}
        </div>

        <span className={`shrink-0 text-xs font-semibold sm:text-sm ${statusMeta.textClass}`}>
          {statusMeta.label}
        </span>
      </div>

      {/* Tầng 2: Khu vực sản phẩm (chỉ hiển thị sản phẩm đầu tiên) */}
      {firstItem ? (
        <div>
          <div
            onClick={() => navigate(detailPath)}
            className="cursor-pointer px-3.5 md:px-5"
          >
            <div className="flex items-start gap-3 py-3">
              <SellerOrderItemThumb
                src={firstItem.productImage}
                alt={firstItem.productName || 'Sản phẩm'}
              />

              <div className="min-w-0 flex-1">
                <h3 className="line-clamp-1 text-sm font-medium text-slate-900">
                  {firstItem.productName || 'Sản phẩm'}
                </h3>

                <div className="mt-1 flex items-center justify-between gap-2 text-xs text-slate-500">
                  <span className="truncate">
                    {firstItem.variantDescription
                      ? `Phân loại: ${firstItem.variantDescription}`
                      : 'Mặc định'}
                  </span>
                  <span className="shrink-0 font-medium text-slate-600 tabular-nums">
                    x{firstItem.quantity ?? 0}
                  </span>
                </div>

                <div className="mt-2 flex items-center justify-end gap-2">
                  {firstItem.quantity > 1 && firstItem.unitPrice != null && (
                    <span className="text-[11px] text-slate-400 tabular-nums">
                      {formatCurrency(firstItem.unitPrice)} / sp
                    </span>
                  )}
                  <span className="text-sm font-semibold text-slate-900 tabular-nums">
                    {formatCurrency(firstItem.subtotal ?? firstItem.unitPrice ?? 0)}
                  </span>
                </div>
              </div>
            </div>
          </div>

          {otherItemCount > 0 && (
            <div className="border-t border-slate-100 px-3.5 py-2 text-center text-xs font-medium text-slate-500 md:px-5">
              Và {otherItemCount} sản phẩm khác
            </div>
          )}
        </div>
      ) : null}

      {/* Tầng 3: Footer người nhận, ngày đặt, thanh toán, tổng tiền & thao tác */}
      <div className="border-t border-slate-100 bg-white px-3.5 py-3 md:px-5">
        <div className="mb-2.5 space-y-1 text-xs text-slate-500">
          <p className="flex flex-wrap items-center gap-1.5 font-medium text-slate-700">
            <UserIcon className="h-3.5 w-3.5 shrink-0 text-slate-400" aria-hidden="true" />
            <span>{order.recipientName || '—'}</span>
            {order.recipientPhone ? (
              <>
                <span className="text-slate-300" aria-hidden="true">
                  ·
                </span>
                <span className="tabular-nums">{order.recipientPhone}</span>
              </>
            ) : null}
          </p>
          {shippingFullAddress ? (
            <p className="flex items-start gap-1.5 text-slate-500">
              <MapPin className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" aria-hidden="true" />
              <span className="line-clamp-1 break-words">{shippingFullAddress}</span>
            </p>
          ) : null}
        </div>

        <div className="flex flex-wrap items-baseline justify-between gap-2 border-t border-slate-100 pt-2.5">
          <span className="text-xs text-slate-400 tabular-nums">
            {paymentMethodLabel}
            {shortDate ? ` · ${shortDate}` : ''}
          </span>

          <div className="ml-auto flex items-baseline gap-1.5 text-right">
            <span className="text-xs text-slate-600 sm:text-sm">
              Tổng số tiền ({totalQty} sản phẩm):
            </span>
            <span className="text-base font-bold text-blue-600 tabular-nums">
              {formatCurrency(order.totalAmount)}
            </span>
          </div>
        </div>

        <div className="mt-3 flex flex-wrap items-center justify-end gap-2">
          {order.status === 'PENDING' && (
            <button
              type="button"
              disabled={isBusy}
              onClick={() => onConfirm(order.id)}
              className="inline-flex h-9 cursor-pointer items-center justify-center gap-1.5 rounded-lg bg-blue-600 px-3.5 text-xs font-medium text-white transition-colors hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60 sm:text-sm"
            >
              {isBusy ? (
                <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
              ) : (
                <Check className="size-3.5" aria-hidden="true" />
              )}
              Xác nhận đơn
            </button>
          )}

          {order.status === 'CONFIRMED' && (
            <button
              type="button"
              disabled={isBusy}
              onClick={() => onStartProcessing(order.id)}
              className="inline-flex h-9 cursor-pointer items-center justify-center gap-1.5 rounded-lg bg-blue-600 px-3.5 text-xs font-medium text-white transition-colors hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60 sm:text-sm"
            >
              {isBusy ? (
                <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
              ) : (
                <PackageCheck className="size-3.5" aria-hidden="true" />
              )}
              Chuẩn bị hàng
            </button>
          )}

          {(order.status === 'PENDING' || order.status === 'CONFIRMED') && (
            <button
              type="button"
              disabled={isBusy}
              onClick={() => onRequestCancel(order)}
              className="h-9 cursor-pointer rounded-lg border border-rose-200 bg-white px-3.5 text-xs font-medium text-rose-600 transition-colors hover:bg-rose-50 disabled:cursor-not-allowed disabled:opacity-60 sm:text-sm"
            >
              Hủy đơn
            </button>
          )}

          <Link
            to={detailPath}
            className="inline-flex h-9 items-center justify-center rounded-lg border border-slate-300 bg-white px-3.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50 sm:text-sm"
          >
            Xem chi tiết
          </Link>
        </div>
      </div>
    </article>
  )
}

export function SellerOrdersPage() {
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [activeStatus, setActiveStatus] = useState('ALL')
  const [searchQuery, setSearchQuery] = useState('')
  const [busyId, setBusyId] = useState(null)
  const [feedback, setFeedback] = useState(null)
  const [cancelTarget, setCancelTarget] = useState(null)
  const [cancelError, setCancelError] = useState(null)

  const ordersQuery = useQuery({
    queryKey: ['seller', 'orders', page],
    queryFn: async () => {
      const res = await orderApi.getSellerOrders({ page, size: 10 })
      return res.data
    },
  })

  const confirmMutation = useMutation({
    mutationFn: (id) => orderApi.confirmSellerOrder(id),
    onMutate: (id) => {
      setBusyId(id)
      setFeedback(null)
    },
    onSuccess: (res) => {
      setFeedback({
        type: 'success',
        message: `Đã xác nhận đơn hàng ${res.data?.sellerOrderCode || ''}.`,
      })
      queryClient.invalidateQueries({ queryKey: ['seller', 'orders'] })
    },
    onError: (err) => {
      setFeedback({
        type: 'error',
        message: err?.message || 'Không thể xác nhận đơn hàng.',
      })
    },
    onSettled: () => setBusyId(null),
  })

  const processingMutation = useMutation({
    mutationFn: (id) => orderApi.startProcessingSellerOrder(id),
    onMutate: (id) => {
      setBusyId(id)
      setFeedback(null)
    },
    onSuccess: (res) => {
      setFeedback({
        type: 'success',
        message: `Đơn hàng ${res.data?.sellerOrderCode || ''} đã chuyển sang Đang xử lý.`,
      })
      queryClient.invalidateQueries({ queryKey: ['seller', 'orders'] })
    },
    onError: (err) => {
      setFeedback({
        type: 'error',
        message: err?.message || 'Không thể cập nhật trạng thái xử lý.',
      })
    },
    onSettled: () => setBusyId(null),
  })

  const cancelMutation = useMutation({
    mutationFn: ({ id, payload }) => orderApi.cancelSellerOrderBySeller(id, payload),
    onMutate: () => {
      setCancelError(null)
      setFeedback(null)
    },
    onSuccess: (res) => {
      setCancelTarget(null)
      setFeedback({
        type: 'success',
        message: `Đã hủy đơn hàng ${res.data?.sellerOrderCode || ''} và hoàn tồn kho.`,
      })
      queryClient.invalidateQueries({ queryKey: ['seller', 'orders'] })
      queryClient.invalidateQueries({ queryKey: ['public', 'products'] })
    },
    onError: (err) => {
      setCancelError(err?.message || 'Không thể hủy đơn hàng này.')
    },
  })

  const pageData = ordersQuery.data
  const orders = useMemo(() => pageData?.content || [], [pageData])
  const totalPages = pageData?.totalPages ?? 0

  const normalizedSearch = searchQuery.trim().toLowerCase()
  const filteredOrders = useMemo(() => {
    return orders.filter((order) => {
      if (activeStatus !== 'ALL' && order.status !== activeStatus) {
        return false
      }
      if (!normalizedSearch) return true
      if (order.sellerOrderCode?.toLowerCase().includes(normalizedSearch)) return true
      if (order.orderCode?.toLowerCase().includes(normalizedSearch)) return true
      if (order.recipientName?.toLowerCase().includes(normalizedSearch)) return true
      if (order.recipientPhone?.toLowerCase().includes(normalizedSearch)) return true
      return (order.items || []).some((item) =>
        item.productName?.toLowerCase().includes(normalizedSearch),
      )
    })
  }, [orders, activeStatus, normalizedSearch])

  return (
    <AppShell bleedMobile>
      <div className="min-h-[calc(100dvh-56px)] bg-slate-100 pb-10 md:bg-slate-50">
        {/* ĐẦU TRANG GỌN 1 DÒNG + THANH TRẠNG THÁI */}
        <div className="border-b border-slate-200 bg-white">
          <div className="mx-auto max-w-[880px]">
            <div className="flex items-center justify-between px-3.5 pt-3 pb-1 md:px-4 md:pt-4">
              <div className="flex items-center gap-2">
                <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-blue-50 text-blue-600">
                  <ClipboardList className="h-4 w-4" aria-hidden="true" />
                </div>
                <h1 className="text-base font-bold text-slate-900 sm:text-lg">
                  Quản lý đơn hàng
                </h1>
              </div>
              {pageData ? (
                <span className="text-xs font-medium text-slate-500 tabular-nums">
                  {pageData.totalElements} đơn
                </span>
              ) : null}
            </div>

            <nav
              aria-label="Lọc đơn hàng cửa hàng theo trạng thái"
              className="flex flex-nowrap items-center overflow-x-auto px-2 md:px-4 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
            >
              {SELLER_ORDER_TABS.map((tab) => {
                const isActive = activeStatus === tab.key
                return (
                  <button
                    key={tab.key}
                    type="button"
                    onClick={() => setActiveStatus(tab.key)}
                    aria-current={isActive ? 'page' : undefined}
                    className={`relative inline-flex shrink-0 cursor-pointer items-center gap-1.5 px-3 py-3 text-xs font-medium whitespace-nowrap transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring sm:text-sm ${
                      isActive
                        ? 'font-semibold text-blue-600'
                        : 'text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    <span>{tab.label}</span>
                    {isActive && (
                      <span className="absolute inset-x-2 bottom-0 h-0.5 rounded-full bg-blue-600" />
                    )}
                  </button>
                )
              })}
            </nav>
          </div>
        </div>

        {/* NỘI DUNG CHÍNH: Ô TÌM KIẾM + DANH SÁCH THẺ ĐƠN */}
        <div className="mx-auto max-w-[880px] md:px-4 md:pt-4">
          <div className="border-b border-slate-200/80 bg-white px-3.5 py-2.5 md:mb-4 md:border-0 md:bg-transparent md:p-0">
            <div className="relative">
              <Search
                className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-slate-400"
                aria-hidden="true"
              />
              <input
                type="text"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Tìm theo mã đơn shop, mã đơn tổng, người nhận hoặc tên sản phẩm..."
                aria-label="Tìm kiếm đơn hàng cửa hàng"
                className="h-10 w-full rounded-xl border border-slate-200 bg-slate-100/80 pr-9 pl-10 text-sm text-slate-800 placeholder:text-slate-400 transition-colors focus:border-blue-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/15 md:bg-white"
              />
              {searchQuery && (
                <button
                  type="button"
                  onClick={() => setSearchQuery('')}
                  aria-label="Xóa từ khóa tìm kiếm"
                  className="absolute top-1/2 right-2.5 -translate-y-1/2 cursor-pointer rounded-full p-1 text-slate-400 hover:bg-slate-200/70 hover:text-slate-700"
                >
                  <X className="h-3.5 w-3.5" aria-hidden="true" />
                </button>
              )}
            </div>
          </div>

          <AnimatePresence>
            {feedback && (
              <motion.div
                initial={{ opacity: 0, y: -6 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -6 }}
                transition={{ duration: 0.18 }}
                className="mt-2 px-3.5 md:mt-0 md:mb-3 md:px-0"
              >
                <Alert
                  variant={feedback.type === 'error' ? 'destructive' : 'default'}
                  className={
                    feedback.type === 'success'
                      ? 'border-green-200 bg-green-50 text-green-800'
                      : 'border-red-200 bg-red-50 text-red-800'
                  }
                >
                  {feedback.type === 'success' ? (
                    <CheckCircle2 className="size-4" aria-hidden="true" />
                  ) : (
                    <AlertCircle className="size-4" aria-hidden="true" />
                  )}
                  <AlertTitle>
                    {feedback.type === 'success' ? 'Cập nhật thành công' : 'Thao tác thất bại'}
                  </AlertTitle>
                  <AlertDescription className="text-current/90">
                    {feedback.message}
                  </AlertDescription>
                </Alert>
              </motion.div>
            )}
          </AnimatePresence>

          {ordersQuery.isLoading ? (
            <div
              className="mt-2 space-y-2 md:mt-0 md:space-y-3.5"
              aria-busy="true"
              aria-label="Đang tải đơn hàng"
            >
              {[1, 2, 3].map((idx) => (
                <div
                  key={idx}
                  className="border-y border-slate-200/80 bg-white p-3.5 md:rounded-2xl md:border md:border-slate-200 md:p-5 md:shadow-xs"
                >
                  <div className="flex items-center justify-between border-b border-slate-100 pb-3">
                    <Skeleton className="h-4 w-44" />
                    <Skeleton className="h-4 w-24" />
                  </div>
                  <div className="flex items-start gap-3 py-3">
                    <Skeleton className="h-16 w-16 shrink-0 rounded-lg sm:h-[72px] sm:w-[72px]" />
                    <div className="flex-1 space-y-2">
                      <Skeleton className="h-4 w-3/4" />
                      <Skeleton className="h-3.5 w-1/3" />
                    </div>
                  </div>
                  <div className="flex items-center justify-between border-t border-slate-100 pt-3">
                    <Skeleton className="h-4 w-24" />
                    <Skeleton className="h-9 w-28 rounded-lg" />
                  </div>
                </div>
              ))}
            </div>
          ) : ordersQuery.isError ? (
            <div className="mt-2 px-3.5 md:mt-0 md:px-0">
              <Alert variant="destructive">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Không thể tải danh sách đơn hàng</AlertTitle>
                <AlertDescription className="mt-1 space-y-2">
                  <p>{ordersQuery.error?.message || 'Vui lòng thử lại sau.'}</p>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => ordersQuery.refetch()}
                    disabled={ordersQuery.isFetching}
                    className="h-8 bg-white"
                  >
                    <RefreshCw
                      className={`mr-1.5 size-3.5 ${ordersQuery.isFetching ? 'animate-spin' : ''}`}
                      aria-hidden="true"
                    />
                    Thử lại
                  </Button>
                </AlertDescription>
              </Alert>
            </div>
          ) : filteredOrders.length === 0 ? (
            <div className="mt-2 flex flex-col items-center justify-center border-y border-slate-200/80 bg-white px-4 py-14 text-center md:mt-0 md:rounded-2xl md:border md:border-slate-200 md:shadow-xs">
              <div className="flex h-12 w-12 items-center justify-center rounded-full bg-slate-100 text-slate-400">
                <PackageOpen className="h-6 w-6" aria-hidden="true" />
              </div>
              <p className="mt-3 text-sm font-semibold text-slate-800">
                {searchQuery.trim()
                  ? 'Không tìm thấy đơn hàng nào'
                  : activeStatus === 'ALL'
                    ? 'Chưa có đơn hàng nào'
                    : 'Chưa có đơn hàng ở trạng thái này'}
              </p>
              <p className="mt-1 text-xs text-slate-500">
                {searchQuery.trim()
                  ? 'Thử đổi từ khóa tìm kiếm hoặc chuyển sang tab Tất cả.'
                  : activeStatus === 'ALL'
                    ? 'Khi khách hàng đặt mua sản phẩm từ cửa hàng của bạn, đơn hàng sẽ xuất hiện tại đây.'
                    : 'Không có đơn hàng nào thuộc trạng thái này trong trang hiện tại.'}
              </p>
              {(searchQuery.trim() || activeStatus !== 'ALL') && (
                <button
                  type="button"
                  onClick={() => {
                    setSearchQuery('')
                    setActiveStatus('ALL')
                  }}
                  className="mt-4 inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50"
                >
                  <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                  Xem tất cả đơn hàng
                </button>
              )}
            </div>
          ) : (
            <div className="mt-2 space-y-2 md:mt-0 md:space-y-3.5">
              {filteredOrders.map((order) => (
                <SellerOrderCard
                  key={order.id}
                  order={order}
                  isBusy={busyId === order.id}
                  onConfirm={(id) => confirmMutation.mutate(id)}
                  onStartProcessing={(id) => processingMutation.mutate(id)}
                  onRequestCancel={(targetOrder) => {
                    setCancelError(null)
                    setCancelTarget({
                      id: targetOrder.id,
                      label: targetOrder.sellerOrderCode,
                    })
                  }}
                />
              ))}

              {totalPages > 1 && (
                <div className="flex items-center justify-between px-3.5 pt-2 md:px-0">
                  <span className="text-xs text-slate-500 tabular-nums">
                    Trang {page + 1} / {totalPages}
                  </span>
                  <div className="flex gap-2">
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      disabled={page === 0}
                      onClick={() => setPage((p) => Math.max(0, p - 1))}
                      className="cursor-pointer bg-white"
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
                      className="cursor-pointer bg-white"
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
          cancelMutation.mutate({ id: cancelTarget.id, payload })
        }}
        isPending={cancelMutation.isPending}
        error={cancelError}
        actor="SELLER"
        targetLabel={cancelTarget?.label || ''}
      />
    </AppShell>
  )
}
