import { useEffect, useState } from 'react'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Loader2,
  MapPin,
  PackageCheck,
  RefreshCw,
  Search,
  Store,
  Truck,
  X,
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
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { orderApi } from '@/features/order/api/orderApi'
import {
  OrderStatusBadge,
  ShipmentStatusBadge,
} from '@/features/order/components/OrderStatusBadge'
import { TrackingCodeBadge } from '@/features/order/components/TrackingCodeBadge'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

function ConfirmDeliveryDialog({ shipment, isPending, errorMessage, onClose, onConfirm }) {
  useEffect(() => {
    if (!shipment) return undefined
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !isPending) onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [shipment, isPending, onClose])

  return (
    <AnimatePresence>
      {shipment && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="confirm-delivery-title"
        >
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            onClick={() => !isPending && onClose()}
            className="fixed inset-0 bg-slate-950/50 backdrop-blur-[2px]"
          />

          <motion.div
            initial={{ opacity: 0, scale: 0.96, y: 8 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.96, y: 8 }}
            transition={{ duration: 0.18 }}
            className="relative z-10 w-full max-w-md rounded-xl border border-border bg-card p-6 shadow-xl"
          >
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-start gap-3">
                <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-secondary text-primary">
                  <PackageCheck className="size-5" aria-hidden="true" />
                </span>
                <div>
                  <h2
                    id="confirm-delivery-title"
                    className="text-lg font-semibold text-foreground"
                  >
                    Xác nhận đã giao hàng
                  </h2>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    Đơn{' '}
                    <span className="font-mono font-semibold text-foreground">
                      {shipment.sellerOrderCode}
                    </span>{' '}
                    sẽ được cập nhật sang trạng thái DELIVERED.
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => !isPending && onClose()}
                disabled={isPending}
                aria-label="Đóng hộp thoại"
                className="rounded-md p-1 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground disabled:opacity-50"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>

            <div className="mt-4 space-y-2 rounded-lg border border-border/80 bg-muted/30 p-3.5 text-xs">
              <div className="flex justify-between gap-2">
                <span className="text-muted-foreground">Cửa hàng:</span>
                <span className="font-medium text-foreground">{shipment.storeName}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-muted-foreground">Khách nhận:</span>
                <span className="font-medium text-foreground">
                  {shipment.recipientName} • {shipment.recipientPhone}
                </span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-muted-foreground">Mã vận đơn:</span>
                <span className="font-mono text-foreground">
                  {shipment.trackingCode || 'Không có'}
                </span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-muted-foreground">ĐVVC:</span>
                <span className="text-foreground">
                  {shipment.providerName || 'Tự giao'}
                </span>
              </div>
            </div>

            {errorMessage && (
              <Alert
                variant="destructive"
                className="mt-4 border-red-200 bg-red-50 text-red-800"
              >
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertDescription className="text-xs text-current/90">
                  {errorMessage}
                </AlertDescription>
              </Alert>
            )}

            <div className="mt-5 flex flex-wrap justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={onClose}
                disabled={isPending}
                className="cursor-pointer"
              >
                Hủy bỏ
              </Button>
              <Button
                type="button"
                onClick={() => onConfirm(shipment.id)}
                disabled={isPending}
                className="cursor-pointer font-semibold"
              >
                {isPending ? (
                  <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                ) : (
                  <PackageCheck className="size-4" aria-hidden="true" />
                )}
                {isPending ? 'Đang xác nhận...' : 'Xác nhận đã giao'}
              </Button>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}

export function AdminShipmentsPage() {
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [searchInput, setSearchInput] = useState('')
  const [keyword, setKeyword] = useState('')
  const [selectedShipment, setSelectedShipment] = useState(null)
  const [dialogError, setDialogError] = useState(null)
  const [feedback, setFeedback] = useState(null)

  const shipmentsQuery = useQuery({
    queryKey: ['admin-pending-shipments', { page, size: 10, keyword }],
    queryFn: () => orderApi.getAdminPendingShipments({ page, size: 10, keyword }),
  })

  const deliverMutation = useMutation({
    mutationFn: (shipmentId) => orderApi.confirmShipmentDelivered(shipmentId),
    onMutate: () => {
      setDialogError(null)
      setFeedback(null)
    },
    onSuccess: (res) => {
      const shipment = res.data
      setSelectedShipment(null)
      setFeedback({
        type: 'success',
        message: `Đã xác nhận giao thành công đơn ${shipment.sellerOrderCode} (Shipment #${shipment.id}).`,
      })
      queryClient.invalidateQueries({ queryKey: ['admin-pending-shipments'] })
      queryClient.invalidateQueries({ queryKey: ['admin-pending-payments'] })
    },
    onError: (err) => {
      setDialogError(
        err?.message || 'Không thể xác nhận giao hàng cho Shipment này.',
      )
    },
  })

  const pageData = shipmentsQuery.data?.data
  const items = pageData?.content || []
  const totalPages = pageData?.totalPages ?? 0
  const totalElements = pageData?.totalElements ?? 0

  const handleSearchSubmit = (e) => {
    e.preventDefault()
    setPage(0)
    setKeyword(searchInput.trim())
  }

  const handleClearSearch = () => {
    setSearchInput('')
    setKeyword('')
    setPage(0)
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex items-start gap-3">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-secondary text-primary">
              <Truck className="size-5" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-2xl font-bold tracking-tight text-foreground">
                Quản lý giao hàng (Admin)
              </h1>
              <p className="mt-0.5 text-sm text-muted-foreground">
                Danh sách các đơn hàng đang vận chuyển chờ xác nhận giao thành công
                (DELIVERED).
              </p>
            </div>
          </div>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => shipmentsQuery.refetch()}
            disabled={shipmentsQuery.isFetching}
            className="cursor-pointer gap-1.5"
          >
            <RefreshCw
              className={`size-4 ${shipmentsQuery.isFetching ? 'animate-spin' : ''}`}
              aria-hidden="true"
            />
            Làm mới
          </Button>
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
                <AlertTitle>Xác nhận thành công</AlertTitle>
                <AlertDescription className="text-current/90">
                  {feedback.message}
                </AlertDescription>
              </Alert>
            </motion.div>
          )}
        </AnimatePresence>

        <Card className="border-border/80 shadow-sm">
          <CardHeader className="border-b border-border/60">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-center gap-2.5">
                <span className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-secondary text-primary">
                  <Truck className="size-5" aria-hidden="true" />
                </span>
                <div>
                  <CardTitle className="text-lg">Đơn hàng đang giao</CardTitle>
                  <CardDescription>
                    {shipmentsQuery.isLoading
                      ? 'Đang tải danh sách...'
                      : `${totalElements} đơn hàng chờ xác nhận giao`}
                  </CardDescription>
                </div>
              </div>

              <form
                onSubmit={handleSearchSubmit}
                className="flex w-full items-center gap-2 sm:w-auto"
              >
                <div className="relative flex-1 sm:w-64">
                  <Search
                    className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
                    aria-hidden="true"
                  />
                  <Input
                    value={searchInput}
                    onChange={(e) => setSearchInput(e.target.value)}
                    placeholder="Tìm theo mã đơn..."
                    aria-label="Tìm theo mã đơn"
                    className="pl-9 pr-8"
                  />
                  {searchInput && (
                    <button
                      type="button"
                      onClick={handleClearSearch}
                      aria-label="Xóa từ khóa tìm kiếm"
                      className="absolute top-1/2 right-2.5 -translate-y-1/2 text-muted-foreground hover:text-foreground"
                    >
                      <X className="size-3.5" aria-hidden="true" />
                    </button>
                  )}
                </div>
                <Button type="submit" variant="secondary" className="cursor-pointer">
                  Tìm
                </Button>
              </form>
            </div>
          </CardHeader>

          <CardContent className="pt-4">
            {shipmentsQuery.isLoading ? (
              <div className="space-y-3">
                {[1, 2, 3].map((i) => (
                  <div
                    key={i}
                    className="space-y-2 rounded-xl border border-border/70 p-4"
                  >
                    <div className="flex items-center justify-between">
                      <Skeleton className="h-5 w-44" />
                      <Skeleton className="h-8 w-36" />
                    </div>
                    <Skeleton className="h-4 w-3/4" />
                    <Skeleton className="h-4 w-1/2" />
                  </div>
                ))}
              </div>
            ) : shipmentsQuery.isError ? (
              <Alert
                variant="destructive"
                className="border-red-200 bg-red-50 text-red-800"
              >
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Không thể tải danh sách giao hàng</AlertTitle>
                <AlertDescription className="mt-1 flex flex-wrap items-center justify-between gap-3 text-current/90">
                  <span>
                    {shipmentsQuery.error?.message ||
                      'Đã xảy ra lỗi khi tải danh sách đơn đang giao.'}
                  </span>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => shipmentsQuery.refetch()}
                    className="cursor-pointer bg-white"
                  >
                    Thử lại
                  </Button>
                </AlertDescription>
              </Alert>
            ) : items.length === 0 ? (
              <div className="flex flex-col items-center justify-center gap-2 py-12 text-center">
                <span className="flex size-12 items-center justify-center rounded-full bg-secondary text-primary">
                  <PackageCheck className="size-6" aria-hidden="true" />
                </span>
                <p className="text-sm font-medium text-foreground">
                  {keyword
                    ? `Không tìm thấy đơn đang giao khớp với "${keyword}"`
                    : 'Không có đơn hàng nào đang chờ xác nhận giao'}
                </p>
                <p className="max-w-sm text-xs text-muted-foreground">
                  {keyword
                    ? 'Thử xóa bộ lọc tìm kiếm hoặc kiểm tra lại mã Seller Order.'
                    : 'Các đơn hàng sau khi Seller gửi hàng (SHIPPED) sẽ xuất hiện tại đây.'}
                </p>
              </div>
            ) : (
              <div className="space-y-3">
                {items.map((item) => (
                  <div
                    key={item.id}
                    className="flex flex-col justify-between gap-4 rounded-xl border border-border/80 bg-card p-4 transition-colors hover:border-primary/30 sm:flex-row sm:items-center"
                  >
                    <div className="min-w-0 flex-1 space-y-2">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono text-sm font-semibold text-primary">
                          {item.sellerOrderCode}
                        </span>
                        <span className="rounded-md border border-border bg-muted/40 px-2 py-0.5 font-mono text-[11px] font-medium text-muted-foreground">
                          Shipment #{item.id}
                        </span>
                        <ShipmentStatusBadge status={item.shipmentStatus} />
                        <OrderStatusBadge status={item.sellerOrderStatus} />
                      </div>

                      <div className="grid gap-1.5 text-xs text-muted-foreground sm:grid-cols-2">
                        <p className="flex items-center gap-1.5">
                          <Store className="size-3.5 shrink-0 text-primary" aria-hidden="true" />
                          <span className="truncate font-medium text-foreground">
                            {item.storeName}
                          </span>
                        </p>
                        <p>
                          Khách nhận:{' '}
                          <span className="font-medium text-foreground">
                            {item.recipientName}
                          </span>{' '}
                          • {item.recipientPhone}
                        </p>
                        <div className="flex flex-wrap items-center gap-1.5">
                          <span>Mã vận đơn:</span>
                          {item.trackingCode ? (
                            <TrackingCodeBadge trackingCode={item.trackingCode} />
                          ) : (
                            <span className="font-mono text-foreground">Không có</span>
                          )}
                          {item.providerName ? <span>({item.providerName})</span> : null}
                        </div>
                        <p className="tabular-nums">
                          Ngày gửi: {formatDateTime(item.shippedAt)}
                        </p>
                      </div>

                      {item.note ? (
                        <p className="rounded-md bg-muted/40 px-2.5 py-1.5 text-xs text-muted-foreground">
                          Ghi chú: {item.note}
                        </p>
                      ) : null}

                      <p className="flex items-start gap-1.5 text-xs text-muted-foreground">
                        <MapPin className="mt-0.5 size-3.5 shrink-0" aria-hidden="true" />
                        <span className="line-clamp-1">
                          {[
                            item.shippingAddress,
                            item.shippingWard,
                            item.shippingDistrict,
                            item.shippingProvince,
                          ]
                            .filter(Boolean)
                            .join(', ')}
                        </span>
                      </p>
                    </div>

                    <div className="flex shrink-0 items-center justify-end">
                      <Button
                        type="button"
                        onClick={() => {
                          setDialogError(null)
                          setSelectedShipment(item)
                        }}
                        className="w-full cursor-pointer font-semibold sm:w-auto"
                      >
                        <PackageCheck className="size-4" aria-hidden="true" />
                        Xác nhận đã giao
                      </Button>
                    </div>
                  </div>
                ))}
              </div>
            )}

            {totalPages > 1 && (
              <div className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-border/60 pt-4 text-xs text-muted-foreground">
                <span className="tabular-nums">
                  Trang {page + 1} / {totalPages} ({totalElements} đơn)
                </span>
                <div className="flex items-center gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={page === 0 || shipmentsQuery.isFetching}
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
                    disabled={page + 1 >= totalPages || shipmentsQuery.isFetching}
                    onClick={() => setPage((p) => p + 1)}
                    className="cursor-pointer"
                  >
                    Sau
                    <ChevronRight className="size-4" aria-hidden="true" />
                  </Button>
                </div>
              </div>
            )}
          </CardContent>
        </Card>
      </div>

      <ConfirmDeliveryDialog
        shipment={selectedShipment}
        isPending={deliverMutation.isPending}
        errorMessage={dialogError}
        onClose={() => {
          setDialogError(null)
          setSelectedShipment(null)
        }}
        onConfirm={(id) => deliverMutation.mutate(id)}
      />
    </AppShell>
  )
}
