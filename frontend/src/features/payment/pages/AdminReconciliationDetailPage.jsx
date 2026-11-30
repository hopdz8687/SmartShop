import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  CreditCard,
  FileCheck2,
  ReceiptText,
  Scale,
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
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import {
  OrderStatusBadge,
  PaymentStatusBadge,
} from '@/features/order/components/OrderStatusBadge'
import { ReconcileTransactionDialog } from '@/features/payment/components/ReconcileTransactionDialog'
import {
  ReconciliationOutcomeBadge,
  TransactionStatusBadge,
} from '@/features/payment/components/ReconciliationStatusBadge'
import {
  useReconcileTransactionMutation,
  useReconciliationDetailQuery,
} from '@/features/payment/hooks/useReconciliation'
import { mapReconciliationErrorMessage } from '@/features/payment/utils/reconciliationFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

function DetailRow({ label, value, mono = false }) {
  return (
    <div className="flex flex-col gap-0.5 border-b border-border/60 py-2.5 last:border-b-0 sm:flex-row sm:items-center sm:justify-between sm:gap-4">
      <dt className="text-xs font-medium text-muted-foreground">{label}</dt>
      <dd
        className={`text-sm font-medium text-foreground sm:text-right ${
          mono ? 'font-mono text-xs' : ''
        }`}
      >
        {value ?? '—'}
      </dd>
    </div>
  )
}

export function AdminReconciliationDetailPage() {
  const { id } = useParams()
  const [dialogOpen, setDialogOpen] = useState(false)
  const [actionError, setActionError] = useState('')
  const [successMessage, setSuccessMessage] = useState('')

  const {
    data: detail,
    isLoading,
    isError,
    error,
    refetch,
  } = useReconciliationDetailQuery(id)

  const reconcileMutation = useReconcileTransactionMutation(id)

  const handleOpenDialog = () => {
    setActionError('')
    setDialogOpen(true)
  }

  const handleConfirmReconcile = async (payload) => {
    setActionError('')
    try {
      const updated = await reconcileMutation.mutateAsync(payload)
      setDialogOpen(false)
      setSuccessMessage(
        `Đã đối soát thành công giao dịch ${updated?.txnRef || ''} (${updated?.reconciliationOutcome || payload.outcome}).`,
      )
    } catch (err) {
      setActionError(mapReconciliationErrorMessage(err))
    }
  }

  const canReconcile = detail?.status === 'RECONCILIATION_REQUIRED'

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Button asChild variant="ghost" size="sm" className="-ml-2 cursor-pointer">
            <Link to="/admin/payments/reconciliation">
              <ArrowLeft className="mr-1.5 size-4" aria-hidden="true" />
              Quay lại danh sách đối soát
            </Link>
          </Button>
        </div>

        {successMessage && (
          <Alert className="border-emerald-200 bg-emerald-50 text-emerald-900">
            <CheckCircle2 className="size-4 text-emerald-700" aria-hidden="true" />
            <AlertTitle>Đối soát hoàn tất</AlertTitle>
            <AlertDescription className="text-emerald-800">{successMessage}</AlertDescription>
          </Alert>
        )}

        {isLoading ? (
          <div className="space-y-4">
            <Skeleton className="h-24 w-full rounded-xl" />
            <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
              <Skeleton className="h-64 w-full rounded-xl" />
              <Skeleton className="h-64 w-full rounded-xl" />
            </div>
            <Skeleton className="h-52 w-full rounded-xl" />
          </div>
        ) : isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải chi tiết giao dịch</AlertTitle>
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
        ) : !detail ? null : (
          <>
            {/* Top Summary Header */}
            <Card className="border-border shadow-xs">
              <CardContent className="flex flex-col gap-4 p-6 sm:flex-row sm:items-center sm:justify-between">
                <div className="space-y-2">
                  <div className="flex flex-wrap items-center gap-2">
                    <h1 className="font-mono text-xl font-bold text-foreground">
                      {detail.txnRef}
                    </h1>
                    <TransactionStatusBadge status={detail.status} />
                    {detail.reconciliationOutcome && detail.reconciliationOutcome !== 'NONE' && (
                      <ReconciliationOutcomeBadge outcome={detail.reconciliationOutcome} />
                    )}
                  </div>
                  <p className="text-sm text-muted-foreground">
                    Transaction ID #{detail.id} · Đơn hàng{' '}
                    <span className="font-semibold text-foreground">{detail.orderCode}</span> (#
                    {detail.orderId}) · Tổng tiền:{' '}
                    <span className="font-bold text-foreground tabular-nums">
                      {formatCurrency(detail.amount)}
                    </span>
                  </p>
                </div>

                <div className="flex items-center gap-2">
                  {canReconcile ? (
                    <Button
                      type="button"
                      onClick={handleOpenDialog}
                      className="cursor-pointer"
                    >
                      <Scale className="mr-2 size-4" aria-hidden="true" />
                      Xử lý đối soát
                    </Button>
                  ) : (
                    <span className="rounded-lg border border-border bg-muted/50 px-3 py-1.5 text-xs font-medium text-muted-foreground">
                      Giao dịch không ở trạng thái Cần đối soát
                    </span>
                  )}
                </div>
              </CardContent>
            </Card>

            {/* Transaction & Order Info */}
            <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
              <Card className="border-border shadow-xs">
                <CardHeader className="border-b border-border/70 pb-3">
                  <CardTitle className="flex items-center gap-2 text-base">
                    <CreditCard className="size-4 text-primary" aria-hidden="true" />
                    Thông tin giao dịch VNPay
                  </CardTitle>
                  <CardDescription>
                    Bằng chứng nhận được từ cổng VNPay và mốc thời gian giao dịch.
                  </CardDescription>
                </CardHeader>
                <CardContent className="pt-3">
                  <dl>
                    <DetailRow label="Mã nội bộ (txnRef)" value={detail.txnRef} mono />
                    <DetailRow label="Cổng thanh toán" value={detail.provider} />
                    <DetailRow label="Số tiền giao dịch" value={formatCurrency(detail.amount)} />
                    <DetailRow
                      label="Mã GD VNPay (vnp_TransactionNo)"
                      value={detail.gatewayTransactionNo || '—'}
                      mono
                    />
                    <DetailRow
                      label="Mã phản hồi (vnp_ResponseCode)"
                      value={detail.gatewayResponseCode || '—'}
                      mono
                    />
                    <DetailRow label="Ngân hàng (vnp_BankCode)" value={detail.bankCode || '—'} />
                    <DetailRow label="Ngày thanh toán VNPay" value={detail.payDate || '—'} mono />
                    <DetailRow
                      label="Thời điểm ghi nhận PAID"
                      value={detail.paidAt ? formatDateTime(detail.paidAt) : '—'}
                    />
                    <DetailRow label="Hạn giao dịch" value={formatDateTime(detail.expiresAt)} />
                    <DetailRow label="Thời điểm tạo" value={formatDateTime(detail.createdAt)} />
                  </dl>
                </CardContent>
              </Card>

              <div className="space-y-6">
                <Card className="border-border shadow-xs">
                  <CardHeader className="border-b border-border/70 pb-3">
                    <CardTitle className="flex items-center gap-2 text-base">
                      <UserIcon className="size-4 text-primary" aria-hidden="true" />
                      Đơn hàng & Khách hàng
                    </CardTitle>
                    <CardDescription>
                      Thông tin đơn hàng cha và tài khoản khách hàng thực hiện giao dịch.
                    </CardDescription>
                  </CardHeader>
                  <CardContent className="pt-3">
                    <dl>
                      <DetailRow label="Mã đơn hàng" value={detail.orderCode} mono />
                      <DetailRow label="Order ID" value={`#${detail.orderId}`} mono />
                      <DetailRow
                        label="Trạng thái đơn hàng"
                        value={<OrderStatusBadge status={detail.orderStatus} />}
                      />
                      <DetailRow label="Khách hàng" value={detail.customerFullName} />
                      <DetailRow label="Email" value={detail.customerEmail} />
                      <DetailRow label="Customer ID" value={`#${detail.customerId}`} mono />
                    </dl>
                  </CardContent>
                </Card>

                {(detail.reconciledAt || detail.reconciliationNote) && (
                  <Card className="border-border shadow-xs">
                    <CardHeader className="border-b border-border/70 pb-3">
                      <CardTitle className="flex items-center gap-2 text-base">
                        <FileCheck2 className="size-4 text-primary" aria-hidden="true" />
                        Kết quả & Ghi chú đối soát
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="pt-3">
                      <dl>
                        <DetailRow
                          label="Kết quả đối soát"
                          value={<ReconciliationOutcomeBadge outcome={detail.reconciliationOutcome} />}
                        />
                        {detail.reconciledRefundAmount != null && (
                          <DetailRow
                            label="Số tiền hoàn"
                            value={formatCurrency(detail.reconciledRefundAmount)}
                          />
                        )}
                        <DetailRow
                          label="Mã tham chiếu"
                          value={detail.reconciliationReference || '—'}
                          mono
                        />
                        <DetailRow
                          label="Admin xử lý"
                          value={
                            detail.reconciledByEmail
                              ? `${detail.reconciledByEmail} (#${detail.reconciledByUserId})`
                              : '—'
                          }
                        />
                        <DetailRow
                          label="Thời điểm đối soát"
                          value={detail.reconciledAt ? formatDateTime(detail.reconciledAt) : '—'}
                        />
                      </dl>
                      {detail.reconciliationNote && (
                        <div className="mt-3 rounded-lg border border-border bg-muted/40 p-3">
                          <p className="text-xs font-medium text-muted-foreground">Ghi chú</p>
                          <p className="mt-1 whitespace-pre-wrap text-sm text-foreground">
                            {detail.reconciliationNote}
                          </p>
                        </div>
                      )}
                    </CardContent>
                  </Card>
                )}
              </div>
            </div>

            {/* Allocations */}
            <Card className="border-border shadow-xs">
              <CardHeader className="border-b border-border/70 pb-3">
                <CardTitle className="flex items-center gap-2 text-base">
                  <ReceiptText className="size-4 text-primary" aria-hidden="true" />
                  Phân bổ thanh toán theo SellerOrder ({detail.allocations?.length || 0})
                </CardTitle>
                <CardDescription>
                  Khi chọn SETTLED_MANUALLY, tất cả SellerOrder và Payment bên dưới phải còn ở
                  trạng thái PENDING và khớp số tiền phân bổ.
                </CardDescription>
              </CardHeader>
              <CardContent className="p-0">
                {!detail.allocations || detail.allocations.length === 0 ? (
                  <p className="p-6 text-sm text-muted-foreground">
                    Không có dữ liệu phân bổ cho giao dịch này.
                  </p>
                ) : (
                  <>
                    <div className="hidden overflow-x-auto md:block">
                      <table className="w-full border-collapse text-left text-sm">
                        <thead>
                          <tr className="border-b border-border bg-muted/40 text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                            <th className="px-4 py-3">SellerOrder</th>
                            <th className="px-4 py-3">Cửa hàng</th>
                            <th className="px-4 py-3">Trạng thái đơn</th>
                            <th className="px-4 py-3">Payment</th>
                            <th className="px-4 py-3 text-right">Tiền Payment</th>
                            <th className="px-4 py-3 text-right">Phân bổ GD</th>
                          </tr>
                        </thead>
                        <tbody className="divide-y divide-border">
                          {detail.allocations.map((alloc) => (
                            <tr key={alloc.itemId}>
                              <td className="px-4 py-3 font-mono text-xs font-semibold text-foreground">
                                {alloc.sellerOrderCode}{' '}
                                <span className="font-sans font-normal text-muted-foreground">
                                  (#{alloc.sellerOrderId})
                                </span>
                              </td>
                              <td className="px-4 py-3">
                                <span className="inline-flex items-center gap-1.5 text-sm text-foreground">
                                  <Store className="size-3.5 text-muted-foreground" aria-hidden="true" />
                                  {alloc.storeName}
                                </span>
                              </td>
                              <td className="px-4 py-3">
                                <OrderStatusBadge status={alloc.sellerOrderStatus} />
                              </td>
                              <td className="px-4 py-3">
                                <div className="flex items-center gap-2">
                                  <span className="font-mono text-xs text-muted-foreground">
                                    #{alloc.paymentId} ({alloc.paymentMethod})
                                  </span>
                                  <PaymentStatusBadge status={alloc.paymentStatus} />
                                </div>
                              </td>
                              <td className="px-4 py-3 text-right font-medium text-foreground tabular-nums">
                                {formatCurrency(alloc.paymentAmount)}
                              </td>
                              <td className="px-4 py-3 text-right font-bold text-foreground tabular-nums">
                                {formatCurrency(alloc.allocatedAmount)}
                              </td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>

                    <div className="divide-y divide-border md:hidden">
                      {detail.allocations.map((alloc) => (
                        <div key={alloc.itemId} className="space-y-2 p-4">
                          <div className="flex items-center justify-between gap-2">
                            <span className="font-mono text-xs font-semibold text-foreground">
                              {alloc.sellerOrderCode}
                            </span>
                            <span className="text-sm font-bold text-foreground tabular-nums">
                              {formatCurrency(alloc.allocatedAmount)}
                            </span>
                          </div>
                          <p className="text-xs text-muted-foreground">
                            Cửa hàng: {alloc.storeName} · Payment #{alloc.paymentId} (
                            {alloc.paymentMethod})
                          </p>
                          <div className="flex flex-wrap items-center gap-2">
                            <OrderStatusBadge status={alloc.sellerOrderStatus} />
                            <PaymentStatusBadge status={alloc.paymentStatus} />
                          </div>
                        </div>
                      ))}
                    </div>
                  </>
                )}
              </CardContent>
            </Card>
          </>
        )}

        <ReconcileTransactionDialog
          open={dialogOpen}
          transaction={detail}
          isPending={reconcileMutation.isPending}
          errorMessage={actionError}
          onClose={() => setDialogOpen(false)}
          onConfirm={handleConfirmReconcile}
        />
      </div>
    </AppShell>
  )
}
