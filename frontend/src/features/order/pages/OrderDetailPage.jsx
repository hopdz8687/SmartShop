import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  ArrowLeft,
  Banknote,
  CheckCircle2,
  CreditCard,
  Loader2,
  Package,
  RotateCcw,
  Store,
  Ticket,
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
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { orderApi } from '@/features/order/api/orderApi'
import { CancelOrderDialog } from '@/features/order/components/CancelOrderDialog'
import { CustomerShipmentTracking } from '@/features/order/components/CustomerShipmentTracking'
import { OrderAmountSummary } from '@/features/order/components/OrderAmountSummary'
import {
  OrderStatusBadge,
  PaymentStatusBadge,
} from '@/features/order/components/OrderStatusBadge'
import { OrderStatusStepper } from '@/features/order/components/OrderStatusStepper'
import { RecipientInfoCard } from '@/features/order/components/RecipientInfoCard'
import { CreateReturnDialog } from '@/features/returns/components/CreateReturnDialog'
import { useCreateReturnMutation } from '@/features/returns/hooks/useReturns'
import {
  useCreateVnPayPaymentMutation,
  useRetryVnPayPaymentMutation,
} from '@/features/payment/hooks/useVnPay'
import { mapVnPayErrorMessage } from '@/features/payment/utils/vnpayFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'
import { customerReviewApi } from '@/features/review/api/customerReviewApi'
import { DeleteReviewDialog } from '@/features/review/components/DeleteReviewDialog'
import { OrderReviewEligibilityBar } from '@/features/review/components/OrderReviewEligibilityBar'
import { ReviewFormDialog } from '@/features/review/components/ReviewFormDialog'
import {
  useCreateProductReviewMutation,
  useCreateStoreReviewMutation,
  useDeleteProductReviewMutation,
  useDeleteStoreReviewMutation,
  useOrderReviewStatus,
  useUpdateProductReviewMutation,
  useUpdateStoreReviewMutation,
} from '@/features/review/hooks/useCustomerReviews'
import { mapReviewErrorMessage } from '@/features/review/utils/reviewFormatters'

export function OrderDetailPage() {
  const { id } = useParams()
  const queryClient = useQueryClient()
  const [cancelTarget, setCancelTarget] = useState(null)
  const [cancelError, setCancelError] = useState(null)
  const [returnTarget, setReturnTarget] = useState(null)
  const [feedback, setFeedback] = useState(null)
  const [vnpayError, setVnpayError] = useState(null)
  const [reviewFormTarget, setReviewFormTarget] = useState(null)
  const [editingInitialReview, setEditingInitialReview] = useState(null)
  const [isLoadingEditReview, setIsLoadingEditReview] = useState(false)
  const [reviewFormError, setReviewFormError] = useState(null)
  const [deleteReviewTarget, setDeleteReviewTarget] = useState(null)
  const [deleteReviewError, setDeleteReviewError] = useState(null)
  const createReturnMutation = useCreateReturnMutation()
  const createVnPayMutation = useCreateVnPayPaymentMutation()
  const retryVnPayMutation = useRetryVnPayPaymentMutation()

  const createProductReviewMutation = useCreateProductReviewMutation({
    orderId: id,
    productId: reviewFormTarget?.productId,
  })
  const updateProductReviewMutation = useUpdateProductReviewMutation({
    orderId: id,
    productId: reviewFormTarget?.productId,
  })
  const deleteProductReviewMutation = useDeleteProductReviewMutation({
    orderId: id,
    productId: deleteReviewTarget?.productId,
  })
  const createStoreReviewMutation = useCreateStoreReviewMutation({
    orderId: id,
    storeId: reviewFormTarget?.storeId,
  })
  const updateStoreReviewMutation = useUpdateStoreReviewMutation({
    orderId: id,
    storeId: reviewFormTarget?.storeId,
  })
  const deleteStoreReviewMutation = useDeleteStoreReviewMutation({
    orderId: id,
    storeId: deleteReviewTarget?.storeId,
  })

  const orderQuery = useQuery({
    queryKey: ['orders', 'detail', id],
    queryFn: async () => {
      const res = await orderApi.getOrderDetail(id)
      return res.data
    },
    enabled: Boolean(id),
  })

  const cancelMutation = useMutation({
    mutationFn: ({ sellerOrderId, payload }) =>
      orderApi.cancelSellerOrderByCustomer(sellerOrderId, payload),
    onMutate: () => {
      setCancelError(null)
      setFeedback(null)
    },
    onSuccess: (_res, vars) => {
      setCancelTarget(null)
      setFeedback({
        type: 'success',
        message: `Đã hủy đơn ${vars.label} thành công.`,
      })
      queryClient.invalidateQueries({ queryKey: ['orders', 'detail', id] })
      queryClient.invalidateQueries({ queryKey: ['orders', 'my'] })
      queryClient.invalidateQueries({ queryKey: ['public', 'products'] })
    },
    onError: (err) => {
      setCancelError(err?.message || 'Không thể hủy đơn hàng này.')
    },
  })

  const order = orderQuery.data
  const reviewStatusQuery = useOrderReviewStatus(id, Boolean(order?.id))

  const sellerReviewStatusById = new Map()
  const itemReviewStatusById = new Map()
  for (const soStatus of reviewStatusQuery.data?.sellerOrders || []) {
    sellerReviewStatusById.set(soStatus.sellerOrderId, soStatus)
    for (const itemStatus of soStatus.items || []) {
      itemReviewStatusById.set(itemStatus.orderItemId, itemStatus)
    }
  }

  const openCreateReview = ({ targetType, sellerOrderId, orderItemId, productId, storeId, title, subtitle }) => {
    setReviewFormError(null)
    setEditingInitialReview(null)
    setIsLoadingEditReview(false)
    setReviewFormTarget({
      mode: 'create',
      targetType,
      sellerOrderId,
      orderItemId,
      productId,
      storeId,
      reviewId: null,
      title,
      subtitle,
    })
  }

  const openEditReview = async ({
    targetType,
    sellerOrderId,
    orderItemId,
    productId,
    storeId,
    reviewId,
    title,
    subtitle,
  }) => {
    setReviewFormError(null)
    setEditingInitialReview(null)
    setIsLoadingEditReview(true)
    setReviewFormTarget({
      mode: 'edit',
      targetType,
      sellerOrderId,
      orderItemId,
      productId,
      storeId,
      reviewId,
      title,
      subtitle,
    })

    try {
      const existing = await customerReviewApi.findExistingReviewForEdit({
        targetType,
        targetId: targetType === 'PRODUCT' ? productId : storeId,
        reviewId,
      })
      if (!existing) {
        setReviewFormError('Không thể tải nội dung đánh giá hiện tại. Vui lòng thử lại.')
      } else {
        setEditingInitialReview(existing)
      }
    } catch (err) {
      setReviewFormError(mapReviewErrorMessage(err, 'Không thể tải đánh giá hiện tại.'))
    } finally {
      setIsLoadingEditReview(false)
    }
  }

  const isReviewSubmitting =
    createProductReviewMutation.isPending ||
    updateProductReviewMutation.isPending ||
    createStoreReviewMutation.isPending ||
    updateStoreReviewMutation.isPending

  const isDeleteReviewPending =
    deleteProductReviewMutation.isPending || deleteStoreReviewMutation.isPending

  const handleReviewFormSubmit = async ({ rating, comment, mediaIds }) => {
    if (!reviewFormTarget) return
    setReviewFormError(null)
    setFeedback(null)

    try {
      if (reviewFormTarget.mode === 'create') {
        if (reviewFormTarget.targetType === 'PRODUCT') {
          await createProductReviewMutation.mutateAsync({
            orderItemId: reviewFormTarget.orderItemId,
            rating,
            comment: comment || undefined,
            mediaIds,
          })
        } else {
          await createStoreReviewMutation.mutateAsync({
            sellerOrderId: reviewFormTarget.sellerOrderId,
            rating,
            comment: comment || undefined,
            mediaIds,
          })
        }
        setFeedback({ type: 'success', message: 'Đã gửi đánh giá thành công.' })
      } else {
        const payload = {
          rating,
          comment: comment || undefined,
          mediaIds,
        }
        if (reviewFormTarget.targetType === 'PRODUCT') {
          await updateProductReviewMutation.mutateAsync({
            reviewId: reviewFormTarget.reviewId,
            payload,
          })
        } else {
          await updateStoreReviewMutation.mutateAsync({
            reviewId: reviewFormTarget.reviewId,
            payload,
          })
        }
        setFeedback({ type: 'success', message: 'Đã cập nhật đánh giá thành công.' })
      }
      setReviewFormTarget(null)
      setEditingInitialReview(null)
    } catch (err) {
      setReviewFormError(mapReviewErrorMessage(err, 'Không thể lưu đánh giá.'))
    }
  }

  const handleConfirmDeleteReview = async () => {
    if (!deleteReviewTarget) return
    setDeleteReviewError(null)
    setFeedback(null)

    try {
      if (deleteReviewTarget.targetType === 'PRODUCT') {
        await deleteProductReviewMutation.mutateAsync(deleteReviewTarget.reviewId)
      } else {
        await deleteStoreReviewMutation.mutateAsync(deleteReviewTarget.reviewId)
      }
      setDeleteReviewTarget(null)
      setFeedback({ type: 'success', message: 'Đã xóa đánh giá thành công.' })
    } catch (err) {
      setDeleteReviewError(mapReviewErrorMessage(err, 'Không thể xóa đánh giá.'))
    }
  }
  const appliedVouchers = Array.isArray(order?.appliedVouchers)
    ? order.appliedVouchers
    : []
  const storeNameById = new Map(
    (order?.sellerOrders || []).map((so) => [so.storeId, so.storeName]),
  )

  return (
    <AppShell>
      <div className="space-y-6">
        <div>
          <Button asChild variant="ghost" size="sm" className="-ml-2 text-muted-foreground">
            <Link to="/orders">
              <ArrowLeft className="size-4" aria-hidden="true" />
              Quay lại danh sách đơn mua
            </Link>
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
                <AlertTitle>Thành công</AlertTitle>
                <AlertDescription className="text-green-800/90">
                  {feedback.message}
                </AlertDescription>
              </Alert>
            </motion.div>
          )}
        </AnimatePresence>

        {orderQuery.isLoading ? (
          <div className="space-y-5" aria-busy="true" aria-label="Đang tải chi tiết đơn hàng">
            <Skeleton className="h-24 w-full rounded-xl" />
            <Skeleton className="h-36 w-full rounded-xl" />
            <Skeleton className="h-52 w-full rounded-xl" />
          </div>
        ) : orderQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải chi tiết đơn hàng</AlertTitle>
            <AlertDescription>
              {orderQuery.error?.message ||
                'Đơn hàng không tồn tại hoặc bạn không có quyền xem đơn hàng này.'}
            </AlertDescription>
          </Alert>
        ) : order ? (
          <motion.div
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ duration: 0.2 }}
            className="space-y-6"
          >
            {/* Order Status Progress Stepper */}
            <OrderStatusStepper
              orderStatus={order.orderStatus}
              sellerOrders={order.sellerOrders || []}
            />

            {/* Header Summary */}
            <Card className="border-border/80 shadow-sm">
              <CardHeader className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  <CardTitle className="flex flex-wrap items-center gap-2.5 text-xl">
                    <span>Đơn hàng</span>
                    <span className="font-mono text-primary">{order.orderCode}</span>
                    <OrderStatusBadge status={order.orderStatus} />
                  </CardTitle>
                  <CardDescription className="mt-1">
                    Đặt lúc: {formatDateTime(order.createdAt)}
                  </CardDescription>
                </div>

                <div className="text-left sm:text-right">
                  <p className="text-xs text-muted-foreground">Tổng thanh toán</p>
                  <p className="text-2xl font-bold text-primary tabular-nums">
                    {formatCurrency(order.totalAmount)}
                  </p>
                </div>
              </CardHeader>
            </Card>

            {order.orderStatus !== 'CANCELLED' &&
              (order.sellerOrders || []).some(
                (so) =>
                  so.status !== 'CANCELLED' &&
                  so.payment?.paymentMethod === 'VNPAY' &&
                  so.payment?.paymentStatus === 'PENDING',
              ) && (
                <Card className="border-blue-200 bg-blue-50/40 shadow-sm">
                  <CardContent className="flex flex-col gap-4 p-5 sm:flex-row sm:items-center sm:justify-between">
                    <div className="space-y-1">
                      <p className="flex items-center gap-2 text-sm font-semibold text-foreground">
                        <CreditCard className="size-4 text-primary" aria-hidden="true" />
                        Đơn hàng chờ thanh toán qua VNPay
                      </p>
                      <p className="text-xs text-muted-foreground">
                        Nếu bạn chưa hoàn tất giao dịch hoặc giao dịch trước đã hết hạn/thất bại,
                        bạn có thể khởi tạo hoặc thanh toán lại trong thời hạn đơn hàng (30 phút).
                      </p>
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      <Button
                        type="button"
                        size="sm"
                        disabled={createVnPayMutation.isPending || retryVnPayMutation.isPending}
                        onClick={() => {
                          setVnpayError(null)
                          createVnPayMutation.mutate(order.id, {
                            onSuccess: (res) => {
                              if (res?.paymentUrl) {
                                window.location.assign(res.paymentUrl)
                              } else {
                                setVnpayError('Không nhận được liên kết thanh toán VNPay.')
                              }
                            },
                            onError: (err) => setVnpayError(mapVnPayErrorMessage(err)),
                          })
                        }}
                        className="cursor-pointer"
                      >
                        {createVnPayMutation.isPending ? (
                          <Loader2 className="mr-1.5 size-4 animate-spin" aria-hidden="true" />
                        ) : (
                          <CreditCard className="mr-1.5 size-4" aria-hidden="true" />
                        )}
                        Thanh toán VNPay
                      </Button>

                      <Button
                        type="button"
                        size="sm"
                        variant="outline"
                        disabled={createVnPayMutation.isPending || retryVnPayMutation.isPending}
                        onClick={() => {
                          setVnpayError(null)
                          retryVnPayMutation.mutate(order.id, {
                            onSuccess: (res) => {
                              if (res?.paymentUrl) {
                                window.location.assign(res.paymentUrl)
                              } else {
                                setVnpayError('Không nhận được liên kết thanh toán VNPay mới.')
                              }
                            },
                            onError: (err) => setVnpayError(mapVnPayErrorMessage(err)),
                          })
                        }}
                        className="cursor-pointer bg-background"
                      >
                        {retryVnPayMutation.isPending ? (
                          <Loader2 className="mr-1.5 size-4 animate-spin" aria-hidden="true" />
                        ) : (
                          <RotateCcw className="mr-1.5 size-4" aria-hidden="true" />
                        )}
                        Thanh toán lại (Retry)
                      </Button>
                    </div>
                  </CardContent>
                  {vnpayError && (
                    <div className="border-t border-blue-200/70 px-5 py-3">
                      <Alert variant="destructive">
                        <AlertCircle className="size-4" aria-hidden="true" />
                        <AlertTitle>Không thể thực hiện thanh toán VNPay</AlertTitle>
                        <AlertDescription>{vnpayError}</AlertDescription>
                      </Alert>
                    </div>
                  )}
                </Card>
              )}

            {/* Recipient & Address Snapshot */}
            <RecipientInfoCard
              title="Thông tin người nhận & Địa chỉ giao hàng"
              recipientName={order.recipientName}
              recipientPhone={order.recipientPhone}
              shippingAddress={order.shippingAddress}
              shippingWard={order.shippingWard}
              shippingDistrict={order.shippingDistrict}
              shippingProvince={order.shippingProvince}
              customerNote={order.customerNote}
              noteLabel="Ghi chú của bạn"
              columns={2}
            />

            {/* Seller Orders */}
            <div className="space-y-4">
              <h2 className="text-base font-semibold text-foreground">
                Chi tiết theo từng cửa hàng ({order.sellerOrders?.length || 0})
              </h2>

              {(order.sellerOrders || []).map((so) => (
                <Card key={so.id} className="overflow-hidden border-border/80 shadow-sm">
                  <CardHeader className="flex flex-col gap-2 border-b border-border/60 bg-muted/20 py-3.5 sm:flex-row sm:items-center sm:justify-between">
                    <div className="flex flex-wrap items-center gap-2">
                      <Store className="size-4 text-primary" aria-hidden="true" />
                      <span className="text-sm font-semibold text-foreground">
                        {so.storeName}
                      </span>
                      <span className="font-mono text-xs text-muted-foreground">
                        ({so.sellerOrderCode})
                      </span>
                    </div>

                    <div className="flex flex-wrap items-center gap-2">
                      <OrderStatusBadge status={so.status} />
                      {so.payment && (
                        <PaymentStatusBadge
                          status={so.payment.paymentStatus}
                          method={so.payment.paymentMethod}
                        />
                      )}
                      {so.status === 'PENDING' && (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => {
                            setCancelError(null)
                            setCancelTarget({
                              id: so.id,
                              label: `${so.sellerOrderCode} (${so.storeName})`,
                            })
                          }}
                          className="h-7 cursor-pointer border-red-200 px-2.5 text-xs text-red-600 hover:bg-red-50 hover:text-red-700"
                        >
                          <XCircle className="size-3.5" aria-hidden="true" />
                          Hủy đơn
                        </Button>
                      )}
                      {so.status === 'DELIVERED' && (
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => {
                            createReturnMutation.reset()
                            setReturnTarget(so)
                          }}
                          className="h-7 cursor-pointer px-2.5 text-xs"
                        >
                          <RotateCcw className="size-3.5" aria-hidden="true" />
                          Yêu cầu trả hàng
                        </Button>
                      )}
                    </div>
                  </CardHeader>

                  <CardContent className="divide-y divide-border/50 pt-2">
                    <CustomerShipmentTracking shipment={so.shipment} sellerOrder={so} />

                    {(so.items || []).map((item) => {
                      const itemReviewStatus = itemReviewStatusById.get(item.id)
                      const productEligibility = itemReviewStatus?.productReview
                      return (
                        <div key={item.id} className="space-y-2.5 py-3.5">
                          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                            <div className="flex min-w-0 items-center gap-3">
                              <div className="size-16 shrink-0 overflow-hidden rounded-lg border border-border bg-muted/30">
                                {item.productImage ? (
                                  <img
                                    src={item.productImage}
                                    alt={item.productName}
                                    className="h-full w-full object-cover"
                                  />
                                ) : (
                                  <div className="flex h-full w-full items-center justify-center text-muted-foreground/50">
                                    <Package className="size-6" aria-hidden="true" />
                                  </div>
                                )}
                              </div>

                              <div className="min-w-0 space-y-0.5">
                                <p className="font-medium text-foreground">
                                  {item.productName}
                                </p>
                                <p className="text-xs text-muted-foreground">
                                  {item.variantDescription || 'Mặc định'} • SKU:{' '}
                                  <span className="font-mono">{item.sku}</span>
                                </p>
                                <p className="text-xs text-muted-foreground tabular-nums">
                                  {formatCurrency(item.unitPrice)} × {item.quantity}
                                </p>
                              </div>
                            </div>

                            <div className="text-left sm:text-right">
                              <p className="text-sm font-bold text-foreground tabular-nums">
                                {formatCurrency(item.subtotal)}
                              </p>
                            </div>
                          </div>

                          {productEligibility && (
                            <OrderReviewEligibilityBar
                              eligibility={productEligibility}
                              label="Đánh giá sản phẩm"
                              onCreate={() =>
                                openCreateReview({
                                  targetType: 'PRODUCT',
                                  sellerOrderId: so.id,
                                  orderItemId: item.id,
                                  productId: itemReviewStatus?.productId ?? item.productId,
                                  storeId: so.storeId,
                                  title: item.productName,
                                  subtitle: item.variantDescription || 'Mặc định',
                                })
                              }
                              onEdit={() =>
                                openEditReview({
                                  targetType: 'PRODUCT',
                                  sellerOrderId: so.id,
                                  orderItemId: item.id,
                                  productId: itemReviewStatus?.productId ?? item.productId,
                                  storeId: so.storeId,
                                  reviewId: productEligibility.reviewId,
                                  title: item.productName,
                                  subtitle: item.variantDescription || 'Mặc định',
                                })
                              }
                              onDelete={() => {
                                setDeleteReviewError(null)
                                setDeleteReviewTarget({
                                  targetType: 'PRODUCT',
                                  reviewId: productEligibility.reviewId,
                                  productId: itemReviewStatus?.productId ?? item.productId,
                                  label: `đánh giá sản phẩm "${item.productName}"`,
                                })
                              }}
                            />
                          )}
                        </div>
                      )
                    })}

                    {reviewStatusQuery.isLoading ? (
                      <div className="py-3">
                        <Skeleton className="h-11 w-full rounded-lg" />
                      </div>
                    ) : sellerReviewStatusById.get(so.id)?.storeReview ? (
                      <div className="py-3">
                        <OrderReviewEligibilityBar
                          eligibility={sellerReviewStatusById.get(so.id).storeReview}
                          label={`Đánh giá cửa hàng ${so.storeName}`}
                          onCreate={() =>
                            openCreateReview({
                              targetType: 'STORE',
                              sellerOrderId: so.id,
                              storeId: so.storeId,
                              title: so.storeName,
                              subtitle: `Đơn cửa hàng ${so.sellerOrderCode}`,
                            })
                          }
                          onEdit={() =>
                            openEditReview({
                              targetType: 'STORE',
                              sellerOrderId: so.id,
                              storeId: so.storeId,
                              reviewId: sellerReviewStatusById.get(so.id).storeReview.reviewId,
                              title: so.storeName,
                              subtitle: `Đơn cửa hàng ${so.sellerOrderCode}`,
                            })
                          }
                          onDelete={() => {
                            setDeleteReviewError(null)
                            setDeleteReviewTarget({
                              targetType: 'STORE',
                              reviewId: sellerReviewStatusById.get(so.id).storeReview.reviewId,
                              storeId: so.storeId,
                              label: `đánh giá cửa hàng "${so.storeName}"`,
                            })
                          }}
                        />
                      </div>
                    ) : null}

                    <div className="flex flex-col gap-3 pt-3 text-sm sm:flex-row sm:items-end sm:justify-between">
                      <div className="flex items-center gap-1.5 text-xs text-muted-foreground">
                        <Banknote className="size-4 text-primary" aria-hidden="true" />
                        <span>
                          Thanh toán {so.payment?.paymentMethod || 'COD'}:{' '}
                          <strong className="text-foreground tabular-nums">
                            {formatCurrency(so.payment?.amount ?? so.totalAmount)}
                          </strong>
                        </span>
                      </div>

                      <div className="sm:min-w-[240px]">
                        <OrderAmountSummary
                          subtotal={so.subtotal}
                          shippingFee={so.shippingFee}
                          discountAmount={so.discountAmount}
                          totalAmount={so.totalAmount}
                          totalLabel="Tổng đơn cửa hàng"
                          compact
                        />
                      </div>
                    </div>
                  </CardContent>
                </Card>
              ))}
            </div>

            {/* Applied Vouchers Snapshot */}
            <Card className="border-border/80 shadow-sm">
              <CardHeader className="border-b border-border/60 py-3.5">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <Ticket className="size-4 text-primary" aria-hidden="true" />
                    <CardTitle className="text-base">Voucher đã áp dụng</CardTitle>
                  </div>
                  {appliedVouchers.length > 0 && (
                    <span className="rounded-full bg-primary/10 px-2.5 py-0.5 text-xs font-semibold text-primary">
                      {appliedVouchers.length} mã
                    </span>
                  )}
                </div>
              </CardHeader>
              <CardContent className="pt-4">
                {appliedVouchers.length === 0 ? (
                  <p className="text-sm text-muted-foreground">
                    Đơn hàng này không có voucher đang áp dụng.
                  </p>
                ) : (
                  <div className="space-y-2.5">
                    {appliedVouchers.map((voucher) => {
                      const isStoreVoucher = voucher.scopeType === 'STORE'
                      const storeLabel = isStoreVoucher
                        ? storeNameById.get(voucher.storeId) ||
                          (voucher.storeId != null ? `Cửa hàng #${voucher.storeId}` : 'Cửa hàng')
                        : 'Toàn sàn SmartShop'

                      return (
                        <div
                          key={`${voucher.scopeType}-${voucher.storeId || 'ALL'}-${voucher.voucherCode}`}
                          className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-border/70 bg-muted/20 px-3.5 py-2.5 text-sm"
                        >
                          <div className="min-w-0 space-y-0.5">
                            <div className="flex flex-wrap items-center gap-2">
                              <span
                                className={`inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[10px] font-semibold uppercase ${
                                  isStoreVoucher
                                    ? 'bg-sky-500/10 text-sky-700 dark:text-sky-300'
                                    : 'bg-primary/10 text-primary'
                                }`}
                              >
                                {isStoreVoucher ? 'Shop Voucher' : 'Platform Voucher'}
                              </span>
                              <span className="font-mono text-xs font-semibold text-foreground">
                                {voucher.voucherCode}
                              </span>
                            </div>
                            <p className="truncate font-medium text-foreground">
                              {voucher.voucherName || voucher.voucherCode}
                            </p>
                            <p className="text-xs text-muted-foreground">
                              Áp dụng cho: {storeLabel}
                            </p>
                          </div>

                          <span className="shrink-0 font-bold text-emerald-700 tabular-nums">
                            -{formatCurrency(voucher.discountAmount)}
                          </span>
                        </div>
                      )
                    })}
                  </div>
                )}
              </CardContent>
            </Card>

            {/* Order Totals */}
            <Card className="border-border/80 shadow-sm">
              <CardContent className="space-y-2 pt-5 text-sm">
                <div className="flex justify-between text-muted-foreground">
                  <span>Tạm tính</span>
                  <span className="font-medium text-foreground tabular-nums">
                    {formatCurrency(order.subtotal)}
                  </span>
                </div>
                <div className="flex justify-between text-muted-foreground">
                  <span>Phí vận chuyển</span>
                  <span className="font-medium text-foreground tabular-nums">
                    {formatCurrency(order.shippingFee)}
                  </span>
                </div>
                <div className="flex justify-between text-muted-foreground">
                  <span>Giảm giá voucher</span>
                  <span
                    className={`font-medium tabular-nums ${
                      Number(order.discountAmount || 0) > 0
                        ? 'text-emerald-700'
                        : 'text-foreground'
                    }`}
                  >
                    {Number(order.discountAmount || 0) > 0
                      ? `-${formatCurrency(order.discountAmount)}`
                      : formatCurrency(0)}
                  </span>
                </div>
                <div className="flex items-baseline justify-between border-t border-border/60 pt-3">
                  <span className="font-semibold text-foreground">Tổng cộng</span>
                  <span className="text-xl font-bold text-primary tabular-nums">
                    {formatCurrency(order.totalAmount)}
                  </span>
                </div>
              </CardContent>
            </Card>
          </motion.div>
        ) : null}
      </div>

      <CancelOrderDialog
        open={Boolean(cancelTarget)}
        onClose={() => {
          if (!cancelMutation.isPending) {
            setCancelTarget(null)
            setCancelError(null)
          }
        }}
        onConfirm={(payload) => {
          if (!cancelTarget) return
          cancelMutation.mutate({
            sellerOrderId: cancelTarget.id,
            label: cancelTarget.label,
            payload,
          })
        }}
        isPending={cancelMutation.isPending}
        error={cancelError}
        actor="CUSTOMER"
        targetLabel={cancelTarget?.label || ''}
      />

      <CreateReturnDialog
        open={Boolean(returnTarget)}
        sellerOrder={returnTarget}
        isPending={createReturnMutation.isPending}
        submitError={createReturnMutation.error}
        onClose={() => {
          if (!createReturnMutation.isPending) {
            setReturnTarget(null)
          }
        }}
        onSubmit={async (payload) => {
          if (!returnTarget) return
          try {
            const res = await createReturnMutation.mutateAsync({
              sellerOrderId: returnTarget.id,
              payload,
            })
            setReturnTarget(null)
            setFeedback({
              type: 'success',
              message: `Đã gửi yêu cầu trả hàng ${res?.data?.returnCode || ''}. Bạn có thể theo dõi tại mục Trả hàng.`,
            })
          } catch {
            // Lỗi hiển thị trực tiếp trong CreateReturnDialog
          }
        }}
      />

      <ReviewFormDialog
        open={Boolean(reviewFormTarget)}
        mode={reviewFormTarget?.mode || 'create'}
        targetType={reviewFormTarget?.targetType || 'PRODUCT'}
        targetTitle={reviewFormTarget?.title || ''}
        targetSubtitle={reviewFormTarget?.subtitle || ''}
        initialReview={editingInitialReview}
        isLoadingInitial={isLoadingEditReview}
        isSubmitting={isReviewSubmitting}
        errorMessage={reviewFormError}
        onClose={() => {
          if (!isReviewSubmitting) {
            setReviewFormTarget(null)
            setEditingInitialReview(null)
            setReviewFormError(null)
          }
        }}
        onSubmit={handleReviewFormSubmit}
      />

      <DeleteReviewDialog
        open={Boolean(deleteReviewTarget)}
        targetLabel={deleteReviewTarget?.label || 'đánh giá này'}
        isPending={isDeleteReviewPending}
        errorMessage={deleteReviewError}
        onClose={() => {
          if (!isDeleteReviewPending) {
            setDeleteReviewTarget(null)
            setDeleteReviewError(null)
          }
        }}
        onConfirm={handleConfirmDeleteReview}
      />
    </AppShell>
  )
}
