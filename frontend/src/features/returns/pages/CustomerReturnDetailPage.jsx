import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import {
  AlertCircle,
  ArrowLeft,
  Banknote,
  CheckCircle2,
  ExternalLink,
  Loader2,
  MessageSquareWarning,
  Store,
  Truck,
  XCircle,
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
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { ReturnEvidenceGallery } from '@/features/media/components/ReturnEvidenceGallery'
import { TrackingCodeBadge } from '@/features/order/components/TrackingCodeBadge'
import { ReturnStatusBadge } from '@/features/returns/components/ReturnStatusBadge'
import { ReturnTimeline } from '@/features/returns/components/ReturnTimeline'
import {
  useCancelReturnMutation,
  useCustomerReturnEvidenceMediaQuery,
  useDisputeReturnMutation,
  useMyReturnDetailQuery,
} from '@/features/returns/hooks/useReturns'
import { disputeReturnSchema } from '@/features/returns/schemas/returnSchema'
import {
  getReturnReasonLabel,
  mapReturnErrorMessage,
  parseEvidenceUrls,
} from '@/features/returns/utils/returnFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

export function CustomerReturnDetailPage() {
  const { id } = useParams()
  const [feedback, setFeedback] = useState(null)
  const [confirmCancelOpen, setConfirmCancelOpen] = useState(false)

  const detailQuery = useMyReturnDetailQuery(id)
  const item = detailQuery.data
  const evidenceMediaQuery = useCustomerReturnEvidenceMediaQuery(id, Boolean(item))
  const cancelMutation = useCancelReturnMutation()
  const disputeMutation = useDisputeReturnMutation()

  const disputeForm = useForm({
    resolver: zodResolver(disputeReturnSchema),
    defaultValues: { reason: '' },
  })

  const evidenceList = parseEvidenceUrls(item?.evidenceUrls)
  const canCancel = item?.status === 'REQUESTED' || item?.status === 'APPROVED'
  const canDispute = item?.status === 'REJECTED'

  const handleCancel = async () => {
    if (cancelMutation.isPending) return
    setFeedback(null)
    try {
      await cancelMutation.mutateAsync(id)
      setConfirmCancelOpen(false)
      setFeedback({ type: 'success', message: 'Đã hủy yêu cầu trả hàng.' })
    } catch (err) {
      setFeedback({ type: 'error', message: mapReturnErrorMessage(err) })
    }
  }

  const handleDisputeSubmit = async (values) => {
    if (disputeMutation.isPending) return
    setFeedback(null)
    try {
      await disputeMutation.mutateAsync({
        id,
        payload: { reason: values.reason.trim() },
      })
      disputeForm.reset()
      setFeedback({
        type: 'success',
        message: 'Đã gửi khiếu nại lên Admin. Hệ thống sẽ xem xét và phản hồi.',
      })
    } catch (err) {
      setFeedback({ type: 'error', message: mapReturnErrorMessage(err) })
    }
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div>
          <Button asChild variant="ghost" size="sm" className="-ml-2 text-muted-foreground">
            <Link to="/returns">
              <ArrowLeft className="size-4" aria-hidden="true" />
              Quay lại danh sách trả hàng
            </Link>
          </Button>
        </div>

        {feedback ? (
          <Alert
            variant={feedback.type === 'error' ? 'destructive' : 'default'}
            className={
              feedback.type === 'success'
                ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                : 'border-red-200 bg-red-50 text-red-800'
            }
          >
            {feedback.type === 'success' ? (
              <CheckCircle2 className="size-4" aria-hidden="true" />
            ) : (
              <AlertCircle className="size-4" aria-hidden="true" />
            )}
            <AlertTitle>{feedback.type === 'success' ? 'Thành công' : 'Có lỗi xảy ra'}</AlertTitle>
            <AlertDescription className="text-current/90">{feedback.message}</AlertDescription>
          </Alert>
        ) : null}

        {detailQuery.isLoading ? (
          <div className="space-y-4">
            <Skeleton className="h-32 w-full rounded-xl" />
            <Skeleton className="h-48 w-full rounded-xl" />
          </div>
        ) : detailQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải chi tiết yêu cầu trả hàng</AlertTitle>
            <AlertDescription>{mapReturnErrorMessage(detailQuery.error)}</AlertDescription>
          </Alert>
        ) : item ? (
          <div className="grid gap-6 lg:grid-cols-12">
            <div className="space-y-5 lg:col-span-8">
              <Card className="border-border/80 shadow-sm">
                <CardHeader className="border-b border-border/60 pb-4">
                  <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                    <div>
                      <CardTitle className="flex flex-wrap items-center gap-2 text-xl">
                        <span className="font-mono text-primary">{item.returnCode}</span>
                        <ReturnStatusBadge status={item.status} />
                      </CardTitle>
                      <CardDescription className="mt-1 text-xs">
                        Đơn cửa hàng: <span className="font-mono">{item.sellerOrderCode}</span> • Đơn
                        tổng: <span className="font-mono">{item.orderCode}</span> •{' '}
                        <Link to={`/orders/${item.orderId}`} className="underline hover:text-primary">
                          Xem đơn hàng
                        </Link>
                      </CardDescription>
                    </div>
                  </div>
                </CardHeader>
                <CardContent className="pt-4">
                  <ReturnTimeline returnRequest={item} />
                </CardContent>
              </Card>

              <Card className="border-border/80 shadow-sm">
                <CardHeader className="border-b border-border/60 pb-3">
                  <CardTitle className="text-base">Thông tin yêu cầu & Phản hồi</CardTitle>
                </CardHeader>
                <CardContent className="space-y-4 pt-4 text-sm">
                  <div className="grid gap-3 sm:grid-cols-2">
                    <div>
                      <p className="text-xs text-muted-foreground">Cửa hàng</p>
                      <p className="mt-0.5 flex items-center gap-1.5 font-medium text-foreground">
                        <Store className="size-3.5 text-primary" aria-hidden="true" />
                        {item.storeName}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Lý do trả hàng</p>
                      <p className="mt-0.5 font-medium text-foreground">
                        {getReturnReasonLabel(item.reasonType)}
                      </p>
                    </div>
                  </div>

                  <div>
                    <p className="text-xs text-muted-foreground">Mô tả chi tiết</p>
                    <p className="mt-1 whitespace-pre-line rounded-lg bg-muted/30 p-3 text-sm text-foreground">
                      {item.reasonDetail}
                    </p>
                  </div>

                  <ReturnEvidenceGallery
                    title="Bằng chứng khách hàng cung cấp"
                    items={evidenceMediaQuery.data}
                    isLoading={evidenceMediaQuery.isPending}
                    isError={evidenceMediaQuery.isError}
                    onRetry={evidenceMediaQuery.refetch}
                  />

                  {evidenceList.length > 0 ? (
                    <div>
                      <p className="text-xs text-muted-foreground">Minh chứng URL cũ (legacy)</p>
                      <ul className="mt-1.5 space-y-1">
                        {evidenceList.map((url, idx) => (
                          <li key={idx}>
                            <a
                              href={url}
                              target="_blank"
                              rel="noreferrer"
                              className="inline-flex items-center gap-1 text-xs font-medium text-primary underline break-all"
                            >
                              {url}
                              <ExternalLink className="size-3 shrink-0" aria-hidden="true" />
                            </a>
                          </li>
                        ))}
                      </ul>
                    </div>
                  ) : null}

                  {item.sellerResponseNote ? (
                    <div className="rounded-lg border border-border/70 bg-muted/20 p-3 text-xs">
                      <p className="font-semibold text-foreground">Phản hồi từ cửa hàng</p>
                      <p className="mt-1 text-muted-foreground">{item.sellerResponseNote}</p>
                    </div>
                  ) : null}

                  {item.disputeReason ? (
                    <div className="rounded-lg border border-orange-200 bg-orange-50/70 p-3 text-xs text-orange-900">
                      <p className="font-semibold">Nội dung khiếu nại của bạn</p>
                      <p className="mt-1">{item.disputeReason}</p>
                    </div>
                  ) : null}

                  {item.adminResolutionNote ? (
                    <div className="rounded-lg border border-indigo-200 bg-indigo-50/70 p-3 text-xs text-indigo-900">
                      <p className="font-semibold">Kết luận xử lý từ Admin</p>
                      <p className="mt-1">{item.adminResolutionNote}</p>
                    </div>
                  ) : null}
                </CardContent>
              </Card>

              {canDispute ? (
                <Card className="border-orange-200 shadow-sm">
                  <CardHeader className="border-b border-orange-100 pb-3">
                    <div className="flex items-center gap-2">
                      <MessageSquareWarning className="size-4 text-orange-600" aria-hidden="true" />
                      <CardTitle className="text-base">Gửi khiếu nại lên Admin</CardTitle>
                    </div>
                    <CardDescription className="text-xs">
                      Bạn có thể khiếu nại trong vòng 48 giờ kể từ lúc bị từ chối (
                      {formatDateTime(item.rejectedAt)}).
                    </CardDescription>
                  </CardHeader>
                  <CardContent className="pt-4">
                    <form
                      onSubmit={disputeForm.handleSubmit(handleDisputeSubmit)}
                      className="space-y-3"
                      noValidate
                    >
                      <div className="space-y-1.5">
                        <Label htmlFor="dispute-reason">Lý do khiếu nại *</Label>
                        <textarea
                          id="dispute-reason"
                          rows={3}
                          disabled={disputeMutation.isPending}
                          placeholder="Nêu rõ lý do bạn không đồng ý với quyết định từ chối của cửa hàng..."
                          {...disputeForm.register('reason')}
                          className="flex w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                        />
                        {disputeForm.formState.errors.reason ? (
                          <p className="text-xs text-destructive">
                            {disputeForm.formState.errors.reason.message}
                          </p>
                        ) : null}
                      </div>
                      <Button type="submit" disabled={disputeMutation.isPending}>
                        {disputeMutation.isPending ? (
                          <Loader2 className="mr-1.5 size-4 animate-spin" aria-hidden="true" />
                        ) : null}
                        Gửi khiếu nại
                      </Button>
                    </form>
                  </CardContent>
                </Card>
              ) : null}
            </div>

            <div className="space-y-5 lg:col-span-4">
              <Card className="border-border/80 shadow-sm">
                <CardHeader className="border-b border-border/60 pb-3">
                  <div className="flex items-center gap-2">
                    <Banknote className="size-4 text-primary" aria-hidden="true" />
                    <CardTitle className="text-base">Thông tin hoàn tiền</CardTitle>
                  </div>
                </CardHeader>
                <CardContent className="space-y-3 pt-4 text-xs">
                  <div className="flex items-baseline justify-between gap-2">
                    <span className="text-muted-foreground">Số tiền hoàn</span>
                    <span className="text-xl font-bold text-primary tabular-nums">
                      {formatCurrency(item.refundAmount)}
                    </span>
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-muted-foreground">Hoàn phí vận chuyển</span>
                    <span className="font-medium text-foreground">
                      {item.includeShippingFee ? 'Có (được duyệt)' : 'Không'}
                    </span>
                  </div>
                  {item.refundBankName ? (
                    <div className="space-y-1 rounded-lg bg-muted/30 p-3">
                      <p className="font-semibold text-foreground">Tài khoản nhận hoàn tiền</p>
                      <p className="text-muted-foreground">Ngân hàng: {item.refundBankName}</p>
                      {item.refundBankAccountMasked ? (
                        <p className="font-mono text-muted-foreground">
                          STK: {item.refundBankAccountMasked}
                        </p>
                      ) : null}
                      {item.refundAccountHolder ? (
                        <p className="text-muted-foreground">Chủ TK: {item.refundAccountHolder}</p>
                      ) : null}
                    </div>
                  ) : null}
                  {item.refundReference ? (
                    <div className="flex items-center justify-between gap-2">
                      <span className="text-muted-foreground">Mã tham chiếu hoàn tiền</span>
                      <span className="font-mono font-semibold text-emerald-700">
                        {item.refundReference}
                      </span>
                    </div>
                  ) : null}
                </CardContent>
              </Card>

              {item.returnTrackingCode || item.returnProviderName ? (
                <Card className="border-border/80 shadow-sm">
                  <CardHeader className="border-b border-border/60 pb-3">
                    <div className="flex items-center gap-2">
                      <Truck className="size-4 text-primary" aria-hidden="true" />
                      <CardTitle className="text-base">Vận đơn chiều về</CardTitle>
                    </div>
                  </CardHeader>
                  <CardContent className="space-y-2.5 pt-4 text-xs">
                    {item.returnProviderName ? (
                      <div className="flex justify-between gap-2">
                        <span className="text-muted-foreground">Đơn vị vận chuyển</span>
                        <span className="font-medium text-foreground">{item.returnProviderName}</span>
                      </div>
                    ) : null}
                    {item.returnTrackingCode ? (
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-muted-foreground">Mã vận đơn</span>
                        <TrackingCodeBadge trackingCode={item.returnTrackingCode} />
                      </div>
                    ) : null}
                    {item.returnShippedAt ? (
                      <div className="flex justify-between gap-2">
                        <span className="text-muted-foreground">Thời gian gửi</span>
                        <span className="text-foreground">{formatDateTime(item.returnShippedAt)}</span>
                      </div>
                    ) : null}
                  </CardContent>
                </Card>
              ) : null}

              {canCancel ? (
                <Card className="border-border/80 shadow-sm">
                  <CardContent className="space-y-3 p-4">
                    {!confirmCancelOpen ? (
                      <Button
                        type="button"
                        variant="outline"
                        onClick={() => setConfirmCancelOpen(true)}
                        className="w-full border-red-200 text-red-600 hover:bg-red-50 hover:text-red-700"
                      >
                        <XCircle className="mr-1.5 size-4" aria-hidden="true" />
                        Hủy yêu cầu trả hàng
                      </Button>
                    ) : (
                      <div className="space-y-2.5">
                        <p className="text-xs text-muted-foreground">
                          Xác nhận hủy yêu cầu trả hàng này?
                        </p>
                        <div className="flex gap-2">
                          <Button
                            type="button"
                            variant="outline"
                            size="sm"
                            disabled={cancelMutation.isPending}
                            onClick={() => setConfirmCancelOpen(false)}
                            className="flex-1"
                          >
                            Đóng
                          </Button>
                          <Button
                            type="button"
                            variant="destructive"
                            size="sm"
                            disabled={cancelMutation.isPending}
                            onClick={handleCancel}
                            className="flex-1"
                          >
                            {cancelMutation.isPending ? (
                              <Loader2 className="mr-1 size-3.5 animate-spin" aria-hidden="true" />
                            ) : null}
                            Xác nhận hủy
                          </Button>
                        </div>
                      </div>
                    )}
                  </CardContent>
                </Card>
              ) : null}
            </div>
          </div>
        ) : null}
      </div>
    </AppShell>
  )
}
