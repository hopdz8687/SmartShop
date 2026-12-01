import { useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import {
  AlertCircle,
  ArrowLeft,
  Banknote,
  CheckCircle2,
  ExternalLink,
  Gavel,
  Loader2,
  PackageCheck,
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
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { TrackingCodeBadge } from '@/features/order/components/TrackingCodeBadge'
import { ReturnStatusBadge } from '@/features/returns/components/ReturnStatusBadge'
import { ReturnTimeline } from '@/features/returns/components/ReturnTimeline'
import {
  useAdminReceiveReturnMutation,
  useAdminReturnDetailQuery,
  useAdminReturnEvidenceMediaQuery,
  useConfirmRefundMutation,
  useResolveDisputeMutation,
} from '@/features/returns/hooks/useReturns'
import { ReturnEvidenceGallery } from '@/features/media/components/ReturnEvidenceGallery'
import {
  confirmRefundSchema,
  receiveReturnSchema,
  resolveDisputeSchema,
} from '@/features/returns/schemas/returnSchema'
import {
  getReturnReasonLabel,
  mapReturnErrorMessage,
  parseEvidenceUrls,
  SHOP_FAULT_REASONS,
} from '@/features/returns/utils/returnFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

export function AdminReturnDetailPage() {
  const { id } = useParams()
  const [feedback, setFeedback] = useState(null)

  const detailQuery = useAdminReturnDetailQuery(id)
  const item = detailQuery.data
  const evidenceMediaQuery = useAdminReturnEvidenceMediaQuery(id, Boolean(item))

  const resolveMutation = useResolveDisputeMutation()
  const receiveMutation = useAdminReceiveReturnMutation()
  const refundMutation = useConfirmRefundMutation()

  const disputeForm = useForm({
    resolver: zodResolver(resolveDisputeSchema),
    defaultValues: { approved: true, includeShippingFee: false, note: '' },
  })
  const disputeApproved = useWatch({ control: disputeForm.control, name: 'approved' })

  const receiveForm = useForm({
    resolver: zodResolver(receiveReturnSchema),
    defaultValues: { restock: true, note: '' },
  })

  const refundForm = useForm({
    resolver: zodResolver(confirmRefundSchema),
    defaultValues: { includeShippingFee: false, refundReference: '', note: '' },
  })

  useEffect(() => {
    if (item) {
      refundForm.reset({
        includeShippingFee: Boolean(item.includeShippingFee),
        refundReference: '',
        note: '',
      })
    }
  }, [item, refundForm])

  const isMutating =
    resolveMutation.isPending || receiveMutation.isPending || refundMutation.isPending

  const canRefundShipping = item ? SHOP_FAULT_REASONS.has(item.reasonType) : false
  const evidenceList = parseEvidenceUrls(item?.evidenceUrls)

  const handleResolveDispute = async (values) => {
    if (isMutating) return
    setFeedback(null)
    try {
      await resolveMutation.mutateAsync({
        id,
        payload: {
          approved: Boolean(values.approved),
          includeShippingFee: Boolean(values.approved) && Boolean(values.includeShippingFee),
          note: values.note.trim(),
        },
      })
      disputeForm.reset()
      setFeedback({ type: 'success', message: 'Đã xử lý tranh chấp thành công.' })
    } catch (err) {
      setFeedback({ type: 'error', message: mapReturnErrorMessage(err) })
    }
  }

  const handleAdminReceive = async (values) => {
    if (isMutating) return
    setFeedback(null)
    try {
      await receiveMutation.mutateAsync({
        id,
        payload: {
          restock: Boolean(values.restock),
          note: values.note?.trim() || null,
        },
      })
      setFeedback({
        type: 'success',
        message: 'Admin đã xác nhận nhận hàng hoàn thành công.',
      })
    } catch (err) {
      setFeedback({ type: 'error', message: mapReturnErrorMessage(err) })
    }
  }

  const handleConfirmRefund = async (values) => {
    if (isMutating) return
    setFeedback(null)
    try {
      await refundMutation.mutateAsync({
        id,
        payload: {
          includeShippingFee: Boolean(values.includeShippingFee),
          refundReference: values.refundReference?.trim() || null,
          note: values.note?.trim() || null,
        },
      })
      setFeedback({
        type: 'success',
        message: 'Đã xác nhận hoàn tiền thành công (REFUNDED).',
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
            <Link to="/admin/returns">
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
                        tổng: <span className="font-mono">{item.orderCode}</span>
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
                  <CardTitle className="text-base">Chi tiết yêu cầu & Tranh chấp</CardTitle>
                </CardHeader>
                <CardContent className="space-y-4 pt-4 text-sm">
                  <div className="grid gap-3 sm:grid-cols-3">
                    <div>
                      <p className="text-xs text-muted-foreground">Cửa hàng</p>
                      <p className="mt-0.5 flex items-center gap-1.5 font-medium text-foreground">
                        <Store className="size-3.5 text-primary" aria-hidden="true" />
                        {item.storeName}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Khách hàng</p>
                      <p className="mt-0.5 flex items-center gap-1.5 font-medium text-foreground">
                        <UserIcon className="size-3.5 text-muted-foreground" aria-hidden="true" />
                        {item.customerName}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Lý do</p>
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
                    title="Bằng chứng trả hàng"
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
                      <p className="font-semibold text-foreground">Phản hồi từ Seller</p>
                      <p className="mt-1 text-muted-foreground">{item.sellerResponseNote}</p>
                    </div>
                  ) : null}

                  {item.disputeReason ? (
                    <div className="rounded-lg border border-orange-200 bg-orange-50/70 p-3 text-xs text-orange-900">
                      <p className="font-semibold">Nội dung khiếu nại từ Customer</p>
                      <p className="mt-1">{item.disputeReason}</p>
                    </div>
                  ) : null}

                  {item.adminResolutionNote ? (
                    <div className="rounded-lg border border-indigo-200 bg-indigo-50/70 p-3 text-xs text-indigo-900">
                      <p className="font-semibold">Ghi chú xử lý của Admin</p>
                      <p className="mt-1">{item.adminResolutionNote}</p>
                    </div>
                  ) : null}
                </CardContent>
              </Card>
            </div>

            <div className="space-y-5 lg:col-span-4">
              <Card className="border-border/80 shadow-sm">
                <CardHeader className="border-b border-border/60 pb-3">
                  <CardTitle className="text-base">Thao tác Admin</CardTitle>
                </CardHeader>
                <CardContent className="space-y-4 pt-4">
                  {item.status === 'DISPUTED' ? (
                    <form
                      onSubmit={disputeForm.handleSubmit(handleResolveDispute)}
                      className="space-y-3"
                      noValidate
                    >
                      <div className="space-y-1.5">
                        <Label>Quyết định tranh chấp</Label>
                        <div className="grid grid-cols-2 gap-2 text-xs">
                          <label className="flex cursor-pointer items-center gap-2 rounded-lg border border-border p-2.5">
                            <input
                              type="radio"
                              checked={disputeApproved === true}
                              onChange={() => disputeForm.setValue('approved', true)}
                            />
                            <span className="font-medium">Chấp nhận hoàn</span>
                          </label>
                          <label className="flex cursor-pointer items-center gap-2 rounded-lg border border-border p-2.5">
                            <input
                              type="radio"
                              checked={disputeApproved === false}
                              onChange={() => disputeForm.setValue('approved', false)}
                            />
                            <span className="font-medium">Giữ từ chối</span>
                          </label>
                        </div>
                      </div>

                      {disputeApproved ? (
                        <label
                          className={`flex items-start gap-2 rounded-lg border border-border/70 p-2.5 text-xs ${
                            canRefundShipping ? 'cursor-pointer' : 'cursor-not-allowed opacity-60'
                          }`}
                        >
                          <input
                            type="checkbox"
                            disabled={isMutating || !canRefundShipping}
                            {...disputeForm.register('includeShippingFee')}
                            className="mt-0.5 accent-primary"
                          />
                          <span>
                            Hoàn kèm phí vận chuyển (chỉ áp dụng cho lỗi Shop/vận chuyển)
                          </span>
                        </label>
                      ) : null}

                      <div className="space-y-1.5">
                        <Label htmlFor="admin-dispute-note">Ghi chú kết luận *</Label>
                        <textarea
                          id="admin-dispute-note"
                          rows={3}
                          disabled={isMutating}
                          placeholder="Ghi rõ căn cứ giải quyết tranh chấp..."
                          {...disputeForm.register('note')}
                          className="flex w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                        />
                        {disputeForm.formState.errors.note ? (
                          <p className="text-xs text-destructive">
                            {disputeForm.formState.errors.note.message}
                          </p>
                        ) : null}
                      </div>

                      <Button type="submit" disabled={isMutating} className="w-full font-semibold">
                        {resolveMutation.isPending ? (
                          <Loader2 className="mr-1.5 size-4 animate-spin" aria-hidden="true" />
                        ) : (
                          <Gavel className="mr-1.5 size-4" aria-hidden="true" />
                        )}
                        Xác nhận quyết định
                      </Button>
                    </form>
                  ) : item.status === 'RETURN_SHIPPED' ? (
                    <form
                      onSubmit={receiveForm.handleSubmit(handleAdminReceive)}
                      className="space-y-3"
                      noValidate
                    >
                      <p className="text-xs text-muted-foreground">
                        Xác nhận nhận hàng hoàn thay Seller (trong trường hợp tranh chấp/can thiệp).
                      </p>
                      <label className="flex cursor-pointer items-start gap-2.5 rounded-lg border border-border/80 bg-muted/20 p-3 text-xs">
                        <input
                          type="checkbox"
                          disabled={isMutating}
                          {...receiveForm.register('restock')}
                          className="mt-0.5 accent-primary"
                        />
                        <span>Cộng lại tồn kho sản phẩm (restock)</span>
                      </label>
                      <div className="space-y-1.5">
                        <Label htmlFor="admin-receive-note">Ghi chú (tùy chọn)</Label>
                        <textarea
                          id="admin-receive-note"
                          rows={2}
                          disabled={isMutating}
                          {...receiveForm.register('note')}
                          className="flex w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                        />
                      </div>
                      <Button type="submit" disabled={isMutating} className="w-full font-semibold">
                        {receiveMutation.isPending ? (
                          <Loader2 className="mr-1.5 size-4 animate-spin" aria-hidden="true" />
                        ) : (
                          <PackageCheck className="mr-1.5 size-4" aria-hidden="true" />
                        )}
                        Xác nhận nhận hàng (Admin)
                      </Button>
                    </form>
                  ) : item.status === 'RETURN_RECEIVED' ? (
                    <form
                      onSubmit={refundForm.handleSubmit(handleConfirmRefund)}
                      className="space-y-3"
                      noValidate
                    >
                      <p className="rounded-lg border border-amber-200 bg-amber-50 p-2.5 text-xs text-amber-900">
                        Lưu ý: Backend chỉ cho phép hoàn tiền khi COD Payment của đơn đã được xác nhận <strong>PAID</strong>.
                      </p>

                      <label
                        className={`flex items-start gap-2 rounded-lg border border-border/70 p-2.5 text-xs ${
                          canRefundShipping ? 'cursor-pointer' : 'cursor-not-allowed opacity-60'
                        }`}
                      >
                        <input
                          type="checkbox"
                          disabled={isMutating || !canRefundShipping}
                          {...refundForm.register('includeShippingFee')}
                          className="mt-0.5 accent-primary"
                        />
                        <span>
                          Hoàn kèm phí vận chuyển (chỉ áp dụng cho lỗi Shop/vận chuyển)
                        </span>
                      </label>

                      <div className="space-y-1.5">
                        <Label htmlFor="refund-reference">Mã tham chiếu hoàn tiền (tùy chọn)</Label>
                        <Input
                          id="refund-reference"
                          disabled={isMutating}
                          placeholder="VD: VCB-TX-123456"
                          {...refundForm.register('refundReference')}
                        />
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="refund-note">Ghi chú hoàn tiền (tùy chọn)</Label>
                        <textarea
                          id="refund-note"
                          rows={2}
                          disabled={isMutating}
                          {...refundForm.register('note')}
                          className="flex w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                        />
                      </div>

                      <Button type="submit" disabled={isMutating} className="w-full font-semibold">
                        {refundMutation.isPending ? (
                          <Loader2 className="mr-1.5 size-4 animate-spin" aria-hidden="true" />
                        ) : (
                          <Banknote className="mr-1.5 size-4" aria-hidden="true" />
                        )}
                        Xác nhận đã hoàn tiền (REFUNDED)
                      </Button>
                    </form>
                  ) : (
                    <p className="rounded-lg bg-muted/40 p-3 text-xs text-muted-foreground">
                      Yêu cầu đang ở trạng thái <strong>{item.status}</strong>. Không có thao tác
                      cần xử lý từ Admin ở bước này.
                    </p>
                  )}
                </CardContent>
              </Card>

              <Card className="border-border/80 shadow-sm">
                <CardHeader className="border-b border-border/60 pb-3">
                  <div className="flex items-center gap-2">
                    <Banknote className="size-4 text-primary" aria-hidden="true" />
                    <CardTitle className="text-base">Hoàn tiền & Ngân hàng</CardTitle>
                  </div>
                </CardHeader>
                <CardContent className="space-y-2.5 pt-4 text-xs">
                  <div className="flex items-baseline justify-between">
                    <span className="text-muted-foreground">Số tiền hoàn</span>
                    <span className="text-xl font-bold text-primary tabular-nums">
                      {formatCurrency(item.refundAmount)}
                    </span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-muted-foreground">Hoàn phí ship</span>
                    <span className="font-medium text-foreground">
                      {item.includeShippingFee ? 'Có' : 'Không'}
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
                    <div className="flex justify-between">
                      <span className="text-muted-foreground">Mã tham chiếu</span>
                      <span className="font-mono font-semibold text-emerald-700">
                        {item.refundReference}
                      </span>
                    </div>
                  ) : null}
                  {item.returnTrackingCode ? (
                    <div className="flex items-center justify-between border-t border-border/50 pt-2">
                      <span className="text-muted-foreground">Vận đơn hoàn</span>
                      <TrackingCodeBadge trackingCode={item.returnTrackingCode} />
                    </div>
                  ) : null}
                  {item.returnShippedAt ? (
                    <div className="flex justify-between">
                      <span className="text-muted-foreground">Gửi hoàn lúc</span>
                      <span className="text-foreground">{formatDateTime(item.returnShippedAt)}</span>
                    </div>
                  ) : null}
                </CardContent>
              </Card>
            </div>
          </div>
        ) : null}
      </div>
    </AppShell>
  )
}
