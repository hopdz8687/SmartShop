import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import {
  AlertCircle,
  ArrowLeft,
  Banknote,
  Check,
  CheckCircle2,
  ExternalLink,
  Loader2,
  PackageCheck,
  Truck,
  User as UserIcon,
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
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { orderApi } from '@/features/order/api/orderApi'
import { TrackingCodeBadge } from '@/features/order/components/TrackingCodeBadge'
import { ReturnStatusBadge } from '@/features/returns/components/ReturnStatusBadge'
import { ReturnTimeline } from '@/features/returns/components/ReturnTimeline'
import { ReturnEvidenceGallery } from '@/features/media/components/ReturnEvidenceGallery'
import {
  useApproveReturnMutation,
  useRejectReturnMutation,
  useSellerReceiveReturnMutation,
  useSellerReturnDetailQuery,
  useSellerReturnEvidenceMediaQuery,
  useShipReturnMutation,
} from '@/features/returns/hooks/useReturns'
import {
  approveNoteSchema,
  receiveReturnSchema,
  rejectReturnSchema,
  shipReturnSchema,
} from '@/features/returns/schemas/returnSchema'
import {
  getReturnReasonLabel,
  mapReturnErrorMessage,
  parseEvidenceUrls,
} from '@/features/returns/utils/returnFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

export function SellerReturnDetailPage() {
  const { id } = useParams()
  const [feedback, setFeedback] = useState(null)
  const [rejectMode, setRejectMode] = useState(false)

  const detailQuery = useSellerReturnDetailQuery(id)
  const item = detailQuery.data
  const evidenceMediaQuery = useSellerReturnEvidenceMediaQuery(id, Boolean(item))

  const providersQuery = useQuery({
    queryKey: ['shipping-providers', 'active'],
    queryFn: async () => {
      const res = await orderApi.getShippingProviders()
      return Array.isArray(res.data) ? res.data : []
    },
    enabled: item?.status === 'APPROVED',
    staleTime: 5 * 60 * 1000,
  })

  const approveMutation = useApproveReturnMutation()
  const rejectMutation = useRejectReturnMutation()
  const shipMutation = useShipReturnMutation()
  const receiveMutation = useSellerReceiveReturnMutation()

  const approveForm = useForm({
    resolver: zodResolver(approveNoteSchema),
    defaultValues: { note: '' },
  })
  const rejectForm = useForm({
    resolver: zodResolver(rejectReturnSchema),
    defaultValues: { reason: '' },
  })
  const shipForm = useForm({
    resolver: zodResolver(shipReturnSchema),
    defaultValues: { returnProviderId: '', returnTrackingCode: '', note: '' },
  })
  const receiveForm = useForm({
    resolver: zodResolver(receiveReturnSchema),
    defaultValues: { restock: true, note: '' },
  })

  const isMutating =
    approveMutation.isPending ||
    rejectMutation.isPending ||
    shipMutation.isPending ||
    receiveMutation.isPending

  const evidenceList = parseEvidenceUrls(item?.evidenceUrls)

  const handleApprove = async (values) => {
    if (isMutating) return
    setFeedback(null)
    try {
      await approveMutation.mutateAsync({
        id,
        payload: { note: values.note?.trim() || null },
      })
      approveForm.reset()
      setFeedback({ type: 'success', message: 'Đã chấp nhận yêu cầu trả hàng.' })
    } catch (err) {
      setFeedback({ type: 'error', message: mapReturnErrorMessage(err) })
    }
  }

  const handleReject = async (values) => {
    if (isMutating) return
    setFeedback(null)
    try {
      await rejectMutation.mutateAsync({
        id,
        payload: { reason: values.reason.trim() },
      })
      rejectForm.reset()
      setRejectMode(false)
      setFeedback({ type: 'success', message: 'Đã từ chối yêu cầu trả hàng.' })
    } catch (err) {
      setFeedback({ type: 'error', message: mapReturnErrorMessage(err) })
    }
  }

  const handleShipReturn = async (values) => {
    if (isMutating) return
    setFeedback(null)
    try {
      await shipMutation.mutateAsync({
        id,
        payload: {
          returnProviderId: Number(values.returnProviderId),
          returnTrackingCode: values.returnTrackingCode.trim(),
          note: values.note?.trim() || null,
        },
      })
      shipForm.reset()
      setFeedback({ type: 'success', message: 'Đã cập nhật vận đơn chiều về (RETURN_SHIPPED).' })
    } catch (err) {
      setFeedback({ type: 'error', message: mapReturnErrorMessage(err) })
    }
  }

  const handleReceive = async (values) => {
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
        message: values.restock
          ? 'Đã xác nhận nhận hàng hoàn và cộng lại tồn kho.'
          : 'Đã xác nhận nhận hàng hoàn (không cộng lại tồn kho).',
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
            <Link to="/seller/returns">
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
                        Đơn cửa hàng: <span className="font-mono">{item.sellerOrderCode}</span> •{' '}
                        <Link
                          to={`/seller/orders/${item.sellerOrderId}`}
                          className="underline hover:text-primary"
                        >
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
                  <CardTitle className="text-base">Nội dung yêu cầu từ khách hàng</CardTitle>
                </CardHeader>
                <CardContent className="space-y-4 pt-4 text-sm">
                  <div className="grid gap-3 sm:grid-cols-2">
                    <div>
                      <p className="text-xs text-muted-foreground">Khách hàng</p>
                      <p className="mt-0.5 flex items-center gap-1.5 font-medium text-foreground">
                        <UserIcon className="size-3.5 text-primary" aria-hidden="true" />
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
                    title="Bằng chứng từ khách hàng"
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
                      <p className="font-semibold text-foreground">Ghi chú phản hồi của Store</p>
                      <p className="mt-1 text-muted-foreground">{item.sellerResponseNote}</p>
                    </div>
                  ) : null}

                  {item.disputeReason ? (
                    <div className="rounded-lg border border-orange-200 bg-orange-50/70 p-3 text-xs text-orange-900">
                      <p className="font-semibold">Khiếu nại của khách hàng</p>
                      <p className="mt-1">{item.disputeReason}</p>
                    </div>
                  ) : null}

                  {item.adminResolutionNote ? (
                    <div className="rounded-lg border border-indigo-200 bg-indigo-50/70 p-3 text-xs text-indigo-900">
                      <p className="font-semibold">Quyết định của Admin</p>
                      <p className="mt-1">{item.adminResolutionNote}</p>
                    </div>
                  ) : null}
                </CardContent>
              </Card>
            </div>

            <div className="space-y-5 lg:col-span-4">
              <Card className="border-border/80 shadow-sm">
                <CardHeader className="border-b border-border/60 pb-3">
                  <CardTitle className="text-base">Thao tác xử lý</CardTitle>
                </CardHeader>
                <CardContent className="space-y-4 pt-4">
                  {item.status === 'REQUESTED' ? (
                    !rejectMode ? (
                      <form
                        onSubmit={approveForm.handleSubmit(handleApprove)}
                        className="space-y-3"
                        noValidate
                      >
                        <div className="space-y-1.5">
                          <Label htmlFor="seller-approve-note">Ghi chú phản hồi (tùy chọn)</Label>
                          <textarea
                            id="seller-approve-note"
                            rows={2}
                            disabled={isMutating}
                            placeholder="Hướng dẫn đóng gói hoặc địa chỉ nhận hoàn..."
                            {...approveForm.register('note')}
                            className="flex w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                          />
                        </div>
                        <Button type="submit" disabled={isMutating} className="w-full font-semibold">
                          {approveMutation.isPending ? (
                            <Loader2 className="mr-1.5 size-4 animate-spin" aria-hidden="true" />
                          ) : (
                            <Check className="mr-1.5 size-4" aria-hidden="true" />
                          )}
                          Chấp nhận trả hàng
                        </Button>
                        <Button
                          type="button"
                          variant="outline"
                          disabled={isMutating}
                          onClick={() => setRejectMode(true)}
                          className="w-full border-red-200 text-red-600 hover:bg-red-50 hover:text-red-700"
                        >
                          <XCircle className="mr-1.5 size-4" aria-hidden="true" />
                          Từ chối yêu cầu
                        </Button>
                      </form>
                    ) : (
                      <form
                        onSubmit={rejectForm.handleSubmit(handleReject)}
                        className="space-y-3"
                        noValidate
                      >
                        <div className="space-y-1.5">
                          <Label htmlFor="seller-reject-reason">Lý do từ chối *</Label>
                          <textarea
                            id="seller-reject-reason"
                            rows={3}
                            disabled={isMutating}
                            placeholder="Nhập lý do từ chối rõ ràng..."
                            {...rejectForm.register('reason')}
                            className="flex w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                          />
                          {rejectForm.formState.errors.reason ? (
                            <p className="text-xs text-destructive">
                              {rejectForm.formState.errors.reason.message}
                            </p>
                          ) : null}
                        </div>
                        <div className="flex gap-2">
                          <Button
                            type="button"
                            variant="outline"
                            disabled={isMutating}
                            onClick={() => setRejectMode(false)}
                            className="flex-1"
                          >
                            Quay lại
                          </Button>
                          <Button
                            type="submit"
                            variant="destructive"
                            disabled={isMutating}
                            className="flex-1"
                          >
                            {rejectMutation.isPending ? (
                              <Loader2 className="mr-1 size-4 animate-spin" aria-hidden="true" />
                            ) : null}
                            Xác nhận từ chối
                          </Button>
                        </div>
                      </form>
                    )
                  ) : item.status === 'APPROVED' ? (
                    <form
                      onSubmit={shipForm.handleSubmit(handleShipReturn)}
                      className="space-y-3"
                      noValidate
                    >
                      <div className="space-y-1.5">
                        <Label htmlFor="return-provider">Đơn vị vận chuyển chiều về *</Label>
                        {providersQuery.isLoading ? (
                          <Skeleton className="h-10 w-full rounded-lg" />
                        ) : (
                          <select
                            id="return-provider"
                            disabled={isMutating}
                            {...shipForm.register('returnProviderId')}
                            className="flex h-10 w-full rounded-lg border border-input bg-background px-3 py-2 text-sm text-foreground outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                          >
                            <option value="">-- Chọn đơn vị vận chuyển --</option>
                            {(providersQuery.data || []).map((p) => (
                              <option key={p.id} value={String(p.id)}>
                                {p.name} ({p.code})
                              </option>
                            ))}
                          </select>
                        )}
                        {providersQuery.isError ? (
                          <p className="text-xs text-destructive">
                            Không tải được danh sách ĐVVC.{' '}
                            <button
                              type="button"
                              onClick={() => providersQuery.refetch()}
                              className="underline"
                            >
                              Thử lại
                            </button>
                          </p>
                        ) : null}
                        {shipForm.formState.errors.returnProviderId ? (
                          <p className="text-xs text-destructive">
                            {shipForm.formState.errors.returnProviderId.message}
                          </p>
                        ) : null}
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="return-tracking-code">Mã vận đơn chiều về *</Label>
                        <Input
                          id="return-tracking-code"
                          disabled={isMutating}
                          placeholder="VD: GHN-RET-001"
                          {...shipForm.register('returnTrackingCode')}
                        />
                        {shipForm.formState.errors.returnTrackingCode ? (
                          <p className="text-xs text-destructive">
                            {shipForm.formState.errors.returnTrackingCode.message}
                          </p>
                        ) : null}
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="return-ship-note">Ghi chú (tùy chọn)</Label>
                        <textarea
                          id="return-ship-note"
                          rows={2}
                          disabled={isMutating}
                          {...shipForm.register('note')}
                          className="flex w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                        />
                      </div>

                      <Button type="submit" disabled={isMutating} className="w-full font-semibold">
                        {shipMutation.isPending ? (
                          <Loader2 className="mr-1.5 size-4 animate-spin" aria-hidden="true" />
                        ) : (
                          <Truck className="mr-1.5 size-4" aria-hidden="true" />
                        )}
                        Cập nhật vận đơn chiều về
                      </Button>
                    </form>
                  ) : item.status === 'RETURN_SHIPPED' ? (
                    <form
                      onSubmit={receiveForm.handleSubmit(handleReceive)}
                      className="space-y-3"
                      noValidate
                    >
                      <label className="flex cursor-pointer items-start gap-2.5 rounded-lg border border-border/80 bg-muted/20 p-3 text-xs">
                        <input
                          type="checkbox"
                          disabled={isMutating}
                          {...receiveForm.register('restock')}
                          className="mt-0.5 accent-primary"
                        />
                        <div>
                          <span className="font-semibold text-foreground">
                            Cộng lại tồn kho sản phẩm (restock)
                          </span>
                          <p className="mt-0.5 text-muted-foreground">
                            Chỉ chọn nếu hàng hoàn còn nguyên vẹn và có thể bán lại. Hàng hỏng bỏ tích để không cộng kho.
                          </p>
                        </div>
                      </label>

                      <div className="space-y-1.5">
                        <Label htmlFor="seller-receive-note">Ghi chú nhận hàng (tùy chọn)</Label>
                        <textarea
                          id="seller-receive-note"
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
                        Xác nhận đã nhận hàng hoàn
                      </Button>
                    </form>
                  ) : (
                    <p className="rounded-lg bg-muted/40 p-3 text-xs text-muted-foreground">
                      Yêu cầu đang ở trạng thái <strong>{item.status}</strong>. Không có thao tác
                      cần xử lý từ Seller ở bước này.
                    </p>
                  )}
                </CardContent>
              </Card>

              <Card className="border-border/80 shadow-sm">
                <CardHeader className="border-b border-border/60 pb-3">
                  <div className="flex items-center gap-2">
                    <Banknote className="size-4 text-primary" aria-hidden="true" />
                    <CardTitle className="text-base">Giá trị hoàn tiền</CardTitle>
                  </div>
                </CardHeader>
                <CardContent className="space-y-2 pt-4 text-xs">
                  <div className="flex items-baseline justify-between">
                    <span className="text-muted-foreground">Số tiền hoàn</span>
                    <span className="text-xl font-bold text-primary tabular-nums">
                      {formatCurrency(item.refundAmount)}
                    </span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-muted-foreground">Hoàn phí ship</span>
                    <span className="font-medium text-foreground">
                      {item.includeShippingFee ? 'Có (Admin duyệt)' : 'Không'}
                    </span>
                  </div>
                  {item.returnTrackingCode ? (
                    <div className="flex items-center justify-between pt-2 border-t border-border/50">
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
