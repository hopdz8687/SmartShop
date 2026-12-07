import { useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  CheckCircle2,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  Package,
  ReceiptText,
  Search,
  ShoppingBag,
  Store,
  Truck,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { orderApi } from '@/features/order/api/orderApi'
import { CancelOrderDialog } from '@/features/order/components/CancelOrderDialog'
import { OrderHistoryTabs } from '@/features/order/components/OrderHistoryTabs'
import { TrackingCodeBadge } from '@/features/order/components/TrackingCodeBadge'

const INITIAL_VISIBLE_ITEMS = 2

const VALID_STATUS_GROUPS = new Set([
  'ALL',
  'PENDING',
  'AWAITING_PICKUP',
  'SHIPPED',
  'DELIVERED',
  'CANCELLED',
])

const ORDER_STATUS_TEXT_MAP = {
  PENDING: { label: 'Chờ xác nhận', className: 'text-amber-600' },
  CONFIRMED: { label: 'Đã xác nhận', className: 'text-blue-600' },
  PROCESSING: { label: 'Đang xử lý', className: 'text-blue-600' },
  PARTIALLY_SHIPPED: { label: 'Giao một phần', className: 'text-blue-600' },
  SHIPPED: { label: 'Đang giao hàng', className: 'text-blue-600' },
  DELIVERED: { label: 'Hoàn thành', className: 'text-emerald-600' },
  CANCELLED: { label: 'Đã hủy', className: 'text-rose-600' },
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

function OrderItemThumb({ src, alt }) {
  const [failedSrc, setFailedSrc] = useState(null)
  const showImage = Boolean(src && failedSrc !== src)

  return (
    <div className="h-16 w-16 shrink-0 overflow-hidden rounded-lg border border-slate-100 bg-slate-50 sm:h-18 sm:w-18">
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

  const isRefunded = sellerOrder.payment?.paymentStatus === 'REFUNDED'
  const statusMeta = isRefunded
    ? { label: 'Đã hoàn tiền', className: 'text-rose-600' }
    : ORDER_STATUS_TEXT_MAP[sellerOrder.status] || {
        label: sellerOrder.status || 'Không rõ',
        className: 'text-slate-600',
      }

  const showTrackingStrip =
    sellerOrder.status !== 'CANCELLED' &&
    Boolean(sellerOrder.shipment?.trackingCode)
  const showVnpayPendingStrip =
    sellerOrder.status !== 'CANCELLED' &&
    sellerOrder.payment?.paymentMethod === 'VNPAY' &&
    sellerOrder.payment?.paymentStatus === 'PENDING'

  const shortDate = formatShortOrderDate(
    sellerOrder.createdAt || sellerOrder.parentOrderCreatedAt,
  )
  const paymentMethodLabel = sellerOrder.payment?.paymentMethod || 'COD'

  return (
    <article className="border-y border-slate-200/80 bg-white md:rounded-2xl md:border md:border-slate-200 md:shadow-xs">
      {/* Tầng 1: Đầu thẻ đúng 1 dòng duy nhất */}
      <div className="flex items-center justify-between gap-2 border-b border-slate-100 px-3.5 py-2.5 md:px-4">
        <div className="flex min-w-0 items-center gap-2">
          <Store className="h-4 w-4 shrink-0 text-slate-600" aria-hidden="true" />
          {storePath ? (
            <Link
              to={storePath}
              className="truncate text-sm font-semibold text-slate-900 transition-colors hover:text-blue-600"
            >
              {sellerOrder.storeName}
            </Link>
          ) : (
            <span className="truncate text-sm font-semibold text-slate-900">
              {sellerOrder.storeName}
            </span>
          )}
          {siblingCount > 1 && (
            <span className="shrink-0 rounded-full bg-blue-50 px-2 py-0.5 text-[11px] font-medium text-blue-600">
              Cùng đơn {siblingCount} shop
            </span>
          )}
        </div>

        <span className={`shrink-0 text-xs font-semibold sm:text-sm ${statusMeta.className}`}>
          {statusMeta.label}
        </span>
      </div>

      {/* Tầng 2: Hàng sản phẩm chuẩn Shopee (bấm đi tới chi tiết đơn) */}
      <Link
        to={parentOrderPath}
        className="block divide-y divide-slate-100 px-3.5 py-3 transition-colors hover:bg-slate-50/50 md:px-4"
      >
        {visibleItems.map((item) => (
          <div
            key={item.id}
            className="flex items-start gap-3 py-2.5 first:pt-0 last:pb-0"
          >
            <OrderItemThumb src={item.productImage} alt={item.productName} />

            <div className="min-w-0 flex-1 space-y-1">
              <p className="line-clamp-1 text-sm font-medium text-slate-900">
                {item.productName}
              </p>

              <div className="flex items-center justify-between gap-2">
                <p className="truncate text-xs text-slate-500">
                  {item.variantDescription ? `Phân loại: ${item.variantDescription}` : ''}
                </p>
                <span className="shrink-0 text-xs font-medium text-slate-500 tabular-nums">
                  x{item.quantity}
                </span>
              </div>

              <div className="flex justify-end pt-0.5">
                <span className="text-sm font-semibold text-slate-900 tabular-nums">
                  {formatCurrency(item.subtotal)}
                </span>
              </div>
            </div>
          </div>
        ))}
      </Link>

      {/* Thu gọn / Mở rộng nhiều sản phẩm */}
      {hasMoreItems && (
        <button
          type="button"
          onClick={() => setItemsExpanded((prev) => !prev)}
          aria-expanded={itemsExpanded}
          className="flex w-full cursor-pointer items-center justify-center gap-1 border-t border-slate-100 py-2 text-xs font-medium text-slate-500 transition-colors hover:text-blue-600"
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

      {/* Dải thông tin vận chuyển / VNPay nhẹ (chỉ hiện khi có thông tin hữu ích) */}
      {(showTrackingStrip || showVnpayPendingStrip) && (
        <div className="flex flex-wrap items-center justify-between gap-2 bg-slate-50 px-3.5 py-2 text-xs md:px-4">
          {showTrackingStrip && (
            <div className="flex flex-wrap items-center gap-2 text-slate-600">
              <Truck className="size-3.5 shrink-0 text-blue-600" aria-hidden="true" />
              {sellerOrder.shipment.providerName && (
                <span className="font-medium text-slate-700">
                  {sellerOrder.shipment.providerName}
                </span>
              )}
              <TrackingCodeBadge trackingCode={sellerOrder.shipment.trackingCode} />
            </div>
          )}
          {showVnpayPendingStrip && (
            <span className="font-medium text-amber-700">
              Chờ thanh toán qua VNPay
            </span>
          )}
        </div>
      )}

      {/* Tầng 3: Chân thẻ 2 dòng căn phải kiểu Shopee */}
      <div className="border-t border-slate-100 px-3.5 py-3 md:px-4">
        <div className="flex items-baseline justify-between gap-2">
          <span className="text-xs text-slate-400 tabular-nums">
            {paymentMethodLabel}
            {shortDate ? ` · ${shortDate}` : ''}
          </span>
          <div className="flex flex-wrap items-baseline justify-end gap-1.5">
            <span className="text-xs text-slate-600">
              {isRefunded
                ? 'Số tiền hoàn:'
                : `Tổng số tiền (${totalItemQuantity} sản phẩm):`}
            </span>
            <span className="text-base font-bold text-blue-600 tabular-nums">
              {formatCurrency(sellerOrder.totalAmount)}
            </span>
          </div>
        </div>

        <div className="mt-3 flex items-center justify-end gap-2">
          {sellerOrder.status === 'PENDING' && (
            <button
              type="button"
              onClick={() => onRequestCancel(sellerOrder)}
              className="inline-flex h-9 cursor-pointer items-center justify-center rounded-lg border border-rose-200 px-4 text-xs font-medium text-rose-600 transition-colors hover:bg-rose-50 sm:text-sm"
            >
              Hủy đơn
            </button>
          )}
          <Link
            to={parentOrderPath}
            className={
              sellerOrder.status === 'CANCELLED'
                ? 'inline-flex h-9 items-center justify-center rounded-lg border border-slate-300 bg-white px-4 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50 sm:text-sm'
                : 'inline-flex h-9 items-center justify-center rounded-lg bg-blue-600 px-4 text-xs font-medium text-white transition-colors hover:bg-blue-700 sm:text-sm'
            }
          >
            {sellerOrder.status === 'CANCELLED' ? 'Xem chi tiết đơn hủy' : 'Xem chi tiết'}
          </Link>
        </div>
      </div>
    </article>
  )
}

export function OrdersPage() {
  const queryClient = useQueryClient()
  const [searchParams, setSearchParams] = useSearchParams()
  const rawStatusGroup = searchParams.get('statusGroup')
  const statusGroup =
    rawStatusGroup && VALID_STATUS_GROUPS.has(rawStatusGroup) ? rawStatusGroup : 'ALL'
  const [page, setPage] = useState(0)
  const [searchQuery, setSearchQuery] = useState('')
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
  const sellerOrders = useMemo(() => pageData?.content || [], [pageData])
  const totalPages = pageData?.totalPages ?? 0
  const statusCounts = pageData?.statusCounts

  const normalizedSearch = searchQuery.trim().toLowerCase()
  const filteredOrders = useMemo(() => {
    if (!normalizedSearch) return sellerOrders
    return sellerOrders.filter((so) => {
      if (so.storeName?.toLowerCase().includes(normalizedSearch)) return true
      if (so.sellerOrderCode?.toLowerCase().includes(normalizedSearch)) return true
      if (so.parentOrderCode?.toLowerCase().includes(normalizedSearch)) return true
      return (so.items || []).some((item) =>
        item.productName?.toLowerCase().includes(normalizedSearch),
      )
    })
  }, [sellerOrders, normalizedSearch])

  const handleSelectTab = (nextStatusGroup) => {
    if (nextStatusGroup === statusGroup) return
    const nextParams = new URLSearchParams(searchParams)
    if (nextStatusGroup === 'ALL') {
      nextParams.delete('statusGroup')
    } else {
      nextParams.set('statusGroup', nextStatusGroup)
    }
    setSearchParams(nextParams, { replace: true })
    setPage(0)
  }

  return (
    <AppShell bleedMobile>
      <div className="min-h-[calc(100dvh-56px)] bg-slate-100 pb-6 md:bg-transparent">
        <div className="mx-auto w-full max-w-[880px] space-y-2 md:space-y-3 md:px-4 md:py-5">
          {/* Tiêu đề 1 dòng gọn */}
          <div className="bg-white px-3.5 pt-3 pb-1 md:bg-transparent md:px-0 md:py-0">
            <h1 className="text-lg font-bold tracking-tight text-slate-900 sm:text-xl">
              Đơn mua của tôi
            </h1>
          </div>

          {/* Thanh 7 tab trạng thái (sticky top-14 z-20) */}
          <OrderHistoryTabs
            activeTab={statusGroup}
            statusCounts={statusCounts}
            onSelectOrderTab={handleSelectTab}
          />

          {/* Ô tìm kiếm đơn hàng 1 dòng */}
          <div className="border-b border-slate-200/80 bg-white px-3.5 py-2.5 md:rounded-xl md:border md:border-slate-200 md:px-3 md:py-2 md:shadow-xs">
            <div className="relative flex items-center">
              <Search
                className="pointer-events-none absolute left-3 h-4 w-4 text-slate-400"
                aria-hidden="true"
              />
              <input
                type="search"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Tìm theo tên shop, mã đơn hoặc tên sản phẩm..."
                aria-label="Tìm kiếm đơn hàng"
                className="h-9 w-full rounded-lg bg-slate-100/80 pr-9 pl-9 text-sm text-slate-800 placeholder:text-slate-400 focus:bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/20 md:bg-slate-100/60"
              />
              {searchQuery && (
                <button
                  type="button"
                  onClick={() => setSearchQuery('')}
                  aria-label="Xóa từ khóa tìm kiếm"
                  className="absolute right-2 cursor-pointer rounded-full p-1 text-slate-400 hover:bg-slate-200/70 hover:text-slate-700"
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
                className="px-3.5 md:px-0"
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
            <div className="space-y-2 md:space-y-3" aria-busy="true" aria-label="Đang tải đơn hàng">
              {[1, 2, 3].map((idx) => (
                <div
                  key={idx}
                  className="border-y border-slate-200/80 bg-white p-3.5 md:rounded-2xl md:border md:p-4"
                >
                  <div className="flex items-center justify-between border-b border-slate-100 pb-2.5">
                    <Skeleton className="h-4 w-40" />
                    <Skeleton className="h-4 w-24" />
                  </div>
                  <div className="flex items-start gap-3 py-3">
                    <Skeleton className="h-16 w-16 shrink-0 rounded-lg" />
                    <div className="flex-1 space-y-2">
                      <Skeleton className="h-4 w-3/4" />
                      <Skeleton className="h-3.5 w-1/3" />
                    </div>
                  </div>
                  <div className="flex items-center justify-end gap-2 border-t border-slate-100 pt-3">
                    <Skeleton className="h-9 w-28 rounded-lg" />
                  </div>
                </div>
              ))}
            </div>
          ) : ordersQuery.isError ? (
            <div className="px-3.5 md:px-0">
              <Alert variant="destructive">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Không thể tải lịch sử đơn hàng</AlertTitle>
                <AlertDescription>
                  {ordersQuery.error?.message || 'Vui lòng thử lại sau.'}
                </AlertDescription>
              </Alert>
            </div>
          ) : sellerOrders.length === 0 ? (
            <div className="border-y border-slate-200/80 bg-white px-4 py-16 text-center md:rounded-2xl md:border md:shadow-xs">
              <span className="mx-auto flex size-16 items-center justify-center rounded-full bg-blue-50 text-blue-600">
                <ReceiptText className="size-8" aria-hidden="true" />
              </span>
              <div className="mx-auto mt-4 max-w-sm space-y-1">
                <h2 className="text-base font-semibold text-slate-900">
                  {statusGroup === 'ALL'
                    ? 'Bạn chưa có đơn hàng nào'
                    : 'Chưa có đơn hàng ở trạng thái này'}
                </h2>
                <p className="text-sm text-slate-500">
                  {statusGroup === 'ALL'
                    ? 'Khi bạn đặt hàng thành công, toàn bộ thông tin đơn hàng theo từng cửa hàng sẽ hiển thị tại đây.'
                    : 'Hãy chuyển sang tab khác hoặc xem tất cả đơn hàng của bạn.'}
                </p>
              </div>
              {statusGroup === 'ALL' ? (
                <Button asChild className="mt-4">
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
                  className="mt-4 cursor-pointer"
                >
                  Xem tất cả đơn hàng
                </Button>
              )}
            </div>
          ) : filteredOrders.length === 0 ? (
            <div className="border-y border-slate-200/80 bg-white px-4 py-12 text-center md:rounded-2xl md:border md:shadow-xs">
              <p className="text-sm font-medium text-slate-700">
                Không tìm thấy đơn hàng nào khớp với &ldquo;{searchQuery.trim()}&rdquo;
              </p>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => setSearchQuery('')}
                className="mt-3 cursor-pointer"
              >
                Xóa bộ lọc tìm kiếm
              </Button>
            </div>
          ) : (
            <div className="space-y-2 md:space-y-3">
              {filteredOrders.map((sellerOrder) => (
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
