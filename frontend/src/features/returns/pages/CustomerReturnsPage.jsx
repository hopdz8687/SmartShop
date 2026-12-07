import { useMemo, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  AlertCircle,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  ChevronUp,
  ClipboardList,
  Package,
  PackageOpen,
  RotateCcw,
  Search,
  Store,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { OrderHistoryTabs } from '@/features/order/components/OrderHistoryTabs'
import { useMyReturnsQuery } from '@/features/returns/hooks/useReturns'
import {
  getReturnReasonLabel,
  mapReturnErrorMessage,
} from '@/features/returns/utils/returnFormatters'

const INITIAL_VISIBLE_ITEMS = 2

const RETURN_STATUS_TEXT_MAP = {
  REQUESTED: { label: 'Chờ duyệt', textClass: 'text-amber-600' },
  APPROVED: { label: 'Đã duyệt hoàn', textClass: 'text-blue-600' },
  REJECTED: { label: 'Đã từ chối', textClass: 'text-rose-600' },
  DISPUTED: { label: 'Đang khiếu nại', textClass: 'text-orange-600' },
  RETURN_SHIPPED: { label: 'Đang gửi hàng hoàn', textClass: 'text-blue-600' },
  RETURN_RECEIVED: { label: 'Đã nhận hàng hoàn', textClass: 'text-blue-600' },
  REFUNDED: { label: 'Đã hoàn tiền', textClass: 'text-emerald-600' },
  CANCELLED: { label: 'Đã hủy yêu cầu', textClass: 'text-rose-600' },
}

function formatShortReturnDate(isoString) {
  if (!isoString) return ''
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return ''
  return date.toLocaleDateString('vi-VN', {
    day: 'numeric',
    month: 'numeric',
    year: '2-digit',
  })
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

function ReturnRequestCard({ item }) {
  const navigate = useNavigate()
  const [itemsExpanded, setItemsExpanded] = useState(false)

  const statusMeta = RETURN_STATUS_TEXT_MAP[item.status] || {
    label: item.status || 'Đang xử lý',
    textClass: 'text-slate-600',
  }
  const shortDate = formatShortReturnDate(item.createdAt)
  const detailPath = `/returns/${item.id}`

  const orderItems = item.items || []
  const hasMoreItems = orderItems.length > INITIAL_VISIBLE_ITEMS
  const visibleItems =
    hasMoreItems && !itemsExpanded ? orderItems.slice(0, INITIAL_VISIBLE_ITEMS) : orderItems
  const hiddenCount = orderItems.length - INITIAL_VISIBLE_ITEMS

  return (
    <article className="overflow-hidden border-y border-slate-200/80 bg-white md:rounded-2xl md:border md:border-slate-200 md:shadow-xs">
      {/* Tầng 1: Đầu thẻ đúng 1 dòng duy nhất */}
      <div className="flex items-center justify-between gap-3 border-b border-slate-100 px-3.5 py-3 md:px-5">
        <div className="flex min-w-0 items-center gap-2">
          <Store className="h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />
          <span className="truncate text-sm font-semibold text-slate-900">
            {item.storeName}
          </span>
        </div>

        <span className={`shrink-0 text-xs font-semibold sm:text-sm ${statusMeta.textClass}`}>
          {statusMeta.label}
        </span>
      </div>

      {/* Tầng 2: Danh sách sản phẩm từ OrderItem (hoặc fallback lý do trả hàng nếu rỗng) */}
      {orderItems.length > 0 ? (
        <>
          <div
            onClick={() => navigate(detailPath)}
            className="cursor-pointer divide-y divide-slate-100 px-3.5 transition-colors hover:bg-slate-50/50 md:px-5"
          >
            {visibleItems.map((productItem) => (
              <div key={productItem.id} className="flex items-start gap-3 py-3">
                <ReturnItemThumb
                  src={productItem.productImage}
                  alt={productItem.productName}
                />

                <div className="min-w-0 flex-1">
                  <h3 className="line-clamp-1 text-sm font-medium text-slate-900">
                    {productItem.productName}
                  </h3>

                  <div className="mt-1 flex items-center justify-between gap-2 text-xs text-slate-500">
                    <span className="truncate">
                      {productItem.variantDescription
                        ? `Phân loại: ${productItem.variantDescription}`
                        : 'Mặc định'}
                    </span>
                    <span className="shrink-0 font-medium text-slate-600 tabular-nums">
                      x{productItem.quantity}
                    </span>
                  </div>

                  <div className="mt-2 flex items-center justify-end gap-2">
                    {productItem.quantity > 1 && productItem.unitPrice != null && (
                      <span className="text-[11px] text-slate-400 tabular-nums">
                        {formatCurrency(productItem.unitPrice)} / sp
                      </span>
                    )}
                    <span className="text-sm font-semibold text-slate-900 tabular-nums">
                      {formatCurrency(productItem.subtotal)}
                    </span>
                  </div>
                </div>
              </div>
            ))}
          </div>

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

          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 bg-slate-50/80 px-3.5 py-2 text-xs text-slate-600 md:px-5">
            <span className="truncate">
              Lý do: <span className="font-medium text-slate-700">{getReturnReasonLabel(item.reasonType)}</span>
            </span>
            {item.returnCode && (
              <span className="shrink-0 font-mono text-[11px] text-slate-400">
                {item.returnCode}
              </span>
            )}
          </div>
        </>
      ) : (
        <div
          onClick={() => navigate(detailPath)}
          className="cursor-pointer space-y-1 px-3.5 py-3 transition-colors hover:bg-slate-50/50 md:px-5"
        >
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
            <p className="font-medium text-slate-800">
              Lý do: <span className="font-semibold">{getReturnReasonLabel(item.reasonType)}</span>
            </p>
            {item.returnCode && (
              <span className="font-mono text-[11px] text-slate-400">
                {item.returnCode}
              </span>
            )}
          </div>
          {item.reasonDetail && (
            <p className="line-clamp-2 break-words text-xs leading-relaxed text-slate-500">
              {item.reasonDetail}
            </p>
          )}
        </div>
      )}

      {/* Tầng 3: Chân thẻ 2 dòng căn phải chuẩn Shopee */}
      <div className="border-t border-slate-100 bg-white px-3.5 py-3 md:px-5">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <span className="text-xs text-slate-400 tabular-nums">
            {shortDate}
            {shortDate && item.sellerOrderCode ? ' · ' : ''}
            {item.sellerOrderCode || ''}
          </span>

          <div className="ml-auto flex items-baseline gap-1.5 text-right">
            <span className="text-xs text-slate-600 sm:text-sm">Số tiền hoàn:</span>
            <span className="text-base font-bold text-blue-600 tabular-nums">
              {formatCurrency(item.refundAmount)}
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

export function CustomerReturnsPage() {
  const [page, setPage] = useState(0)
  const [searchQuery, setSearchQuery] = useState('')
  const { data: pageData, isLoading, isError, error, refetch } = useMyReturnsQuery({
    page,
    size: 10,
  })

  const returns = useMemo(() => pageData?.content || [], [pageData])
  const totalPages = pageData?.totalPages ?? 0

  const normalizedSearch = searchQuery.trim().toLowerCase()
  const filteredReturns = useMemo(() => {
    if (!normalizedSearch) return returns
    return returns.filter((item) => {
      if (item.storeName?.toLowerCase().includes(normalizedSearch)) return true
      if (item.returnCode?.toLowerCase().includes(normalizedSearch)) return true
      if (item.sellerOrderCode?.toLowerCase().includes(normalizedSearch)) return true
      if (item.orderCode?.toLowerCase().includes(normalizedSearch)) return true
      if (item.reasonDetail?.toLowerCase().includes(normalizedSearch)) return true
      if (getReturnReasonLabel(item.reasonType).toLowerCase().includes(normalizedSearch)) {
        return true
      }
      return (item.items || []).some((it) =>
        it.productName?.toLowerCase().includes(normalizedSearch),
      )
    })
  }, [returns, normalizedSearch])

  return (
    <AppShell bleedMobile>
      <div className="min-h-[calc(100dvh-56px)] bg-slate-100 pb-10 md:bg-slate-50">
        {/* ĐẦU TRANG GỌN 1 DÒNG + THANH 7 TAB ĐỒNG BỘ VỚI /orders */}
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

            <OrderHistoryTabs activeTab="RETURNS" embedded />
          </div>
        </div>

        {/* NỘI DUNG CHÍNH: Ô TÌM KIẾM + DANH SÁCH THẺ TRẢ HÀNG */}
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
                placeholder="Tìm theo tên shop, mã đơn, mã trả hàng hoặc tên sản phẩm..."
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
          </div>

          {isLoading ? (
            <div className="mt-2 space-y-2 md:mt-0 md:space-y-3.5" aria-busy="true" aria-label="Đang tải yêu cầu trả hàng">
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
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => refetch()}
                    className="cursor-pointer bg-white"
                  >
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
                {searchQuery.trim()
                  ? 'Không tìm thấy yêu cầu trả hàng nào'
                  : 'Bạn chưa có yêu cầu trả hàng nào'}
              </p>
              <p className="mt-1 max-w-sm text-xs text-slate-500">
                {searchQuery.trim()
                  ? 'Thử đổi từ khóa tìm kiếm hoặc xem toàn bộ danh sách.'
                  : 'Bạn có thể tạo yêu cầu trả hàng trong chi tiết đơn đã giao thành công.'}
              </p>
              {searchQuery.trim() ? (
                <button
                  type="button"
                  onClick={() => setSearchQuery('')}
                  className="mt-4 inline-flex cursor-pointer items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-medium text-slate-700 transition-colors hover:bg-slate-50"
                >
                  <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
                  Xem tất cả yêu cầu
                </button>
              ) : (
                <Button asChild variant="outline" className="mt-4 bg-white">
                  <Link to="/orders">Xem đơn mua của tôi</Link>
                </Button>
              )}
            </div>
          ) : (
            <div className="mt-2 space-y-2 md:mt-0 md:space-y-3.5">
              {filteredReturns.map((item) => (
                <ReturnRequestCard key={item.id} item={item} />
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
