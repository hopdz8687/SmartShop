import { useMemo, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  Check,
  CheckCircle2,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  ClipboardList,
  Copy,
  CreditCard,
  Layers,
  Package,
  PackageOpen,
  RotateCcw,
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
  PENDING: { label: 'Chờ xác nhận', textClass: 'text-amber-600' },
  CONFIRMED: { label: 'Đang xử lý', textClass: 'text-blue-600' },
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

function OrderItemThumb({ src, alt }) {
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

function ShopOrderCard({ sellerOrder, onRequestCancel }) {
  const navigate = useNavigate()
  const [itemsExpanded, setItemsExpanded] = useState(false)
  const [copiedTracking, setCopiedTracking] = useState(false)

  const items = sellerOrder.items || []
  const totalItemQuantity = items.reduce((sum, item) => sum + (item.quantity || 0), 0)
  const hasMoreItems = items.length > INITIAL_VISIBLE_ITEMS
  const visibleItems =
    hasMoreItems && !itemsExpanded ? items.slice(0, INITIAL_VISIBLE_ITEMS) : items
  const hiddenCount = items.length - INITIAL_VISIBLE_ITEMS

  const storeIdNum = Number(sellerOrder.storeId)
  const storePath =
    Number.isInteger(storeIdNum) && storeIdNum > 0 ? `/stores/${storeIdNum}` : null
  const parentOrderPath = `/orders/${sellerOrder.parentOrderId}`
  const siblingCount = Number(sellerOrder.siblingCount ?? 1)

  const isRefunded = sellerOrder.payment?.paymentStatus === 'REFUNDED'
  const isCancelled = sellerOrder.status === 'CANCELLED'
  const statusMeta = isRefunded
    ? { label: 'Đã hoàn tiền', textClass: 'text-rose-600' }
    : ORDER_STATUS_TEXT_MAP[sellerOrder.status] || {
        label: sellerOrder.status || 'Đang xử lý',
        textClass: 'text-slate-600',
      }

  const trackingCode = sellerOrder.shipment?.trackingCode || null
  const isShippedWithTracking =
    sellerOrder.status === 'SHIPPED' && Boolean(trackingCode)
  const isAwaitingVnpay =
    !isCancelled &&
    sellerOrder.payment?.paymentMethod === 'VNPAY' &&
    sellerOrder.payment?.paymentStatus === 'PENDING'

  const shortDate = formatShortOrderDate(
    sellerOrder.createdAt || sellerOrder.parentOrderCreatedAt,
  )
  const paymentMethodLabel = sellerOrder.payment?.paymentMethod || 'COD'

  const handleCopyTracking = (e) => {
    e.stopPropagation()
    if (!trackingCode) return
    navigator.clipboard?.writeText(trackingCode).catch(() => {})
    setCopiedTracking(true)
    setTimeout(() => setCopiedTracking(false), 1800)
  }

  return (
    <article className="overflow-hidden border-y border-slate-200/80 bg-white md:rounded-2xl md:border md:border-slate-200 md:shadow-xs">
      {/* TẦNG 1: ĐẦU THẺ ĐÚNG 1 DÒNG DUY NHẤT (Tên shop | Chữ trạng thái màu) */}
      <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-3.5 py-3 md:px-5">
        <div className="flex min-w-0 items-center gap-2">
          <Store className="h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />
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
            <span className="hidden shrink-0 items-center gap-1 rounded-full bg-blue-50 px-2 py-0.5 text-[11px] font-medium text-blue-600 sm:inline-flex">
              <Layers className="h-3 w-3" aria-hidden="true" />
              Cùng đơn {siblingCount} shop
            </span>
          )}
        </div>

        <span className={`shrink-0 text-xs font-semibold sm:text-sm ${statusMeta.textClass}`}>
          {statusMeta.label}
        </span>
      </div>

      {/* TẦNG 2: DANH SÁCH SẢN PHẨM CHUẨN SHOPEE (Bấm vào để xem chi tiết đơn) */}
      <div
        onClick={() => navigate(parentOrderPath)}
        className="cursor-pointer divide-y divide-slate-100 px-3.5 md:px-5"
      >
        {visibleItems.map((item) => (
          <div key={item.id} className="flex items-start gap-3 py-3">
            <OrderItemThumb src={item.productImage} alt={item.productName} />

            <div className="min-w-0 flex-1">
              <h3 className="line-clamp-1 text-sm font-medium text-slate-900">
                {item.productName}
              </h3>

              <div className="mt-1 flex items-center justify-between gap-2 text-xs text-slate-500">
                <span className="truncate">
                  {item.variantDescription
                    ? `Phân loại: ${item.variantDescription}`
                    : 'Mặc định'}
                </span>
                <span className="shrink-0 font-medium text-slate-600 tabular-nums">
                  x{item.quantity}
                </span>
              </div>

              <div className="mt-2 flex items-center justify-end gap-2">
                {item.quantity > 1 && item.unitPrice != null && (
                  <span className="text-[11px] text-slate-400 tabular-nums">
                    {formatCurrency(item.unitPrice)} / sp
                  </span>
                )}
                <span className="text-sm font-semibold text-slate-900 tabular-nums">
                  {formatCurrency(item.subtotal)}
                </span>
              </div>
            </div>
          </div>
        ))}
      </div>

      {/* Nút mở rộng / thu gọn khi đơn có nhiều sản phẩm */}
      {hasMoreItems && (
        <button
          type="button"
          onClick={() => setItemsExpanded((prev) => !prev)}
          aria-expanded={itemsExpanded}
          className="flex w-full cursor-pointer items-center justify-center gap-1 border-t border-slate-100 py-2 text-xs font-medium text-slate-500 transition-colors hover:bg-slate-50 hover:text-blue-600"
        >
          {itemsExpanded ? (
            <>
              Thu gọn
              <ChevronUp className="h-3.5 w-3.5" aria-hidden="true" />
            </>
          ) : (
            <>
              Xem thêm {hiddenCount} sản phẩm
              <ChevronDown className="h-3.5 w-3.5" aria-hidden="true" />
            </>
          )}
        </button>
      )}

      {/* DẢI PHỤ MỎNG (KHÔNG đóng khung viền lồng — chỉ hiện khi Đang giao có mã vận đơn hoặc VNPay chờ thanh toán) */}
      {(isShippedWithTracking || isAwaitingVnpay) && (
        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 bg-slate-50/80 px-3.5 py-2 text-xs md:px-5">
          {isShippedWithTracking ? (
            <div className="flex min-w-0 items-center gap-2 text-slate-600">
              <Truck className="h-3.5 w-3.5 shrink-0 text-blue-600" aria-hidden="true" />
              <span className="truncate font-medium text-slate-700">
                {sellerOrder.shipment.providerName || 'Đơn vị vận chuyển'}
              </span>
              <span className="text-slate-300">·</span>
              <span className="font-mono text-slate-700">{trackingCode}</span>
              <button
                type="button"
                onClick={handleCopyTracking}
                className="inline-flex cursor-pointer items-center gap-1 rounded px-1.5 py-0.5 text-[11px] font-medium text-blue-600 hover:bg-blue-50"
                title="Sao chép mã vận đơn"
              >
                {copiedTracking ? (
                  <>
                    <Check className="h-3 w-3 text-emerald-600" aria-hidden="true" />
                    <span className="text-emerald-600">Đã chép</span>
                  </>
                ) : (
                  <Copy className="h-3 w-3" aria-hidden="true" />
                )}
              </button>
            </div>
          ) : (
            <div className="flex items-center gap-1.5 text-amber-700">
              <CreditCard className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span>Đơn VNPay đang chờ hoàn tất thanh toán</span>
            </div>
          )}
        </div>
      )}

      {/* TẦNG 3: CHÂN THẺ 2 DÒNG CĂN PHẢI CHUẨN SHOPEE */}
      <div className="border-t border-slate-100 bg-white px-3.5 py-3 md:px-5">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <span className="text-xs text-slate-400 tabular-nums">
            {paymentMethodLabel}
            {shortDate ? ` · ${shortDate}` : ''}
          </span>

          <div className="ml-auto flex items-baseline gap-1.5 text-right">
            <span className="text-xs text-slate-600 sm:text-sm">
              {isRefunded
                ? 'Số tiền hoàn:'
                : `Tổng số tiền (${totalItemQuantity} sản phẩm):`}
            </span>
            <span className="text-base font-bold text-blue-600 tabular-nums">
              {formatCurrency(sellerOrder.totalAmount)}
            </span>
          </div>
        </div>

        <div className="mt-3 flex flex-wrap items-center justify-end gap-2">
          {sellerOrder.status === 'PENDING' && (
            <button
              type="button"
              onClick={() => onRequestCancel(sellerOrder)}
              className="h-9 cursor-pointer rounded-lg border border-rose-200 bg-white px-3.5 text-xs font-medium text-rose-600 transition-colors hover:bg-rose-50 sm:text-sm"
            >
              Hủy đơn
            </button>
          )}

          <Link
            to={parentOrderPath}
            className="inline-flex h-9 items-center justify-center rounded-lg border border-slate-300 bg-white px-3.5 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50 sm:text-sm"
          >
            {isCancelled ? 'Xem chi tiết đơn hủy' : 'Xem chi tiết'}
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
      if (so.shipment?.trackingCode?.toLowerCase().includes(normalizedSearch)) return true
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
      <div className="min-h-[calc(100dvh-56px)] bg-slate-100 pb-10 md:bg-slate-50">
        {/* ĐẦU TRANG GỌN 1 DÒNG + THANH 7 TAB */}
        <div className="border-b border-slate-200 bg-white">
          <div className="mx-auto max-w-[880px]">
            <div className="flex items-center justify-between px-3.5 pt-3 pb-1 md:px-4 md:pt-4">
              <div className="flex items-center gap-2">
                <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-blue-50 text-blue-600">
                  <ClipboardList className="h-4 w-4" aria-hidden="true" />
                </div>
                <h1 className="text-base font-bold text-slate-900 sm:text-lg">
                  Đơn mua của tôi
                </h1>
              </div>
            </div>

            <OrderHistoryTabs
              activeTab={statusGroup}
              statusCounts={statusCounts}
              onSelectOrderTab={handleSelectTab}
              embedded
            />
          </div>
        </div>

        {/* NỘI DUNG CHÍNH: Ô TÌM KIẾM + DANH SÁCH THẺ ĐƠN */}
        <div className="mx-auto max-w-[880px] md:px-4 md:pt-4">
          {/* Ô tìm kiếm 1 dòng gọn gàng */}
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
                placeholder="Tìm theo tên shop, mã đơn hoặc tên sản phẩm..."
                aria-label="Tìm kiếm đơn hàng"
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
            <div className="mt-2 space-y-2 md:mt-0 md:space-y-3.5" aria-busy="true" aria-label="Đang tải đơn hàng">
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
                <AlertTitle>Không thể tải lịch sử đơn hàng</AlertTitle>
                <AlertDescription>
                  {ordersQuery.error?.message || 'Vui lòng thử lại sau.'}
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
                  : statusGroup === 'ALL'
                    ? 'Bạn chưa có đơn hàng nào'
                    : 'Chưa có đơn hàng ở trạng thái này'}
              </p>
              <p className="mt-1 text-xs text-slate-500">
                {searchQuery.trim()
                  ? 'Thử đổi từ khóa tìm kiếm hoặc chuyển sang tab Tất cả.'
                  : statusGroup === 'ALL'
                    ? 'Khi bạn đặt hàng thành công, toàn bộ thông tin đơn hàng theo từng cửa hàng sẽ hiển thị tại đây.'
                    : 'Chưa có đơn hàng nào ở trạng thái này.'}
              </p>
              {searchQuery.trim() || statusGroup !== 'ALL' ? (
                <button
                  type="button"
                  onClick={() => {
                    setSearchQuery('')
                    handleSelectTab('ALL')
                  }}
                  className="mt-4 inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50"
                >
                  <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                  Xem tất cả đơn hàng
                </button>
              ) : (
                <Button asChild className="mt-4">
                  <Link to="/products">
                    <ShoppingBag className="size-4" aria-hidden="true" />
                    Khám phá sản phẩm
                  </Link>
                </Button>
              )}
            </div>
          ) : (
            <div className="mt-2 space-y-2 md:mt-0 md:space-y-3.5">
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
