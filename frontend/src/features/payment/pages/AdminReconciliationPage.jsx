import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  AlertCircle,
  ArrowRight,
  ChevronLeft,
  ChevronRight,
  CreditCard,
  RefreshCw,
  Scale,
  Search,
  Wallet,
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
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import {
  ReconciliationOutcomeBadge,
  TransactionStatusBadge,
} from '@/features/payment/components/ReconciliationStatusBadge'
import { useReconciliationListQuery } from '@/features/payment/hooks/useReconciliation'
import {
  mapReconciliationErrorMessage,
  TRANSACTION_STATUS_FILTER_OPTIONS,
  TRANSACTION_STATUS_META,
} from '@/features/payment/utils/reconciliationFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

export function AdminReconciliationPage() {
  const [statusFilter, setStatusFilter] = useState('RECONCILIATION_REQUIRED')
  const [searchInput, setSearchInput] = useState('')
  const [debouncedKeyword, setDebouncedKeyword] = useState('')
  const [orderIdInput, setOrderIdInput] = useState('')
  const [debouncedOrderId, setDebouncedOrderId] = useState('')
  const [page, setPage] = useState(0)

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedKeyword(searchInput.trim())
      setPage(0)
    }, 300)
    return () => window.clearTimeout(timer)
  }, [searchInput])

  useEffect(() => {
    const timer = window.setTimeout(() => {
      const cleaned = orderIdInput.trim()
      setDebouncedOrderId(/^\d+$/.test(cleaned) ? cleaned : '')
      setPage(0)
    }, 300)
    return () => window.clearTimeout(timer)
  }, [orderIdInput])

  const {
    data: pageData,
    isLoading,
    isError,
    error,
    refetch,
    isFetching,
  } = useReconciliationListQuery({
    status: statusFilter,
    orderId: debouncedOrderId ? Number(debouncedOrderId) : undefined,
    keyword: debouncedKeyword || undefined,
    page,
    size: 10,
  })

  const transactions = useMemo(() => pageData?.content || [], [pageData])
  const totalElements = pageData?.totalElements ?? 0
  const totalPages = pageData?.totalPages ?? 0

  const currentPageAmount = useMemo(
    () => transactions.reduce((sum, tx) => sum + Number(tx.amount || 0), 0),
    [transactions],
  )

  const activeStatusLabel =
    TRANSACTION_STATUS_META[statusFilter]?.label || statusFilter

  const hasCustomFilter =
    statusFilter !== 'RECONCILIATION_REQUIRED' ||
    Boolean(searchInput.trim()) ||
    Boolean(orderIdInput.trim())

  const handleResetFilters = () => {
    setStatusFilter('RECONCILIATION_REQUIRED')
    setSearchInput('')
    setDebouncedKeyword('')
    setOrderIdInput('')
    setDebouncedOrderId('')
    setPage(0)
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
          <div className="flex items-start gap-3">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-secondary text-primary">
              <Scale className="size-5" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-2xl font-bold tracking-tight text-foreground">
                Đối soát thanh toán VNPay
              </h1>
              <p className="mt-0.5 text-sm text-muted-foreground">
                Kiểm tra các giao dịch cần đối soát thủ công, đối chiếu bằng chứng cổng VNPay và
                cập nhật kết quả xử lý.
              </p>
            </div>
          </div>

          <Button
            type="button"
            variant="outline"
            onClick={() => refetch()}
            disabled={isFetching}
            className="cursor-pointer self-start sm:self-auto"
          >
            <RefreshCw
              className={`mr-2 size-4 ${isFetching ? 'animate-spin' : ''}`}
              aria-hidden="true"
            />
            Làm mới
          </Button>
        </div>

        {/* Summary KPI Cards */}
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
          <Card className="border-border shadow-xs">
            <CardContent className="flex items-center justify-between p-4">
              <div>
                <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">
                  Tổng giao dịch ({activeStatusLabel})
                </p>
                <p className="mt-1 text-2xl font-bold text-foreground tabular-nums">
                  {isLoading ? '—' : totalElements}
                </p>
              </div>
              <span className="flex size-10 items-center justify-center rounded-lg bg-secondary text-primary">
                <CreditCard className="size-5" aria-hidden="true" />
              </span>
            </CardContent>
          </Card>

          <Card className="border-border shadow-xs">
            <CardContent className="flex items-center justify-between p-4">
              <div>
                <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">
                  Tổng tiền trang hiện tại
                </p>
                <p className="mt-1 text-2xl font-bold text-foreground tabular-nums">
                  {isLoading ? '—' : formatCurrency(currentPageAmount)}
                </p>
              </div>
              <span className="flex size-10 items-center justify-center rounded-lg bg-emerald-50 text-emerald-700">
                <Wallet className="size-5" aria-hidden="true" />
              </span>
            </CardContent>
          </Card>

          <Card className="border-border shadow-xs">
            <CardContent className="flex items-center justify-between p-4">
              <div>
                <p className="text-xs font-medium uppercase tracking-wide text-muted-foreground">
                  Bộ lọc đang áp dụng
                </p>
                <div className="mt-1.5">
                  <TransactionStatusBadge status={statusFilter} />
                </div>
              </div>
              {hasCustomFilter && (
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  onClick={handleResetFilters}
                  className="cursor-pointer text-xs text-primary"
                >
                  Đặt lại
                </Button>
              )}
            </CardContent>
          </Card>
        </div>

        {/* Filters */}
        <Card className="border-border shadow-xs">
          <CardContent className="grid grid-cols-1 gap-4 p-4 sm:grid-cols-2 lg:grid-cols-4">
            <div className="space-y-1.5">
              <Label htmlFor="reconcile-status-filter" className="text-xs font-medium">
                Trạng thái giao dịch
              </Label>
              <select
                id="reconcile-status-filter"
                value={statusFilter}
                onChange={(e) => {
                  setStatusFilter(e.target.value)
                  setPage(0)
                }}
                className="flex h-9 w-full cursor-pointer rounded-lg border border-input bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              >
                {TRANSACTION_STATUS_FILTER_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div className="space-y-1.5 lg:col-span-2">
              <Label htmlFor="reconcile-keyword-input" className="text-xs font-medium">
                Tìm theo mã giao dịch (txnRef) hoặc mã đơn (orderCode)
              </Label>
              <div className="relative">
                <Search
                  className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-muted-foreground"
                  aria-hidden="true"
                />
                <Input
                  id="reconcile-keyword-input"
                  value={searchInput}
                  onChange={(e) => setSearchInput(e.target.value)}
                  placeholder="VD: VNP2026... hoặc ORD-..."
                  className="pl-9"
                />
              </div>
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="reconcile-order-id-input" className="text-xs font-medium">
                Lọc theo Order ID
              </Label>
              <Input
                id="reconcile-order-id-input"
                type="text"
                inputMode="numeric"
                value={orderIdInput}
                onChange={(e) => setOrderIdInput(e.target.value.replace(/[^\d]/g, ''))}
                placeholder="VD: 123"
              />
            </div>
          </CardContent>
        </Card>

        {/* Data Table / States */}
        <Card className="border-border shadow-xs">
          <CardHeader className="border-b border-border/70 pb-4">
            <CardTitle className="text-base font-semibold">Danh sách giao dịch VNPay</CardTitle>
            <CardDescription>
              Ưu tiên hiển thị các giao dịch ở trạng thái{' '}
              <span className="font-mono text-xs font-semibold">RECONCILIATION_REQUIRED</span>.
            </CardDescription>
          </CardHeader>

          <CardContent className="p-0">
            {isLoading ? (
              <div className="space-y-3 p-6">
                {Array.from({ length: 5 }).map((_, idx) => (
                  <Skeleton key={idx} className="h-14 w-full rounded-lg" />
                ))}
              </div>
            ) : isError ? (
              <div className="p-6">
                <Alert variant="destructive">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertTitle>Không thể tải danh sách giao dịch</AlertTitle>
                  <AlertDescription className="mt-1 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                    <span>{mapReconciliationErrorMessage(error)}</span>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => refetch()}
                      className="cursor-pointer self-start bg-background"
                    >
                      Thử lại
                    </Button>
                  </AlertDescription>
                </Alert>
              </div>
            ) : transactions.length === 0 ? (
              <div className="flex flex-col items-center justify-center px-6 py-14 text-center">
                <span className="flex size-12 items-center justify-center rounded-full bg-muted text-muted-foreground">
                  <Scale className="size-6" aria-hidden="true" />
                </span>
                <h3 className="mt-3 text-base font-semibold text-foreground">
                  Không có giao dịch nào phù hợp
                </h3>
                <p className="mt-1 max-w-md text-sm text-muted-foreground">
                  Không tìm thấy giao dịch VNPay nào ở trạng thái {activeStatusLabel} với bộ lọc
                  hiện tại.
                </p>
                {hasCustomFilter && (
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={handleResetFilters}
                    className="mt-4 cursor-pointer"
                  >
                    Xóa bộ lọc
                  </Button>
                )}
              </div>
            ) : (
              <>
                {/* Desktop Table */}
                <div className="hidden overflow-x-auto md:block">
                  <table className="w-full border-collapse text-left text-sm">
                    <thead>
                      <tr className="border-b border-border bg-muted/40 text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                        <th className="px-4 py-3">Mã giao dịch (txnRef)</th>
                        <th className="px-4 py-3">Đơn hàng / Khách hàng</th>
                        <th className="px-4 py-3 text-right">Số tiền</th>
                        <th className="px-4 py-3">Trạng thái</th>
                        <th className="px-4 py-3">Cổng VNPay</th>
                        <th className="px-4 py-3">Thời gian tạo</th>
                        <th className="px-4 py-3 text-right">Thao tác</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-border">
                      {transactions.map((tx) => (
                        <tr key={tx.id} className="transition-colors hover:bg-muted/30">
                          <td className="px-4 py-3.5 align-top">
                            <p className="font-mono text-xs font-semibold text-foreground">
                              {tx.txnRef}
                            </p>
                            <p className="mt-0.5 text-xs text-muted-foreground">ID #{tx.id}</p>
                          </td>
                          <td className="px-4 py-3.5 align-top">
                            <p className="font-medium text-foreground">
                              {tx.orderCode}{' '}
                              <span className="text-xs text-muted-foreground">
                                (#{tx.orderId})
                              </span>
                            </p>
                            <p className="mt-0.5 text-xs text-muted-foreground">
                              {tx.customerEmail}
                            </p>
                          </td>
                          <td className="px-4 py-3.5 text-right align-top font-semibold text-foreground tabular-nums">
                            {formatCurrency(tx.amount)}
                          </td>
                          <td className="px-4 py-3.5 align-top">
                            <div className="flex flex-col items-start gap-1">
                              <TransactionStatusBadge status={tx.status} />
                              {tx.reconciliationOutcome && tx.reconciliationOutcome !== 'NONE' && (
                                <ReconciliationOutcomeBadge outcome={tx.reconciliationOutcome} />
                              )}
                            </div>
                          </td>
                          <td className="px-4 py-3.5 align-top text-xs text-muted-foreground">
                            <p className="font-mono text-foreground">
                              {tx.gatewayTransactionNo || '—'}
                            </p>
                            <p className="mt-0.5">
                              {tx.bankCode ? `${tx.bankCode} · ` : ''}
                              {tx.gatewayResponseCode ? `Code: ${tx.gatewayResponseCode}` : '—'}
                            </p>
                          </td>
                          <td className="px-4 py-3.5 align-top text-xs text-muted-foreground tabular-nums">
                            {formatDateTime(tx.createdAt)}
                          </td>
                          <td className="px-4 py-3.5 text-right align-top">
                            <Button asChild size="sm" variant="outline" className="cursor-pointer">
                              <Link to={`/admin/payments/transactions/${tx.id}`}>
                                Chi tiết
                                <ArrowRight className="ml-1.5 size-3.5" aria-hidden="true" />
                              </Link>
                            </Button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>

                {/* Mobile Card List */}
                <div className="divide-y divide-border md:hidden">
                  {transactions.map((tx) => (
                    <div key={tx.id} className="space-y-3 p-4">
                      <div className="flex items-start justify-between gap-2">
                        <div>
                          <p className="font-mono text-xs font-semibold text-foreground">
                            {tx.txnRef}
                          </p>
                          <p className="mt-0.5 text-xs text-muted-foreground">
                            {tx.orderCode} (#{tx.orderId}) · {tx.customerEmail}
                          </p>
                        </div>
                        <p className="text-sm font-bold text-foreground tabular-nums">
                          {formatCurrency(tx.amount)}
                        </p>
                      </div>

                      <div className="flex flex-wrap items-center gap-1.5">
                        <TransactionStatusBadge status={tx.status} />
                        {tx.reconciliationOutcome && tx.reconciliationOutcome !== 'NONE' && (
                          <ReconciliationOutcomeBadge outcome={tx.reconciliationOutcome} />
                        )}
                      </div>

                      <div className="flex items-center justify-between gap-2 pt-1 text-xs text-muted-foreground">
                        <span>{formatDateTime(tx.createdAt)}</span>
                        <Button asChild size="sm" variant="outline" className="cursor-pointer">
                          <Link to={`/admin/payments/transactions/${tx.id}`}>
                            Chi tiết
                            <ArrowRight className="ml-1.5 size-3.5" aria-hidden="true" />
                          </Link>
                        </Button>
                      </div>
                    </div>
                  ))}
                </div>

                {/* Pagination */}
                {totalPages > 1 && (
                  <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border px-4 py-3">
                    <p className="text-xs text-muted-foreground tabular-nums">
                      Trang <span className="font-semibold text-foreground">{page + 1}</span> /{' '}
                      {totalPages} ({totalElements} giao dịch)
                    </p>
                    <div className="flex items-center gap-2">
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        disabled={page <= 0 || isFetching}
                        onClick={() => setPage((p) => Math.max(0, p - 1))}
                        className="cursor-pointer"
                      >
                        <ChevronLeft className="mr-1 size-4" aria-hidden="true" />
                        Trước
                      </Button>
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        disabled={page + 1 >= totalPages || isFetching}
                        onClick={() => setPage((p) => p + 1)}
                        className="cursor-pointer"
                      >
                        Sau
                        <ChevronRight className="ml-1 size-4" aria-hidden="true" />
                      </Button>
                    </div>
                  </div>
                )}
              </>
            )}
          </CardContent>
        </Card>
      </div>
    </AppShell>
  )
}
