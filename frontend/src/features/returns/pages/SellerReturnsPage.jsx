import { useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  AlertCircle,
  Check,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  ClipboardList,
  Copy,
  MapPin,
  Package,
  PackageOpen,
  RefreshCw,
  RotateCcw,
  Search,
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
import { SellerOrderHistoryTabs } from '@/features/order/components/SellerOrderHistoryTabs'
import { useSellerReturnsQuery } from '@/features/returns/hooks/useReturns'
import {
  getReturnReasonLabel,
  mapReturnErrorMessage,
  RETURN_STATUS_FILTER_OPTIONS,
} from '@/features/returns/utils/returnFormatters'

const MAX_INITIAL_ITEMS = 2

const RETURN_STATUS_TEXT_MAP = {
  REQUESTED: { label: 'Chờ duyệt', textClass: 'text-amber-600' },
  APPROVED: { label: 'Đã duyệt hoàn', textClass: 'text-blue-600' },
  REJECTED: { label: 'Đã từ chối', textClass: 'text-rose-600' },
  DISPUTED: { label: 'Đang khiếu nại', textClass: 'text-orange-600' },
  RETURN_SHIPPED: { label: 'Đang gửi hàng hoàn', textClass: 'text-blue-600' },
  RETURN_RECEIVED: { label: 'Đã nhận hàng hoàn', textClass: 'text-blue-600' },
  REFUNDED: { label: 'Đã hoàn tiền', textClass: 'text-orange-600' },
  CANCELLED: { label: 'Đã hủy yêu cầu', textClass: 'text-rose-600' },
}

function formatShortReturnDateTime(isoString) {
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
  return `${day} ${time}`
}

function ReturnItemThumb({ src, alt }) {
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

function SellerReturnCard({ item }) {
  const navigate = useNavigate()
  const [expanded, setExpanded] = useState(false)
  const [copiedCode, setCopiedCode] = useState(false)

  const items = Array.isArray(item.items) ? item.items : []
  const hasMoreItems = items.length > MAX_INITIAL_ITEMS
  const visibleItems = expanded ? items : items.slice(0, MAX_INITIAL_ITEMS)
  const hiddenCount = items.length - MAX_INITIAL_ITEMS
  const detailPath = `/seller/returns/${item.id}`

  const statusMeta = RETURN_STATUS_TEXT_MAP[item.status] || {
    label: item.status || 'Đang xử lý',
    textClass: 'text-slate-600',
  }

  const shortDateTime = formatShortReturnDateTime(item.createdAt)
  const isRefunded = item.status === 'REFUNDED'

  const handleCopyCode = (e) => {
    e.stopPropagation()
    const value = item.sellerOrderCode || item.returnCode
    if (!value) return
    navigator.clipboard?.writeText(value).catch(() => {})
    setCopiedCode(true)
    setTimeout(() => setCopiedCode(false), 1600)
  }

  return (
    <article className="overflow-hidden border-y border-slate-200/80 bg-white md:rounded-2xl md:border md:border-slate-200 md:shadow-xs">
      {/* Tầng 1: Đầu thẻ 1 dòng (Mã SO- + Copy + Khách & SĐT | Trạng thái màu) */}
      <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-3.5 py-3 md:px-5">
        <div className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1">
          <div className="inline-flex shrink-0 items-center gap-1 rounded-md bg-slate-100 px-2 py-0.5">
            <span className="font-mono text-xs font-semibold text-slate-800 sm:text-sm">
              {item.sellerOrderCode || item.returnCode}
            </span>
            <button
              type="button"
              onClick={handleCopyCode}
              className="cursor-pointer rounded p-0.5 text-slate-400 transition-colors hover:bg-blue-50 hover:text-blue-600"
              title="Sao chép mã đơn cửa hàng"
              aria-label="Sao chép mã đơn cửa hàng"
            >
              {copiedCode ? (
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
              {item.customerName || 'Khách hàng'}
            </span>
            {item.customerPhone ? (
              <span className="shrink-0 text-xs text-slate-500 tabular-nums">
                · {item.customerPhone}
              </span>
            ) : null}
          </div>
        </div>

        <span className={`shrink-0 text-xs font-semibold sm:text-sm ${statusMeta.textClass}`}>
          {statusMeta.label}
        </span>
      </div>

      {/* Tầng 2: Danh sách sản phẩm + Địa chỉ + Dải lý do hoàn tiền */}
      <div onClick={() => navigate(detailPath)} className="cursor-pointer px-3.5 md:px-5">
        {items.length > 0 ? (
          <div className="divide-y divide-slate-100">
            {visibleItems.map((product, idx) => (
              <div key={product.id ?? idx} className="flex items-start gap-3 py-3">
                <ReturnItemThumb
                  src={product.productImage}
                  alt={product.productName || 'Sản phẩm'}
                />

                <div className="min-w-0 flex-1">
                  <h3 className="line-clamp-1 text-sm font-medium text-slate-900">
                    {product.productName || 'Sản phẩm'}
                  </h3>
                  <div className="mt-1 flex items-center justify-between gap-2 text-xs text-slate-500">
                    <span className="truncate">
                      {product.variantDescription
                        ? `Phân loại: ${product.variantDescription}`
                        : 'Mặc định'}
                    </span>
                    <span className="shrink-0 font-medium text-slate-600 tabular-nums">
                      x{product.quantity ?? 1}
                    </span>
                  </div>
                  <div className="mt-2 flex items-center justify-end gap-2">
                    {product.quantity > 1 && product.unitPrice != null && (
                      <span className="text-[11px] text-slate-400 tabular-nums">
                        {formatCurrency(product.unitPrice)} / sp
                      </span>
                    )}
                    <span className="text-sm font-semibold text-slate-900 tabular-nums">
                      {formatCurrency(product.subtotal ?? product.unitPrice ?? 0)}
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
              <span className="font-mono text-xs font-semibold text-slate-800 sm:text-sm">
                {item.returnCode}
              </span>
              {item.orderCode ? (
                <span className="hidden font-mono text-xs text-slate-400 sm:inline">
                  ({item.orderCode})
                </span>
              ) : null}
            </div>
            <span className="shrink-0 text-xs font-medium text-blue-600">
              Xem yêu cầu trả hàng
            </span>
          </div>
        )}

        {item.shippingAddress ? (
          <div className="flex items-center gap-1.5 border-t border-slate-100 py-2 text-xs text-slate-500">
            <MapPin className="h-3.5 w-3.5 shrink-0 text-slate-400" aria-hidden="true" />
            <span className="truncate">{item.shippingAddress}</span>
          </div>
        ) : null}
      </div>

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

      {/* Dải lý do hoàn tiền giống ảnh mẫu */}
      <div className="flex items-center gap-1.5 border-t border-amber-100 bg-amber-50/70 px-3.5 py-2 text-xs text-amber-800 md:px-5">
        <RotateCcw className="h-3.5 w-3.5 shrink-0 text-orange-600" aria-hidden="true" />
        <span className="truncate">
          Lý do hoàn tiền:{' '}
          <strong className="font-semibold text-amber-900">
            {getReturnReasonLabel(item.reasonType)}
          </strong>
        </span>
      </div>

      {/* Tầng 3: Chân thẻ 2 dòng */}
      <div className="border-t border-slate-100 bg-white px-3.5 py-3 md:px-5">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <div className="flex flex-wrap items-center gap-1.5 text-xs text-slate-500">
            <span
              className={`inline-flex items-center gap-1.5 font-medium ${
                isRefunded ? 'text-emerald-600' : 'text-slate-600'
              }`}
            >
              <Wallet className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
              <span>
                {item.returnCode} · {statusMeta.label}
              </span>
            </span>
            {shortDateTime ? (
              <>
                <span className="text-slate-300" aria-hidden="true">
                  ·
                </span>
                <span className="text-slate-400 tabular-nums">{shortDateTime}</span>
              </>
            ) : null}
          </div>

          <div className="ml-auto flex items-baseline gap-1.5 text-right">
            <span className="text-xs text-slate-600 sm:text-sm">Số tiền hoàn:</span>
            <span className="text-base font-bold text-orange-600 tabular-nums">
              {formatCurrency(item.refundAmount ?? 0)}
            </span>
          </div>
        </div>

        <div className="mt-3 flex flex-wrap items-center justify-end gap-2">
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

export function SellerReturnsPage() {
  const [statusFilter, setStatusFilter] = useState('')
  const [searchQuery, setSearchQuery] = useState('')
  const [page, setPage] = useState(0)

  const statusCountsQuery = useQuery({
    queryKey: ['seller', 'orders', 'status-counts'],
    queryFn: async () => {
      const res = await orderApi.getSellerOrderStatusCounts()
      return res.data
    },
  })

  const {
    data: pageData,
    isLoading,
    isError,
    error,
    refetch,
    isFetching,
  } = useSellerReturnsQuery({ status: statusFilter, page, size: 10 })

  const returns = useMemo(() => pageData?.content || [], [pageData])
  const totalPages = pageData?.totalPages ?? 0

  const normalizedSearch = searchQuery.trim().toLowerCase()
  const filteredReturns = useMemo(() => {
    if (!normalizedSearch) return returns
    return returns.filter((item) => {
      if (item.returnCode?.toLowerCase().includes(normalizedSearch)) return true
      if (item.sellerOrderCode?.toLowerCase().includes(normalizedSearch)) return true
      if (item.customerName?.toLowerCase().includes(normalizedSearch)) return true
      if (item.customerPhone?.toLowerCase().includes(normalizedSearch)) return true
      return (item.items || []).some((product) =>
        product.productName?.toLowerCase().includes(normalizedSearch),
      )
    })
  }, [returns, normalizedSearch])

  return (
    <AppShell bleedMobile>
      <div className="min-h-[calc(100dvh-56px)] bg-slate-100 pb-10 md:bg-slate-50">
        {/* ĐẦU TRANG GỌN 1 DÒNG + THANH 7 TAB ĐỒNG BỘ VỚI /seller/orders */}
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

            <SellerOrderHistoryTabs
              activeTab="RETURNS"
              statusCounts={statusCountsQuery.data}
              returnCount={statusFilter ? 0 : (pageData?.totalElements ?? 0)}
              embedded
            />
          </div>
        </div>

        {/* NỘI DUNG CHÍNH: Ô TÌM KIẾM + LỌC TRẠNG THÁI TRẢ HÀNG + DANH SÁCH THẺ */}
        <div className="mx-auto max-w-[880px] md:px-4 md:pt-4">
          <div className="flex flex-col gap-2 border-b border-slate-200/80 bg-white px-3.5 py-2.5 sm:flex-row sm:items-center md:mb-4 md:border-0 md:bg-transparent md:p-0">
            <div className="relative flex-1">
              <Search
                className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-slate-400"
                aria-hidden="true"
              />
              <input
                type="text"
                value={searchQuery}
                onChange={(e) => setSearchQuery(e.target.value)}
                placeholder="Tìm theo mã đơn SO-, mã yêu cầu, tên khách hoặc sản phẩm..."
                aria-label="Tìm kiếm yêu cầu trả hàng"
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

            <div className="flex items-center gap-2 shrink-0">
              <select
                value={statusFilter}
                onChange={(e) => {
                  setStatusFilter(e.target.value)
                  setPage(0)
                }}
                aria-label="Lọc theo trạng thái yêu cầu trả hàng"
                className="h-10 flex-1 rounded-xl border border-slate-200 bg-slate-100/80 px-3 text-xs font-medium text-slate-700 outline-none transition-colors focus:border-blue-500 focus:bg-white sm:flex-none md:bg-white sm:text-sm"
              >
                {RETURN_STATUS_FILTER_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
              <Button
                type="button"
                variant="outline"
                size="icon"
                onClick={() => refetch()}
                disabled={isFetching}
                aria-label="Tải lại danh sách"
                className="h-10 w-10 shrink-0 rounded-xl border-slate-200 bg-white"
              >
                <RefreshCw
                  className={`size-4 ${isFetching ? 'animate-spin' : ''}`}
                  aria-hidden="true"
                />
              </Button>
            </div>
          </div>

          {isLoading ? (
            <div
              className="mt-2 space-y-2 md:mt-0 md:space-y-3.5"
              aria-busy="true"
              aria-label="Đang tải yêu cầu trả hàng"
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
          ) : isError ? (
            <div className="mt-2 px-3.5 md:mt-0 md:px-0">
              <Alert variant="destructive">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Không thể tải danh sách yêu cầu trả hàng</AlertTitle>
                <AlertDescription className="mt-1 flex flex-wrap items-center justify-between gap-3">
                  <span>{mapReturnErrorMessage(error)}</span>
                  <Button type="button" size="sm" variant="outline" onClick={() => refetch()}>
                    Thử lại
                  </Button>
                </AlertDescription>
              </Alert>
            </div>
          ) : filteredReturns.length === 0 ? (
            <div className="mt-2 flex flex-col items-center justify-center border-y border-slate-200/80 bg-white px-4 py-14 text-center md:mt-0 md:rounded-2xl md:border md:border-slate-200 md:shadow-xs">
              <div className="flex h-12 w-12 items-center justify-center rounded-full bg-slate-100 text-slate-400">
                <PackageOpen className="h-6 w-6" aria-hidden="true" />
              </div>
              <p className="mt-3 text-sm font-semibold text-slate-800">
                Không có yêu cầu trả hàng phù hợp
              </p>
              <p className="mt-1 text-xs text-slate-500">
                {searchQuery.trim() || statusFilter
                  ? 'Thử đổi từ khóa tìm kiếm hoặc chọn trạng thái khác.'
                  : 'Khi khách hàng gửi yêu cầu trả hàng, danh sách sẽ hiển thị tại đây.'}
              </p>
              {(searchQuery.trim() || statusFilter) && (
                <button
                  type="button"
                  onClick={() => {
                    setSearchQuery('')
                    setStatusFilter('')
                    setPage(0)
                  }}
                  className="mt-4 inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50"
                >
                  <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                  Xem tất cả yêu cầu
                </button>
              )}
            </div>
          ) : (
            <div className="mt-2 space-y-2 md:mt-0 md:space-y-3.5">
              {filteredReturns.map((item) => (
                <SellerReturnCard key={item.id} item={item} />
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
    </AppShell>
  )
}
