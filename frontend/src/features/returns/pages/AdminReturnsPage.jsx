import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  AlertCircle,
  ArrowRight,
  ChevronLeft,
  ChevronRight,
  RefreshCw,
  RotateCcw,
  Search,
  Store,
  User as UserIcon,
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
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { ReturnStatusBadge } from '@/features/returns/components/ReturnStatusBadge'
import { useAdminReturnsQuery } from '@/features/returns/hooks/useReturns'
import {
  getReturnReasonLabel,
  mapReturnErrorMessage,
  RETURN_STATUS_FILTER_OPTIONS,
} from '@/features/returns/utils/returnFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

export function AdminReturnsPage() {
  const [statusFilter, setStatusFilter] = useState('')
  const [searchInput, setSearchInput] = useState('')
  const [debouncedKeyword, setDebouncedKeyword] = useState('')
  const [page, setPage] = useState(0)

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedKeyword(searchInput.trim())
      setPage(0)
    }, 300)
    return () => window.clearTimeout(timer)
  }, [searchInput])

  const {
    data: pageData,
    isLoading,
    isError,
    error,
    refetch,
    isFetching,
  } = useAdminReturnsQuery({
    status: statusFilter,
    keyword: debouncedKeyword,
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
                Quản lý đổi trả & hoàn tiền (Admin)
              </h1>
              <p className="mt-0.5 text-sm text-muted-foreground">
                Giải quyết tranh chấp, xác nhận nhận hàng thay thế và xác nhận hoàn tiền COD.
              </p>
            </div>
          </div>

          {pageData ? (
            <span className="inline-flex w-fit items-center rounded-full border border-border bg-muted/40 px-3 py-1 text-xs font-semibold text-foreground tabular-nums">
              Tổng {pageData.totalElements} yêu cầu
            </span>
          ) : null}
        </div>

        <Card>
          <CardContent className="p-4">
            <div className="grid grid-cols-1 gap-3 md:grid-cols-12">
              <div className="relative md:col-span-6">
                <Search
                  className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
                  aria-hidden="true"
                />
                <Input
                  value={searchInput}
                  onChange={(e) => setSearchInput(e.target.value)}
                  placeholder="Tìm theo mã yêu cầu, mã đơn cửa hàng hoặc tên cửa hàng..."
                  aria-label="Tìm kiếm yêu cầu trả hàng"
                  className="pl-9"
                />
              </div>

              <div className="md:col-span-5">
                <select
                  value={statusFilter}
                  onChange={(e) => {
                    setStatusFilter(e.target.value)
                    setPage(0)
                  }}
                  aria-label="Lọc theo trạng thái"
                  className="flex h-10 w-full rounded-md border border-input bg-background px-3 py-2 text-sm text-foreground outline-none focus-visible:border-ring"
                >
                  {RETURN_STATUS_FILTER_OPTIONS.map((opt) => (
                    <option key={opt.value || 'ALL'} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
              </div>

              <div className="flex justify-end md:col-span-1">
                <Button
                  type="button"
                  variant="outline"
                  size="icon"
                  onClick={() => refetch()}
                  disabled={isFetching}
                  aria-label="Tải lại danh sách"
                >
                  <RefreshCw
                    className={`size-4 ${isFetching ? 'animate-spin' : ''}`}
                    aria-hidden="true"
                  />
                </Button>
              </div>
            </div>
          </CardContent>
        </Card>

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
              <RotateCcw className="size-10 text-muted-foreground/50" aria-hidden="true" />
              <div className="space-y-1">
                <h2 className="text-base font-semibold text-foreground">
                  Không có yêu cầu trả hàng phù hợp
                </h2>
                <p className="text-sm text-muted-foreground">
                  Thử thay đổi bộ lọc trạng thái hoặc từ khóa tìm kiếm.
                </p>
              </div>
              {statusFilter || debouncedKeyword ? (
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => {
                    setStatusFilter('')
                    setSearchInput('')
                    setDebouncedKeyword('')
                    setPage(0)
                  }}
                >
                  Xóa bộ lọc
                </Button>
              ) : null}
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
                      Đơn <span className="font-mono">{item.sellerOrderCode}</span> • Tạo lúc:{' '}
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
                    <div className="flex flex-wrap items-center gap-3 text-foreground">
                      <span className="flex items-center gap-1 font-medium">
                        <Store className="size-3.5 text-primary" aria-hidden="true" />
                        {item.storeName}
                      </span>
                      <span className="flex items-center gap-1">
                        <UserIcon className="size-3.5 text-muted-foreground" aria-hidden="true" />
                        {item.customerName}
                      </span>
                    </div>
                    <p>
                      Lý do: <span className="font-medium text-foreground">{getReturnReasonLabel(item.reasonType)}</span>
                    </p>
                  </div>

                  <Button asChild variant="outline" size="sm" className="w-full shrink-0 sm:w-fit">
                    <Link to={`/admin/returns/${item.id}`}>
                      Xem & Xử lý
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
