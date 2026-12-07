import { useState } from 'react'
import { Link } from 'react-router-dom'
import { motion } from 'framer-motion'
import {
  AlertCircle,
  ArrowRight,
  ChevronLeft,
  ChevronRight,
  RotateCcw,
  Store,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { OrderHistoryTabs } from '@/features/order/components/OrderHistoryTabs'
import { ReturnStatusBadge } from '@/features/returns/components/ReturnStatusBadge'
import { useMyReturnsQuery } from '@/features/returns/hooks/useReturns'
import {
  getReturnReasonLabel,
  mapReturnErrorMessage,
} from '@/features/returns/utils/returnFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

function ReturnRequestCard({ item }) {
  return (
    <motion.div
      initial={{ opacity: 0, y: 6 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ duration: 0.18 }}
    >
      <Card className="overflow-hidden border-border/80 shadow-sm transition-shadow hover:shadow-md">
        <CardHeader className="space-y-2.5 border-b border-border/60 bg-muted/20 px-4 py-3.5 sm:px-5">
          <div className="flex flex-wrap items-start justify-between gap-2.5">
            <div className="min-w-0 flex-1 space-y-1">
              <div className="flex flex-wrap items-center gap-2">
                <span className="flex size-6 shrink-0 items-center justify-center rounded-md bg-primary/10 text-primary">
                  <Store className="size-3.5" aria-hidden="true" />
                </span>
                <span className="truncate text-sm font-bold text-foreground">
                  {item.storeName}
                </span>
                <span className="max-w-full truncate rounded-md border border-border/70 bg-background px-1.5 py-0.5 font-mono text-[11px] font-semibold text-primary">
                  {item.returnCode}
                </span>
              </div>

              <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1 text-xs text-muted-foreground">
                <span className="inline-flex flex-wrap items-center gap-1">
                  <span>Đơn cửa hàng:</span>
                  <span className="font-mono font-medium text-foreground/90 break-all">
                    {item.sellerOrderCode}
                  </span>
                </span>
                <span aria-hidden="true" className="text-border">
                  •
                </span>
                <span className="tabular-nums">Tạo lúc: {formatDateTime(item.createdAt)}</span>
              </div>
            </div>

            <div className="shrink-0">
              <ReturnStatusBadge status={item.status} />
            </div>
          </div>
        </CardHeader>

        <CardContent className="space-y-4 px-4 py-4 sm:px-5">
          <div className="space-y-1.5 rounded-xl border border-border/60 bg-muted/20 px-3.5 py-3 text-xs">
            <p className="text-muted-foreground">
              Lý do trả hàng:{' '}
              <span className="font-semibold text-foreground">
                {getReturnReasonLabel(item.reasonType)}
              </span>
            </p>
            {item.reasonDetail && (
              <p className="line-clamp-2 break-words leading-relaxed text-muted-foreground">
                {item.reasonDetail}
              </p>
            )}
          </div>

          <div className="flex flex-col gap-3 border-t border-border/60 pt-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex flex-wrap items-baseline justify-between gap-2 sm:justify-start">
              <span className="text-xs text-muted-foreground">Số tiền hoàn:</span>
              <span className="text-base font-bold text-primary tabular-nums sm:text-lg">
                {formatCurrency(item.refundAmount)}
              </span>
            </div>

            <Button asChild variant="outline" size="sm" className="w-full sm:w-fit">
              <Link to={`/returns/${item.id}`}>
                Xem chi tiết
                <ArrowRight className="size-3.5" aria-hidden="true" />
              </Link>
            </Button>
          </div>
        </CardContent>
      </Card>
    </motion.div>
  )
}

export function CustomerReturnsPage() {
  const [page, setPage] = useState(0)
  const { data: pageData, isLoading, isError, error, refetch } = useMyReturnsQuery({
    page,
    size: 10,
  })

  const returns = pageData?.content || []
  const totalPages = pageData?.totalPages ?? 0

  return (
    <AppShell>
      <div className="space-y-5 sm:space-y-6">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div className="flex items-start gap-3">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-secondary text-primary">
              <RotateCcw className="size-5" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-xl font-bold tracking-tight text-foreground sm:text-2xl">
                Yêu cầu trả hàng / hoàn tiền
              </h1>
              <p className="mt-0.5 text-sm text-muted-foreground">
                Theo dõi tiến trình duyệt, gửi trả hàng và hoàn tiền cho các đơn đã nhận.
              </p>
            </div>
          </div>
          {pageData ? (
            <span className="inline-flex w-fit items-center rounded-full border border-border bg-muted/40 px-3 py-1 text-xs font-semibold text-foreground tabular-nums">
              Tổng cộng {pageData.totalElements} yêu cầu
            </span>
          ) : null}
        </div>

        {/* Shared Order History Tabs with Trả hàng/Hoàn tiền active */}
        <OrderHistoryTabs activeTab="RETURNS" />

        {isLoading ? (
          <div className="space-y-4" aria-busy="true" aria-label="Đang tải yêu cầu trả hàng">
            {[1, 2, 3].map((idx) => (
              <Card key={idx} className="border-border/80 shadow-sm">
                <CardHeader className="border-b border-border/60 pb-3">
                  <div className="flex items-center justify-between gap-2">
                    <Skeleton className="h-5 w-48" />
                    <Skeleton className="h-5 w-24 rounded-full" />
                  </div>
                </CardHeader>
                <CardContent className="space-y-3 pt-4">
                  <Skeleton className="h-14 w-full rounded-xl" />
                  <div className="flex items-center justify-between pt-2">
                    <Skeleton className="h-6 w-36" />
                    <Skeleton className="h-8 w-28 rounded-lg" />
                  </div>
                </CardContent>
              </Card>
            ))}
          </div>
        ) : isError ? (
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
                className="cursor-pointer"
              >
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : returns.length === 0 ? (
          <motion.div
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.2 }}
          >
            <Card className="border-border/80 shadow-sm">
              <CardContent className="flex flex-col items-center justify-center gap-4 py-16 text-center">
                <span className="flex size-16 items-center justify-center rounded-full bg-secondary text-primary">
                  <RotateCcw className="size-8" aria-hidden="true" />
                </span>
                <div className="max-w-sm space-y-1">
                  <h2 className="text-lg font-semibold text-foreground">
                    Bạn chưa có yêu cầu trả hàng nào
                  </h2>
                  <p className="text-sm text-muted-foreground">
                    Bạn có thể tạo yêu cầu trả hàng trong chi tiết đơn đã giao thành công (DELIVERED).
                  </p>
                </div>
                <Button asChild variant="outline" className="mt-1">
                  <Link to="/orders">Xem đơn mua của tôi</Link>
                </Button>
              </CardContent>
            </Card>
          </motion.div>
        ) : (
          <div className="space-y-4">
            {returns.map((item) => (
              <ReturnRequestCard key={item.id} item={item} />
            ))}

            {totalPages > 1 ? (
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
            ) : null}
          </div>
        )}
      </div>
    </AppShell>
  )
}
