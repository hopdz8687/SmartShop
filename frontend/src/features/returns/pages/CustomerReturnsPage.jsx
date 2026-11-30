import { useState } from 'react'
import { Link } from 'react-router-dom'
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
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { ReturnStatusBadge } from '@/features/returns/components/ReturnStatusBadge'
import { useMyReturnsQuery } from '@/features/returns/hooks/useReturns'
import {
  getReturnReasonLabel,
  mapReturnErrorMessage,
} from '@/features/returns/utils/returnFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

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
      <div className="space-y-6">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div className="flex items-start gap-3">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-secondary text-primary">
              <RotateCcw className="size-5" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-2xl font-bold tracking-tight text-foreground">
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

        {isLoading ? (
          <div className="space-y-4">
            {[1, 2, 3].map((idx) => (
              <Card key={idx}>
                <CardContent className="space-y-3 p-5">
                  <Skeleton className="h-5 w-44" />
                  <Skeleton className="h-4 w-2/3" />
                  <Skeleton className="h-8 w-28" />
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
              <Button type="button" size="sm" variant="outline" onClick={() => refetch()}>
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : returns.length === 0 ? (
          <Card>
            <CardContent className="flex flex-col items-center justify-center gap-3 py-16 text-center">
              <span className="flex size-14 items-center justify-center rounded-full bg-secondary text-primary">
                <RotateCcw className="size-7" aria-hidden="true" />
              </span>
              <div className="space-y-1">
                <h2 className="text-lg font-semibold text-foreground">
                  Bạn chưa có yêu cầu trả hàng nào
                </h2>
                <p className="text-sm text-muted-foreground">
                  Bạn có thể tạo yêu cầu trả hàng trong chi tiết đơn đã giao thành công (DELIVERED).
                </p>
              </div>
              <Button asChild variant="outline">
                <Link to="/orders">Xem đơn mua của tôi</Link>
              </Button>
            </CardContent>
          </Card>
        ) : (
          <div className="space-y-4">
            {returns.map((item) => (
              <Card key={item.id} className="border-border/80 shadow-sm transition-shadow hover:shadow-md">
                <CardHeader className="flex flex-col gap-2 border-b border-border/60 bg-muted/20 py-3.5 sm:flex-row sm:items-center sm:justify-between">
                  <div>
                    <CardTitle className="flex flex-wrap items-center gap-2 text-base">
                      <span className="font-mono text-primary">{item.returnCode}</span>
                      <ReturnStatusBadge status={item.status} />
                    </CardTitle>
                    <CardDescription className="mt-1 text-xs">
                      Đơn cửa hàng: <span className="font-mono">{item.sellerOrderCode}</span> • Tạo lúc:{' '}
                      {formatDateTime(item.createdAt)}
                    </CardDescription>
                  </div>

                  <div className="text-left sm:text-right">
                    <p className="text-xs text-muted-foreground">Số tiền hoàn</p>
                    <p className="text-lg font-bold text-primary tabular-nums">
                      {formatCurrency(item.refundAmount)}
                    </p>
                  </div>
                </CardHeader>

                <CardContent className="flex flex-col gap-3 pt-4 sm:flex-row sm:items-center sm:justify-between">
                  <div className="min-w-0 space-y-1 text-xs text-muted-foreground">
                    <p className="flex items-center gap-1.5 font-medium text-foreground">
                      <Store className="size-3.5 text-primary" aria-hidden="true" />
                      <span>{item.storeName}</span>
                    </p>
                    <p>
                      Lý do: <span className="font-medium text-foreground">{getReturnReasonLabel(item.reasonType)}</span>
                    </p>
                    <p className="line-clamp-1">{item.reasonDetail}</p>
                  </div>

                  <Button asChild variant="outline" size="sm" className="w-full shrink-0 sm:w-fit">
                    <Link to={`/returns/${item.id}`}>
                      Xem chi tiết
                      <ArrowRight className="size-3.5" aria-hidden="true" />
                    </Link>
                  </Button>
                </CardContent>
              </Card>
            ))}

            {totalPages > 1 ? (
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
