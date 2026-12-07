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
  Package,
  RefreshCw,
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

function ReturnDetailItemThumb({ src, alt }) {
  const [failedSrc, setFailedSrc] = useState(null)
  const showImage = Boolean(src && failedSrc !== src)

  return (
    <div className="h-16 w-16 shrink-0 overflow-hidden rounded-lg border border-slate-100 bg-slate-50">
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

function ReturnDetailSkeleton() {
  return (
    <div className="space-y-4">
      <div className="rounded-xl border border-slate-200/80 bg-white p-4 shadow-xs sm:p-5">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="space-y-2">
            <Skeleton className="h-6 w-52" />
            <Skeleton className="h-4 w-72 max-w-full" />
          </div>
          <Skeleton className="h-6 w-28 rounded-full" />
        </div>
      </div>
      <div className="rounded-xl border border-slate-200/80 bg-white p-4 shadow-xs sm:p-5">
        <Skeleton className="h-24 w-full rounded-lg" />
      </div>
      <div className="grid gap-4 lg:grid-cols-12">
        <div className="space-y-4 lg:col-span-8">
          <Skeleton className="h-64 w-full rounded-xl" />
          <Skeleton className="h-48 w-full rounded-xl" />
        </div>
        <div className="space-y-4 lg:col-span-4">
          <Skeleton className="h-52 w-full rounded-xl" />
          <Skeleton className="h-32 w-full rounded-xl" />
        </div>
      </div>
    </div>
  )
}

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

  const relatedItems = Array.isArray(item?.items) ? item.items : []

  return (
    <AppShell bleedMobile>
      <div className="min-h-[calc(100dvh-56px)] bg-slate-100 pb-10 md:bg-slate-50">
        <div className="border-b border-slate-200 bg-white">
          <div className="mx-auto flex max-w-[1040px] flex-col gap-3 px-3 py-3.5 sm:px-6 sm:py-4">
            <div className="flex items-center justify-between gap-3">
              <Button
                asChild
                variant="ghost"
                size="sm"
                className="-ml-2 h-8 px-2 text-slate-600 hover:bg-slate-100 hover:text-slate-900"
              >
                <Link to="/returns">
                  <ArrowLeft className="size-4" aria-hidden="true" />
                  Quay lại danh sách trả hàng
                </Link>
              </Button>
              {item ? (
                <Link
                  to={`/orders/${item.orderId}`}
                  className="text-xs font-medium text-blue-600 hover:text-blue-700 hover:underline"
                >
                  Xem đơn hàng
                </Link>
              ) : null}
            </div>

            <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
              <div className="min-w-0 space-y-1">
                <div className="flex flex-wrap items-center gap-2">
                  <h1 className="text-base font-semibold text-slate-900 sm:text-lg">
                    Chi tiết yêu cầu trả hàng
                  </h1>
                  {item ? (
                    <>
                      <span className="rounded-md bg-blue-50 px-2 py-0.5 font-mono text-sm font-semibold text-blue-700 break-all">
                        {item.returnCode}
                      </span>
                      <ReturnStatusBadge status={item.status} />
                    </>
                  ) : null}
                </div>
                {item ? (
                  <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-500">
                    <span className="inline-flex items-center gap-1.5 font-medium text-slate-700">
                      <Store className="size-3.5 shrink-0 text-blue-600" aria-hidden="true" />
                      <span className="truncate">{item.storeName || 'Cửa hàng'}</span>
                    </span>
                    <span className="text-slate-300" aria-hidden="true">
                      |
                    </span>
                    <span className="break-all">
                      Đơn cửa hàng:{' '}
                      <span className="font-mono font-medium text-slate-700">
                        {item.sellerOrderCode || '—'}
                      </span>
                    </span>
                  </div>
                ) : null}
              </div>
            </div>
          </div>
        </div>

        <div className="mx-auto max-w-[1040px] space-y-4 px-3 pt-4 sm:px-6 md:pt-5">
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
            <ReturnDetailSkeleton />
          ) : detailQuery.isError ? (
            <Alert variant="destructive" className="rounded-xl border-red-200 bg-white">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertTitle>Không thể tải chi tiết yêu cầu trả hàng</AlertTitle>
              <AlertDescription className="mt-1 space-y-3">
                <p>{mapReturnErrorMessage(detailQuery.error)}</p>
                <div className="flex flex-wrap gap-2">
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => detailQuery.refetch()}
                    disabled={detailQuery.isFetching}
                    className="h-8 border-red-200 bg-white text-red-700 hover:bg-red-50"
                  >
                    <RefreshCw
                      className={`mr-1.5 size-3.5 ${detailQuery.isFetching ? 'animate-spin' : ''}`}
                      aria-hidden="true"
                    />
                    Thử lại
                  </Button>
                  <Button asChild size="sm" variant="ghost" className="h-8 text-slate-700">
                    <Link to="/returns">Quay lại danh sách</Link>
                  </Button>
                </div>
              </AlertDescription>
            </Alert>
          ) : item ? (
            <>
              <Card className="rounded-xl border-slate-200/80 bg-white shadow-xs">
                <CardHeader className="border-b border-slate-100 pb-3">
                  <CardTitle className="text-sm font-semibold text-slate-900 sm:text-base">
                    Tiến trình xử lý trả hàng / hoàn tiền
                  </CardTitle>
                </CardHeader>
                <CardContent className="pt-4">
                  <ReturnTimeline returnRequest={item} />
                </CardContent>
              </Card>

              <div className="grid gap-4 lg:grid-cols-12">
                <div className="space-y-4 lg:col-span-8">
                  <Card className="rounded-xl border-slate-200/80 bg-white shadow-xs">
                    <CardHeader className="border-b border-slate-100 pb-3">
                      <CardTitle className="text-base font-semibold text-slate-900">
                        Thông tin yêu cầu & Bằng chứng
                      </CardTitle>
                    </CardHeader>
                    <CardContent className="space-y-4 pt-4 text-sm">
                      <dl className="grid gap-3 rounded-lg border border-slate-100 bg-slate-50/70 p-3.5 sm:grid-cols-2">
                        <div className="min-w-0">
                          <dt className="text-xs text-slate-500">Cửa hàng</dt>
                          <dd className="mt-0.5 flex items-center gap-1.5 font-medium text-slate-900">
                            <Store className="size-3.5 shrink-0 text-blue-600" aria-hidden="true" />
                            <span className="truncate">{item.storeName || '—'}</span>
                          </dd>
                        </div>
                        <div className="min-w-0">
                          <dt className="text-xs text-slate-500">Mã yêu cầu</dt>
                          <dd className="mt-0.5 font-mono font-medium text-slate-900 break-all">
                            {item.returnCode || '—'}
                          </dd>
                        </div>
                        <div className="min-w-0">
                          <dt className="text-xs text-slate-500">Mã đơn cửa hàng</dt>
                          <dd className="mt-0.5 font-mono font-medium text-slate-900 break-all">
                            {item.sellerOrderCode || '—'}
                          </dd>
                        </div>
                        <div className="min-w-0">
                          <dt className="text-xs text-slate-500">Mã đơn tổng</dt>
                          <dd className="mt-0.5 font-mono font-medium text-slate-900 break-all">
                            {item.orderCode ? (
                              <Link
                                to={`/orders/${item.orderId}`}
                                className="text-blue-600 hover:underline"
                              >
                                {item.orderCode}
                              </Link>
                            ) : (
                              '—'
                            )}
                          </dd>
                        </div>
                        <div className="min-w-0">
                          <dt className="text-xs text-slate-500">Lý do trả hàng</dt>
                          <dd className="mt-0.5 font-medium text-slate-900">
                            {getReturnReasonLabel(item.reasonType)}
                          </dd>
                        </div>
                        <div className="min-w-0">
                          <dt className="text-xs text-slate-500">Thời gian gửi yêu cầu</dt>
                          <dd className="mt-0.5 font-medium text-slate-900 tabular-nums">
                            {formatDateTime(item.createdAt)}
                          </dd>
                        </div>
                      </dl>

                      {relatedItems.length > 0 ? (
                        <div className="space-y-2">
                          <p className="text-xs font-medium text-slate-500">
                            Sản phẩm trong đơn ({relatedItems.length})
                          </p>
                          <div className="divide-y divide-slate-100 rounded-lg border border-slate-100 bg-white">
                            {relatedItems.map((product, idx) => (
                              <div
                                key={product.id ?? idx}
                                className="flex items-start gap-3 p-3"
                              >
                                <ReturnDetailItemThumb
                                  src={product.productImage}
                                  alt={product.productName || 'Sản phẩm'}
                                />
                                <div className="min-w-0 flex-1">
                                  <p className="line-clamp-2 text-sm font-medium text-slate-900">
                                    {product.productName || 'Sản phẩm'}
                                  </p>
                                  {product.variantDescription ? (
                                    <p className="mt-0.5 truncate text-xs text-slate-500">
                                      Phân loại: {product.variantDescription}
                                    </p>
                                  ) : null}
                                  {product.sku ? (
                                    <p className="mt-0.5 font-mono text-[11px] text-slate-400">
                                      SKU: {product.sku}
                                    </p>
                                  ) : null}
                                </div>
                                <div className="shrink-0 text-right">
                                  <p className="text-xs text-slate-500 tabular-nums">
                                    x{product.quantity ?? 1}
                                  </p>
                                  <p className="mt-0.5 text-xs text-slate-500 tabular-nums">
                                    {formatCurrency(product.unitPrice ?? 0)}
                                  </p>
                                  <p className="mt-0.5 text-sm font-semibold text-slate-900 tabular-nums">
                                    {formatCurrency(product.subtotal ?? 0)}
                                  </p>
                                </div>
                              </div>
                            ))}
                          </div>
                        </div>
                      ) : null}

                      <div>
                        <p className="text-xs font-medium text-slate-500">Mô tả chi tiết</p>
                        <p className="mt-1.5 whitespace-pre-line rounded-lg border border-slate-100 bg-slate-50 p-3.5 text-sm leading-relaxed text-slate-800">
                          {item.reasonDetail || 'Không có mô tả chi tiết.'}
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
                          <p className="text-xs font-medium text-slate-500">
                            Minh chứng URL cũ (legacy)
                          </p>
                          <ul className="mt-1.5 space-y-1">
                            {evidenceList.map((url, idx) => (
                              <li key={idx}>
                                <a
                                  href={url}
                                  target="_blank"
                                  rel="noreferrer"
                                  className="inline-flex items-center gap-1 text-xs font-medium text-blue-600 underline break-all hover:text-blue-700"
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
                        <div className="rounded-lg border border-slate-200 bg-slate-50 p-3.5 text-xs">
                          <p className="font-semibold text-slate-900">Phản hồi từ cửa hàng</p>
                          <p className="mt-1 whitespace-pre-line leading-relaxed text-slate-700">
                            {item.sellerResponseNote}
                          </p>
                        </div>
                      ) : null}

                      {item.disputeReason ? (
                        <div className="rounded-lg border border-orange-200 bg-orange-50/70 p-3.5 text-xs text-orange-950">
                          <p className="font-semibold">Nội dung khiếu nại của bạn</p>
                          <p className="mt-1 whitespace-pre-line leading-relaxed">
                            {item.disputeReason}
                          </p>
                        </div>
                      ) : null}

                      {item.adminResolutionNote ? (
                        <div className="rounded-lg border border-indigo-200 bg-indigo-50/70 p-3.5 text-xs text-indigo-950">
                          <p className="font-semibold">Kết luận xử lý từ Admin</p>
                          <p className="mt-1 whitespace-pre-line leading-relaxed">
                            {item.adminResolutionNote}
                          </p>
                        </div>
                      ) : null}
                    </CardContent>
                  </Card>
                </div>

                <div className="space-y-4 lg:col-span-4">
                  <Card className="rounded-xl border-slate-200/80 bg-white shadow-xs">
                    <CardHeader className="border-b border-slate-100 pb-3">
                      <div className="flex items-center justify-between gap-2">
                        <div className="flex items-center gap-2">
                          <Banknote className="size-4 text-blue-600" aria-hidden="true" />
                          <CardTitle className="text-base font-semibold text-slate-900">
                            Thông tin hoàn tiền
                          </CardTitle>
                        </div>
                        <ReturnStatusBadge status={item.status} />
                      </div>
                    </CardHeader>
                    <CardContent className="space-y-3 pt-4 text-xs">
                      <div className="flex items-baseline justify-between gap-2 rounded-lg bg-blue-50/60 px-3 py-2.5">
                        <span className="font-medium text-slate-600">Số tiền hoàn</span>
                        <span className="text-xl font-bold text-blue-600 tabular-nums">
                          {formatCurrency(item.refundAmount ?? 0)}
                        </span>
                      </div>

                      <div className="flex items-center justify-between gap-2">
                        <span className="text-slate-500">Hoàn phí vận chuyển</span>
                        <span className="font-medium text-slate-900">
                          {item.includeShippingFee ? 'Có (được duyệt)' : 'Không'}
                        </span>
                      </div>

                      {item.refundBankName ||
                      item.refundBankAccountMasked ||
                      item.refundAccountHolder ? (
                        <div className="space-y-1 rounded-lg border border-slate-100 bg-slate-50 p-3">
                          <p className="font-semibold text-slate-900">Tài khoản nhận hoàn tiền</p>
                          {item.refundBankName ? (
                            <p className="text-slate-600">Ngân hàng: {item.refundBankName}</p>
                          ) : null}
                          {item.refundBankAccountMasked ? (
                            <p className="font-mono text-slate-600 break-all">
                              STK: {item.refundBankAccountMasked}
                            </p>
                          ) : null}
                          {item.refundAccountHolder ? (
                            <p className="text-slate-600">Chủ TK: {item.refundAccountHolder}</p>
                          ) : null}
                        </div>
                      ) : null}

                      {item.refundReference ? (
                        <div className="flex items-center justify-between gap-2 border-t border-slate-100 pt-2.5">
                          <span className="text-slate-500">Mã tham chiếu hoàn tiền</span>
                          <span className="font-mono font-semibold text-emerald-700 break-all text-right">
                            {item.refundReference}
                          </span>
                        </div>
                      ) : null}
                    </CardContent>
                  </Card>

                  {item.returnTrackingCode || item.returnProviderName ? (
                    <Card className="rounded-xl border-slate-200/80 bg-white shadow-xs">
                      <CardHeader className="border-b border-slate-100 pb-3">
                        <div className="flex items-center gap-2">
                          <Truck className="size-4 text-blue-600" aria-hidden="true" />
                          <CardTitle className="text-base font-semibold text-slate-900">
                            Vận đơn chiều về
                          </CardTitle>
                        </div>
                      </CardHeader>
                      <CardContent className="space-y-2.5 pt-4 text-xs">
                        {item.returnProviderName ? (
                          <div className="flex justify-between gap-2">
                            <span className="text-slate-500">Đơn vị vận chuyển</span>
                            <span className="font-medium text-slate-900 text-right">
                              {item.returnProviderName}
                            </span>
                          </div>
                        ) : null}
                        {item.returnTrackingCode ? (
                          <div className="flex items-center justify-between gap-2">
                            <span className="text-slate-500">Mã vận đơn</span>
                            <TrackingCodeBadge trackingCode={item.returnTrackingCode} />
                          </div>
                        ) : null}
                        {item.returnShippedAt ? (
                          <div className="flex justify-between gap-2">
                            <span className="text-slate-500">Thời gian gửi</span>
                            <span className="text-slate-900 tabular-nums text-right">
                              {formatDateTime(item.returnShippedAt)}
                            </span>
                          </div>
                        ) : null}
                      </CardContent>
                    </Card>
                  ) : null}

                  {canCancel ? (
                    <Card className="rounded-xl border-slate-200/80 bg-white shadow-xs">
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
                            <p className="text-xs text-slate-600">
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
                                  <Loader2
                                    className="mr-1 size-3.5 animate-spin"
                                    aria-hidden="true"
                                  />
                                ) : null}
                                Xác nhận hủy
                              </Button>
                            </div>
                          </div>
                        )}
                      </CardContent>
                    </Card>
                  ) : null}

                  {canDispute ? (
                    <Card className="rounded-xl border-orange-200 bg-white shadow-xs">
                      <CardHeader className="border-b border-orange-100 pb-3">
                        <div className="flex items-center gap-2">
                          <MessageSquareWarning
                            className="size-4 shrink-0 text-orange-600"
                            aria-hidden="true"
                          />
                          <CardTitle className="text-base font-semibold text-slate-900">
                            Gửi khiếu nại lên Admin
                          </CardTitle>
                        </div>
                        <CardDescription className="text-xs text-slate-500">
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
                            <Label htmlFor="dispute-reason" className="text-xs text-slate-700">
                              Lý do khiếu nại *
                            </Label>
                            <textarea
                              id="dispute-reason"
                              rows={4}
                              disabled={disputeMutation.isPending}
                              placeholder="Nêu rõ lý do bạn không đồng ý với quyết định từ chối của cửa hàng..."
                              {...disputeForm.register('reason')}
                              className="flex w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 outline-none placeholder:text-slate-400 focus-visible:border-blue-500 focus-visible:ring-2 focus-visible:ring-blue-500/20"
                            />
                            {disputeForm.formState.errors.reason ? (
                              <p className="text-xs text-destructive">
                                {disputeForm.formState.errors.reason.message}
                              </p>
                            ) : null}
                          </div>
                          <Button
                            type="submit"
                            disabled={disputeMutation.isPending}
                            className="w-full bg-blue-600 text-white hover:bg-blue-700"
                          >
                            {disputeMutation.isPending ? (
                              <Loader2
                                className="mr-1.5 size-4 animate-spin"
                                aria-hidden="true"
                              />
                            ) : null}
                            Gửi khiếu nại
                          </Button>
                        </form>
                      </CardContent>
                    </Card>
                  ) : null}
                </div>
              </div>
            </>
          ) : null}
        </div>
      </div>
    </AppShell>
  )
}
