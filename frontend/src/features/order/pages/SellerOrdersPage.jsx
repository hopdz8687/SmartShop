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
  Loader2,
  MapPin,
  Package,
  PackageOpen,
  RefreshCw,
  RotateCcw,
  Search,
  Truck,
  User,
  Wallet,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { orderApi } from '@/features/order/api/orderApi'
import { CancelOrderDialog } from '@/features/order/components/CancelOrderDialog'

const MAX_INITIAL_ITEMS = 2

const SELLER_ORDER_TABS = [
  { key: 'ALL', label: 'Tất cả' },
  { key: 'PENDING', label: 'Chờ xác nhận' },
  { key: 'AWAITING_PICKUP', label: 'Chờ lấy hàng' },
  { key: 'SHIPPED', label: 'Đang giao' },
  { key: 'DELIVERED', label: 'Đã giao' },
  { key: 'CANCELLED', label: 'Đã hủy' },
]

const VALID_STATUS_GROUPS = new Set(SELLER_ORDER_TABS.map((tab) => tab.key))

const STATUS_STYLE_MAP = {
  PENDING: { label: 'Chờ xác nhận', textClass: 'text-amber-600' },
  CONFIRMED: { label: 'Chờ lấy hàng', textClass: 'text-blue-600' },
  PROCESSING: { label: 'Đang xử lý', textClass: 'text-blue-600' },
  PARTIALLY_SHIPPED: { label: 'Giao một phần', textClass: 'text-blue-600' },
  SHIPPED: { label: 'Đang giao hàng', textClass: 'text-blue-600' },
  DELIVERED: { label: 'Đã giao hàng', textClass: 'text-emerald-600' },
  CANCELLED: { label: 'Đã hủy', textClass: 'text-rose-600' },
}

const PAYMENT_STATUS_LABEL = {
  PAID: { text: 'Đã thanh toán', className: 'text-emerald-600' },
  PENDING: { text: 'Chưa thanh toán', className: 'text-amber-600' },
  UNPAID: { text: 'Chưa thanh toán', className: 'text-amber-600' },
  CANCELLED: { text: 'Đã hủy', className: 'text-rose-600' },
  REFUNDED: { text: 'Đã hoàn tiền', className: 'text-slate-500' },
}

function formatShortSellerDateTime(isoString) {
  if (!isoString) return ''
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return ''
  const time = date.toLocaleTimeString('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  })
  const day = date.toLocaleDateString('vi-VN', {
    day: 'numeric',
    month: 'numeric',
    year: '2-digit',
  })
  return `${time} ${day}`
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
  const [expanded, setExpanded] = useState(false)
  const [copiedKey, setCopiedKey] = useState(null)

  const items = Array.isArray(order.items) ? order.items : []
  const totalQty = items.reduce((sum, item) => sum + (item.quantity || 0), 0)
  const hasMoreItems = items.length > MAX_INITIAL_ITEMS
  const visibleItems = expanded ? items : items.slice(0, MAX_INITIAL_ITEMS)
  const hiddenCount = items.length - MAX_INITIAL_ITEMS
  const detailPath = `/seller/orders/${order.id}`

  const statusMeta = STATUS_STYLE_MAP[order.status] || {
    label: order.status || 'Đang xử lý',
    textClass: 'text-slate-600',
  }

  const paymentMethod = order.payment?.paymentMethod || 'COD'
  const rawPaymentStatus = order.payment?.paymentStatus
  const isOrderCancelled = order.status === 'CANCELLED'
  const paymentMeta =
    rawPaymentStatus === 'PENDING' && paymentMethod === 'VNPAY'
      ? { text: 'Chờ thanh toán', className: 'text-amber-600' }
      : PAYMENT_STATUS_LABEL[rawPaymentStatus] || {
          text: rawPaymentStatus || '',
          className: 'text-slate-500',
        }
  const paymentColorClass =
    isOrderCancelled || rawPaymentStatus === 'CANCELLED'
      ? 'text-rose-600'
      : paymentMeta.className

  const shortCreatedAt = formatShortSellerDateTime(order.createdAt)
  const shippingAddressText = [
    order.shippingAddress,
    order.shippingWard,
    order.shippingDistrict,
    order.shippingProvince,
  ]
    .filter(Boolean)
    .join(', ')

  const trackingCode = order.shipment?.trackingCode || null
  const isShippedWithTracking = order.status === 'SHIPPED' && Boolean(trackingCode)

  const handleCopy = (e, value, key) => {
    e.stopPropagation()
    if (!value) return
    navigator.clipboard?.writeText(value).catch(() => {})
    setCopiedKey(key)
    setTimeout(() => setCopiedKey(null), 1600)
  }

  return (
    <article className="overflow-hidden border-y border-slate-200/80 bg-white md:rounded-2xl md:border md:border-slate-200 md:shadow-xs">
      {/* Tầng 1: Đầu thẻ 1 dòng (Mã SO- + Copy + Khách & SĐT | Trạng thái màu) */}
      <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-3.5 py-3 md:px-5">
        <div className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1">
          <div className="inline-flex shrink-0 items-center gap-1">
            <span className="font-mono text-xs font-semibold text-blue-600 sm:text-sm">
              {order.sellerOrderCode}
            </span>
            <button
              type="button"
              onClick={(e) => handleCopy(e, order.sellerOrderCode, 'code')}
              className="cursor-pointer rounded p-0.5 text-slate-400 transition-colors hover:bg-blue-50 hover:text-blue-600"
              title="Sao chép mã đơn cửa hàng"
              aria-label="Sao chép mã đơn cửa hàng"
            >
              {copiedKey === 'code' ? (
                <Check className="h-3.5 w-3.5 text-emerald-600" aria-hidden="true" />
              ) : (
                <Copy className="h-3.5 w-3.5" aria-hidden="true" />
              )}
            </button>
          </div>

          <span className="hidden text-slate-300 sm:inline" aria-hidden="true">
            ·
          </span>

          <div className="inline-flex min-w-0 items-center gap-1.5 text-xs text-slate-700 sm:text-sm">
            <User className="h-3.5 w-3.5 shrink-0 text-slate-400" aria-hidden="true" />
            <span className="truncate font-medium text-slate-800">
              {order.recipientName || 'Khách hàng'}
            </span>
            {order.recipientPhone ? (
              <span className="shrink-0 text-xs text-slate-500 tabular-nums">
                · {order.recipientPhone}
              </span>
            ) : null}
          </div>
        </div>

        <span className={`shrink-0 text-xs font-semibold sm:text-sm ${statusMeta.textClass}`}>
          {statusMeta.label}
        </span>
      </div>

      {/* Tầng 2: Thân thẻ — Danh sách sản phẩm + 1 dòng địa chỉ */}
      <div onClick={() => navigate(detailPath)} className="cursor-pointer px-3.5 md:px-5">
        {items.length > 0 ? (
          <div className="divide-y divide-slate-100">
            {visibleItems.map((item) => (
              <div key={item.id} className="flex items-start gap-3 py-3">
                <SellerOrderItemThumb
                  src={item.productImage}
                  alt={item.productName || 'Sản phẩm'}
                />

                <div className="min-w-0 flex-1">
                  <h3 className="line-clamp-1 text-sm font-medium text-slate-900">
                    {item.productName || 'Sản phẩm'}
                  </h3>
                  <div className="mt-1 flex items-center justify-between gap-2 text-xs text-slate-500">
                    <span className="truncate">
                      {item.variantDescription
                        ? `Phân loại: ${item.variantDescription}`
                        : 'Mặc định'}
                    </span>
                    <span className="shrink-0 font-medium text-slate-600 tabular-nums">
                      x{item.quantity ?? 0}
                    </span>
                  </div>
                  <div className="mt-2 flex items-center justify-end gap-2">
                    {item.quantity > 1 && item.unitPrice != null && (
                      <span className="text-[11px] text-slate-400 tabular-nums">
                        {formatCurrency(item.unitPrice)} / sp
                      </span>
                    )}
                    <span className="text-sm font-semibold text-slate-900 tabular-nums">
                      {formatCurrency(item.subtotal ?? item.unitPrice ?? 0)}
                    </span>
                  </div>
                </div>
              </div>
            ))}
          </div>
        ) : (
          <div className="flex items-center justify-between gap-3 py-3 text-sm text-slate-700">
            <div className="flex min-w-0 items-center gap-2">
              <Package className="h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
              <span className="font-medium text-slate-800">
                {totalQty} sản phẩm trong đơn
              </span>
              {order.orderCode ? (
                <span className="hidden font-mono text-xs text-slate-400 sm:inline">
                  ({order.orderCode})
                </span>
              ) : null}
            </div>
            <span className="shrink-0 text-xs font-medium text-blue-600">
              Xem danh sách SP
            </span>
          </div>
        )}

        {shippingAddressText ? (
          <div className="flex items-center gap-1.5 border-t border-slate-100 py-2 text-xs text-slate-500">
            <MapPin className="h-3.5 w-3.5 shrink-0 text-slate-400" aria-hidden="true" />
            <span className="truncate">{shippingAddressText}</span>
          </div>
        ) : null}
      </div>

      {/* Nút Xem thêm / Thu gọn khi có hơn 2 sản phẩm */}
      {hasMoreItems && (
        <button
          type="button"
          onClick={() => setExpanded((prev) => !prev)}
          aria-expanded={expanded}
          className="flex w-full cursor-pointer items-center justify-center gap-1 border-t border-slate-100 py-2 text-xs font-medium text-slate-500 transition-colors hover:bg-slate-50 hover:text-blue-600"
        >
          {expanded ? (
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

      {/* Dải vận đơn mỏng (chỉ hiện khi Đang giao có mã vận đơn) */}
      {isShippedWithTracking && (
        <div className="flex items-center justify-between gap-2 border-t border-slate-100 bg-slate-50/80 px-3.5 py-2 text-xs text-slate-600 md:px-5">
          <div className="flex min-w-0 items-center gap-2">
            <Truck className="h-3.5 w-3.5 shrink-0 text-blue-600" aria-hidden="true" />
            <span className="truncate font-medium text-slate-700">
              {order.shipment.providerName || 'Đơn vị vận chuyển'}
            </span>
            <span className="text-slate-300" aria-hidden="true">
              ·
            </span>
            <span className="font-mono font-medium text-slate-800">{trackingCode}</span>
          </div>
          <button
            type="button"
            onClick={(e) => handleCopy(e, trackingCode, 'tracking')}
            className="inline-flex shrink-0 cursor-pointer items-center gap-1 rounded-md border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-blue-600 transition-colors hover:bg-blue-50"
            title="Sao chép mã vận đơn"
          >
            {copiedKey === 'tracking' ? (
              <>
                <Check className="h-3.5 w-3.5 text-emerald-600" aria-hidden="true" />
                <span className="text-emerald-600">Đã chép</span>
              </>
            ) : (
              <>
                <Copy className="h-3.5 w-3.5" aria-hidden="true" />
                <span>Copy</span>
              </>
            )}
          </button>
        </div>
      )}

      {/* Tầng 3: Chân thẻ 2 dòng */}
      <div className="border-t border-slate-100 bg-white px-3.5 py-3 md:px-5">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <div className="flex flex-wrap items-center gap-1.5 text-xs text-slate-500">
            <span className={`inline-flex items-center gap-1.5 font-medium ${paymentColorClass}`}>
              <Wallet className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span>
                {paymentMethod}
                {paymentMeta.text ? ` · ${paymentMeta.text}` : ''}
              </span>
            </span>
            {shortCreatedAt ? (
              <>
                <span className="text-slate-300" aria-hidden="true">
                  ·
                </span>
                <span className="text-slate-400 tabular-nums">{shortCreatedAt}</span>
              </>
            ) : null}
          </div>

          <div className="ml-auto flex items-baseline gap-1.5 text-right">
            <span className="text-xs text-slate-600 sm:text-sm">
              Tổng thu ({totalQty} sản phẩm):
            </span>
            <span className="text-base font-bold text-blue-600 tabular-nums">
              {formatCurrency(order.totalAmount)}
            </span>
          </div>
        </div>

        <div className="mt-3 flex flex-wrap items-center justify-end gap-2">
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

          {order.status === 'PENDING' && (
            <button
              type="button"
              disabled={isBusy}
              onClick={() => onConfirm(order.id)}
              className="inline-flex h-9 cursor-pointer items-center justify-center gap-1.5 rounded-lg bg-blue-600 px-4 text-xs font-semibold text-white transition-colors hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60 sm:text-sm"
            >
              {isBusy ? (
                <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
              ) : null}
              Xác nhận đơn
            </button>
          )}

          {order.status === 'CONFIRMED' && (
            <button
              type="button"
              disabled={isBusy}
              onClick={() => onStartProcessing(order.id)}
              className="inline-flex h-9 cursor-pointer items-center justify-center gap-1.5 rounded-lg bg-blue-600 px-4 text-xs font-semibold text-white transition-colors hover:bg-blue-700 disabled:cursor-not-allowed disabled:opacity-60 sm:text-sm"
            >
              {isBusy ? (
                <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
              ) : null}
              Chuẩn bị hàng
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
  const [searchParams, setSearchParams] = useSearchParams()
  const rawStatusGroup = searchParams.get('statusGroup')
  const statusGroup =
    rawStatusGroup && VALID_STATUS_GROUPS.has(rawStatusGroup) ? rawStatusGroup : 'ALL'
  const rawPage = Number.parseInt(searchParams.get('page') || '0', 10)
  const page = Number.isInteger(rawPage) && rawPage >= 0 ? rawPage : 0

  const [searchQuery, setSearchQuery] = useState('')
  const [busyId, setBusyId] = useState(null)
  const [feedback, setFeedback] = useState(null)
  const [cancelTarget, setCancelTarget] = useState(null)
  const [cancelError, setCancelError] = useState(null)

  const ordersQuery = useQuery({
    queryKey: ['seller', 'orders', { page, statusGroup }],
    queryFn: async () => {
      const res = await orderApi.getSellerOrders({ page, size: 10, statusGroup })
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
  const currentPageNumber = pageData?.number ?? page
  const hasPrevious = pageData
    ? typeof pageData.first === 'boolean'
      ? !pageData.first
      : currentPageNumber > 0
    : false
  const hasNext = pageData
    ? typeof pageData.last === 'boolean'
      ? !pageData.last
      : currentPageNumber + 1 < totalPages
    : false

  const normalizedSearch = searchQuery.trim().toLowerCase()
  const filteredOrders = useMemo(() => {
    if (!normalizedSearch) return orders
    return orders.filter((order) => {
      if (order.sellerOrderCode?.toLowerCase().includes(normalizedSearch)) return true
      if (order.orderCode?.toLowerCase().includes(normalizedSearch)) return true
      if (order.recipientName?.toLowerCase().includes(normalizedSearch)) return true
      if (order.recipientPhone?.toLowerCase().includes(normalizedSearch)) return true
      if (order.shipment?.trackingCode?.toLowerCase().includes(normalizedSearch)) return true
      const fullAddr = [
        order.shippingAddress,
        order.shippingWard,
        order.shippingDistrict,
        order.shippingProvince,
      ]
        .filter(Boolean)
        .join(', ')
        .toLowerCase()
      if (fullAddr.includes(normalizedSearch)) return true
      return (order.items || []).some((item) =>
        item.productName?.toLowerCase().includes(normalizedSearch),
      )
    })
  }, [orders, normalizedSearch])

  const updateUrlParams = ({ nextStatusGroup = statusGroup, nextPage = 0 }) => {
    const nextParams = new URLSearchParams(searchParams)
    if (nextStatusGroup && nextStatusGroup !== 'ALL') {
      nextParams.set('statusGroup', nextStatusGroup)
    } else {
      nextParams.delete('statusGroup')
    }
    if (nextPage > 0) {
      nextParams.set('page', String(nextPage))
    } else {
      nextParams.delete('page')
    }
    setSearchParams(nextParams, { replace: true })
  }

  const handleSelectTab = (nextStatusGroup) => {
    if (nextStatusGroup === statusGroup && page === 0) return
    updateUrlParams({ nextStatusGroup, nextPage: 0 })
  }

  const handleSearchChange = (nextValue) => {
    setSearchQuery(nextValue)
    if (page !== 0) {
      updateUrlParams({ nextStatusGroup: statusGroup, nextPage: 0 })
    }
  }

  const handleResetAll = () => {
    const isAlreadyDefault = statusGroup === 'ALL' && page === 0
    setSearchQuery('')
    if (!isAlreadyDefault) {
      updateUrlParams({ nextStatusGroup: 'ALL', nextPage: 0 })
    } else {
      ordersQuery.refetch()
    }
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
                  Quản lý đơn hàng cửa hàng
                </h1>
              </div>
            </div>

            <nav
              aria-label="Lọc trạng thái đơn hàng cửa hàng"
              className="flex flex-nowrap items-center overflow-x-auto px-2 md:px-4 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
            >
              {SELLER_ORDER_TABS.map((tab) => {
                const isActive = statusGroup === tab.key
                const activeCount = isActive ? (pageData?.totalElements ?? 0) : 0
                return (
                  <button
                    key={tab.key}
                    type="button"
                    onClick={() => handleSelectTab(tab.key)}
                    aria-current={isActive ? 'page' : undefined}
                    className={`relative flex shrink-0 cursor-pointer items-center gap-1.5 px-3 py-3 text-xs font-medium whitespace-nowrap transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring sm:text-sm ${
                      isActive
                        ? 'font-semibold text-blue-600'
                        : 'text-slate-600 hover:text-slate-900'
                    }`}
                  >
                    <span>{tab.label}</span>
                    {isActive && activeCount > 0 && (
                      <span className="rounded-full bg-blue-50 px-1.5 py-0.5 text-[11px] font-semibold text-blue-600 tabular-nums">
                        {activeCount}
                      </span>
                    )}
                    {isActive && (
                      <span className="absolute inset-x-2 bottom-0 h-0.5 rounded-full bg-blue-600" />
                    )}
                  </button>
                )
              })}

              <Link
                to="/seller/returns"
                className="relative flex shrink-0 cursor-pointer items-center gap-1.5 px-3 py-3 text-xs font-medium whitespace-nowrap text-slate-600 transition-colors hover:text-slate-900 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring sm:text-sm"
              >
                <span>Trả hàng/Hoàn tiền</span>
              </Link>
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
                onChange={(e) => handleSearchChange(e.target.value)}
                placeholder="Tìm theo tên khách, SĐT, mã đơn SO-/ORD- hoặc tên sản phẩm..."
                aria-label="Tìm kiếm đơn hàng cửa hàng"
                className="h-10 w-full rounded-xl border border-slate-200 bg-slate-100/80 pr-9 pl-10 text-sm text-slate-800 placeholder:text-slate-400 transition-colors focus:border-blue-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-blue-500/15 md:bg-white"
              />
              {searchQuery && (
                <button
                  type="button"
                  onClick={() => handleSearchChange('')}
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
                    <Skeleton className="h-4 w-48" />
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
                    <Skeleton className="h-4 w-28" />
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
                Không tìm thấy đơn hàng nào
              </p>
              <p className="mt-1 text-xs text-slate-500">
                {searchQuery.trim()
                  ? 'Thử đổi từ khóa tìm kiếm hoặc chuyển sang tab Tất cả.'
                  : statusGroup === 'ALL'
                    ? 'Khi khách hàng đặt mua sản phẩm từ cửa hàng của bạn, đơn hàng sẽ xuất hiện tại đây.'
                    : 'Chưa có đơn hàng nào của cửa hàng ở trạng thái này.'}
              </p>
              {(searchQuery.trim() || statusGroup !== 'ALL' || page > 0) && (
                <button
                  type="button"
                  onClick={handleResetAll}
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
                    Trang {currentPageNumber + 1} / {totalPages}
                  </span>
                  <div className="flex gap-2">
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      disabled={!hasPrevious}
                      onClick={() =>
                        updateUrlParams({
                          nextStatusGroup: statusGroup,
                          nextPage: Math.max(0, currentPageNumber - 1),
                        })
                      }
                      className="cursor-pointer bg-white"
                    >
                      <ChevronLeft className="size-4" aria-hidden="true" />
                      Trước
                    </Button>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      disabled={!hasNext}
                      onClick={() =>
                        updateUrlParams({
                          nextStatusGroup: statusGroup,
                          nextPage: currentPageNumber + 1,
                        })
                      }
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
