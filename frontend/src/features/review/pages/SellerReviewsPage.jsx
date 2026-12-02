import { useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Edit3,
  Info,
  MessageSquareOff,
  MessageSquareReply,
  Package,
  RefreshCw,
  Store,
  Trash2,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { DeleteSellerReplyDialog } from '@/features/review/components/DeleteSellerReplyDialog'
import { ReviewCard } from '@/features/review/components/ReviewCard'
import { ReviewFilterBar } from '@/features/review/components/ReviewFilterBar'
import { ReviewPagination } from '@/features/review/components/ReviewPagination'
import { ReviewSummary } from '@/features/review/components/ReviewSummary'
import { SellerReplyFormDialog } from '@/features/review/components/SellerReplyFormDialog'
import {
  usePublicReviewList,
  usePublicReviewSummary,
} from '@/features/review/hooks/usePublicReviews'
import {
  useDeleteSellerReplyMutation,
  useSellerMyStore,
  useSellerProductsForReview,
  useUpsertSellerReplyMutation,
} from '@/features/review/hooks/useSellerReplies'
import { mapReviewErrorMessage } from '@/features/review/utils/reviewFormatters'
import { cn } from '@/lib/utils'

const DEFAULT_FILTERS = {
  rating: null,
  mediaFilter: 'ALL',
  hasComment: null,
  sort: 'newest',
  page: 0,
  size: 10,
}

export function SellerReviewsPage() {
  const [activeTab, setActiveTab] = useState('STORE')
  const [productPage, setProductPage] = useState(0)
  const [selectedProductId, setSelectedProductId] = useState(null)
  const [filters, setFilters] = useState(DEFAULT_FILTERS)
  const [feedback, setFeedback] = useState(null)
  const [replyFormTarget, setReplyFormTarget] = useState(null)
  const [replyFormError, setReplyFormError] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)

  const storeQuery = useSellerMyStore(activeTab === 'STORE')
  const productsQuery = useSellerProductsForReview({
    page: productPage,
    size: 8,
    enabled: activeTab === 'PRODUCT',
  })

  const store = storeQuery.data
  const productsPage = productsQuery.data
  const products = productsPage?.content || []
  const selectedProduct =
    products.find((p) => p.id === selectedProductId) || null

  const activeTargetType = activeTab
  const activeTargetId = activeTab === 'STORE' ? store?.id : selectedProduct?.id

  const summaryQuery = usePublicReviewSummary({
    targetType: activeTargetType,
    targetId: activeTargetId,
  })
  const listQuery = usePublicReviewList({
    targetType: activeTargetType,
    targetId: activeTargetId,
    filters,
  })

  const upsertMutation = useUpsertSellerReplyMutation({
    targetType: activeTargetType,
    targetId: activeTargetId,
  })
  const deleteMutation = useDeleteSellerReplyMutation({
    targetType: activeTargetType,
    targetId: activeTargetId,
  })

  const handleSwitchTab = (nextTab) => {
    if (nextTab === activeTab) return
    setActiveTab(nextTab)
    setFilters(DEFAULT_FILTERS)
    setFeedback(null)
  }

  const handleSelectProduct = (productId) => {
    setSelectedProductId(productId)
    setFilters(DEFAULT_FILTERS)
    setFeedback(null)
  }

  const handleReplySubmit = async ({ replyText }) => {
    if (!replyFormTarget) return
    setReplyFormError(null)
    setFeedback(null)

    const isEditing = Boolean(replyFormTarget.initialReply?.id)
    try {
      await upsertMutation.mutateAsync({
        reviewType: replyFormTarget.reviewType,
        reviewId: replyFormTarget.reviewId,
        payload: { replyText },
      })
      setReplyFormTarget(null)
      setFeedback({
        type: 'success',
        message: isEditing
          ? 'Đã cập nhật phản hồi của cửa hàng.'
          : 'Đã gửi phản hồi đánh giá thành công.',
      })
    } catch (err) {
      setReplyFormError(mapReviewErrorMessage(err, 'Không thể lưu phản hồi.'))
    }
  }

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return
    setDeleteError(null)
    setFeedback(null)

    try {
      await deleteMutation.mutateAsync({
        reviewType: deleteTarget.reviewType,
        reviewId: deleteTarget.reviewId,
      })
      setDeleteTarget(null)
      setFeedback({
        type: 'success',
        message: 'Đã xóa phản hồi của cửa hàng.',
      })
    } catch (err) {
      setDeleteError(mapReviewErrorMessage(err, 'Không thể xóa phản hồi.'))
    }
  }

  const pageData = listQuery.data
  const reviews = pageData?.content || []
  const totalPages = pageData?.totalPages ?? 0
  const totalElements = pageData?.totalElements ?? 0

  const hasActiveFilters =
    filters.rating !== null ||
    filters.mediaFilter !== 'ALL' ||
    filters.hasComment === true

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="space-y-1">
          <h1 className="text-2xl font-bold tracking-tight text-foreground">
            Quản lý đánh giá
          </h1>
          <p className="text-sm text-muted-foreground">
            Theo dõi đánh giá của khách hàng và phản hồi từ cửa hàng của bạn.
          </p>
        </div>

        <Alert className="border-info/30 bg-info/5">
          <Info className="size-4 text-info" aria-hidden="true" />
          <AlertDescription className="text-xs text-muted-foreground">
            Danh sách hiện hiển thị các đánh giá đang công khai (<strong className="text-foreground">VISIBLE</strong>).
            Đánh giá đang bị ẩn (<strong className="text-foreground">HIDDEN</strong>) không thể tạo hoặc
            chỉnh sửa phản hồi mới.
          </AlertDescription>
        </Alert>

        <AnimatePresence>
          {feedback && (
            <motion.div
              initial={{ opacity: 0, y: -6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.18 }}
            >
              <Alert className="border-success/30 bg-success/10 text-success">
                <CheckCircle2 className="size-4" aria-hidden="true" />
                <AlertTitle>Thành công</AlertTitle>
                <AlertDescription className="text-foreground">
                  {feedback.message}
                </AlertDescription>
              </Alert>
            </motion.div>
          )}
        </AnimatePresence>

        <div
          role="tablist"
          aria-label="Loại đánh giá cần quản lý"
          className="inline-flex w-full flex-wrap gap-2 rounded-xl border border-border/80 bg-card p-1.5 sm:w-auto"
        >
          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'STORE'}
            onClick={() => handleSwitchTab('STORE')}
            className={cn(
              'inline-flex min-h-11 flex-1 items-center justify-center gap-2 rounded-lg px-4 text-sm font-medium transition-colors sm:flex-initial focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
              activeTab === 'STORE'
                ? 'bg-primary text-primary-foreground shadow-xs'
                : 'text-muted-foreground hover:bg-muted hover:text-foreground',
            )}
          >
            <Store className="size-4" aria-hidden="true" />
            Đánh giá cửa hàng
          </button>

          <button
            type="button"
            role="tab"
            aria-selected={activeTab === 'PRODUCT'}
            onClick={() => handleSwitchTab('PRODUCT')}
            className={cn(
              'inline-flex min-h-11 flex-1 items-center justify-center gap-2 rounded-lg px-4 text-sm font-medium transition-colors sm:flex-initial focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
              activeTab === 'PRODUCT'
                ? 'bg-primary text-primary-foreground shadow-xs'
                : 'text-muted-foreground hover:bg-muted hover:text-foreground',
            )}
          >
            <Package className="size-4" aria-hidden="true" />
            Đánh giá sản phẩm
          </button>
        </div>

        {activeTab === 'PRODUCT' && (
          <Card className="border-border/80 shadow-xs">
            <CardHeader className="border-b border-border/60 py-3.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <CardTitle className="text-base">
                  Chọn sản phẩm của cửa hàng
                </CardTitle>
                {productsPage && (
                  <span className="text-xs text-muted-foreground tabular-nums">
                    Trang {productPage + 1} / {Math.max(1, productsPage.totalPages || 1)} ·{' '}
                    {productsPage.totalElements ?? 0} sản phẩm
                  </span>
                )}
              </div>
            </CardHeader>

            <CardContent className="space-y-3 pt-4">
              {productsQuery.isLoading ? (
                <div className="grid gap-2.5 sm:grid-cols-2 lg:grid-cols-4">
                  {[1, 2, 3, 4].map((i) => (
                    <Skeleton key={i} className="h-16 w-full rounded-lg" />
                  ))}
                </div>
              ) : productsQuery.isError ? (
                <Alert variant="destructive">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertTitle>Không thể tải danh sách sản phẩm</AlertTitle>
                  <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
                    <span>{productsQuery.error?.message || 'Vui lòng thử lại.'}</span>
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      className="min-h-11 gap-1.5"
                      onClick={() => productsQuery.refetch()}
                    >
                      <RefreshCw className="size-3.5" aria-hidden="true" />
                      Thử lại
                    </Button>
                  </AlertDescription>
                </Alert>
              ) : products.length === 0 ? (
                <p className="py-4 text-center text-sm text-muted-foreground">
                  Cửa hàng của bạn chưa có sản phẩm nào.
                </p>
              ) : (
                <>
                  <div className="grid gap-2.5 sm:grid-cols-2 lg:grid-cols-4">
                    {products.map((product) => {
                      const isSelected = product.id === selectedProductId
                      return (
                        <button
                          key={product.id}
                          type="button"
                          aria-pressed={isSelected}
                          onClick={() => handleSelectProduct(product.id)}
                          className={cn(
                            'flex min-h-11 flex-col items-start justify-between gap-1.5 rounded-lg border p-3 text-left transition-colors focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
                            isSelected
                              ? 'border-primary bg-secondary text-secondary-foreground'
                              : 'border-border bg-card hover:bg-muted/60',
                          )}
                        >
                          <span className="line-clamp-2 text-sm font-medium">
                            {product.name}
                          </span>
                          <Badge variant={product.status === 'ACTIVE' ? 'success' : 'muted'}>
                            {product.status}
                          </Badge>
                        </button>
                      )
                    })}
                  </div>

                  {(productsPage?.totalPages ?? 0) > 1 && (
                    <div className="flex items-center justify-end gap-2 pt-1">
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        className="min-h-11 gap-1"
                        disabled={productPage <= 0 || productsQuery.isFetching}
                        onClick={() => setProductPage((p) => Math.max(0, p - 1))}
                      >
                        <ChevronLeft className="size-4" aria-hidden="true" />
                        Trang trước
                      </Button>
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        className="min-h-11 gap-1"
                        disabled={
                          productPage + 1 >= (productsPage?.totalPages ?? 0) ||
                          productsQuery.isFetching
                        }
                        onClick={() => setProductPage((p) => p + 1)}
                      >
                        Trang sau
                        <ChevronRight className="size-4" aria-hidden="true" />
                      </Button>
                    </div>
                  )}
                </>
              )}
            </CardContent>
          </Card>
        )}

        {activeTab === 'STORE' && storeQuery.isLoading ? (
          <Skeleton className="h-44 w-full rounded-xl" />
        ) : activeTab === 'STORE' && storeQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải thông tin cửa hàng</AlertTitle>
            <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
              <span>{storeQuery.error?.message || 'Vui lòng thử lại.'}</span>
              <Button
                type="button"
                size="sm"
                variant="outline"
                className="min-h-11 gap-1.5"
                onClick={() => storeQuery.refetch()}
              >
                <RefreshCw className="size-3.5" aria-hidden="true" />
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : activeTab === 'PRODUCT' && !selectedProduct ? (
          <Card className="border-dashed border-border bg-card">
            <CardContent className="flex flex-col items-center justify-center gap-2 py-12 text-center">
              <Package className="size-8 text-muted-foreground" aria-hidden="true" />
              <p className="text-sm font-medium text-foreground">
                Chọn một sản phẩm ở danh sách trên để xem và phản hồi đánh giá
              </p>
            </CardContent>
          </Card>
        ) : activeTargetId ? (
          <div className="space-y-4">
            <ReviewSummary
              summary={summaryQuery.data}
              isLoading={summaryQuery.isLoading}
              selectedRating={filters.rating}
              onSelectRating={(rating) =>
                setFilters((prev) => ({ ...prev, rating, page: 0 }))
              }
            />

            <ReviewFilterBar
              filters={filters}
              summary={summaryQuery.data}
              onChangeFilters={setFilters}
              onResetFilters={() => setFilters(DEFAULT_FILTERS)}
            />

            {listQuery.isLoading ? (
              <div className="space-y-3" aria-label="Đang tải danh sách đánh giá">
                {[1, 2, 3].map((i) => (
                  <Skeleton key={i} className="h-36 w-full rounded-xl" />
                ))}
              </div>
            ) : listQuery.isError ? (
              <Alert variant="destructive">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Không thể tải danh sách đánh giá</AlertTitle>
                <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
                  <span>{listQuery.error?.message || 'Vui lòng thử lại.'}</span>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    className="min-h-11 gap-1.5"
                    onClick={() => listQuery.refetch()}
                  >
                    <RefreshCw className="size-3.5" aria-hidden="true" />
                    Thử lại
                  </Button>
                </AlertDescription>
              </Alert>
            ) : reviews.length === 0 ? (
              <Card className="border-dashed border-border bg-card">
                <CardContent className="flex flex-col items-center justify-center gap-2 py-10 text-center">
                  <MessageSquareOff className="size-8 text-muted-foreground" aria-hidden="true" />
                  <p className="text-sm font-medium text-foreground">
                    {hasActiveFilters
                      ? 'Không có đánh giá phù hợp với bộ lọc hiện tại'
                      : 'Chưa có đánh giá hiển thị công khai nào'}
                  </p>
                  {hasActiveFilters && (
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      className="mt-1 min-h-11"
                      onClick={() => setFilters(DEFAULT_FILTERS)}
                    >
                      Đặt lại bộ lọc
                    </Button>
                  )}
                </CardContent>
              </Card>
            ) : (
              <div className="space-y-3">
                {reviews.map((review) => {
                  const hasReply = Boolean(review.sellerReply?.id)
                  const authorName = review.authorName || 'Khách hàng SmartShop'

                  return (
                    <ReviewCard
                      key={review.id}
                      review={review}
                      targetType={activeTargetType}
                      footer={
                        <div className="mt-3 flex flex-wrap items-center justify-end gap-2 border-t border-border/60 pt-3">
                          {hasReply ? (
                            <>
                              <Button
                                type="button"
                                variant="outline"
                                size="sm"
                                className="min-h-11 gap-1.5 sm:min-h-9"
                                onClick={() => {
                                  setReplyFormError(null)
                                  setReplyFormTarget({
                                    reviewType: activeTargetType,
                                    reviewId: review.id,
                                    authorName,
                                    initialReply: review.sellerReply,
                                  })
                                }}
                              >
                                <Edit3 className="size-3.5" aria-hidden="true" />
                                Chỉnh sửa
                              </Button>

                              <Button
                                type="button"
                                variant="outline"
                                size="sm"
                                className="min-h-11 gap-1.5 border-destructive/30 text-destructive hover:bg-destructive/10 hover:text-destructive sm:min-h-9"
                                onClick={() => {
                                  setDeleteError(null)
                                  setDeleteTarget({
                                    reviewType: activeTargetType,
                                    reviewId: review.id,
                                    authorName,
                                  })
                                }}
                              >
                                <Trash2 className="size-3.5" aria-hidden="true" />
                                Xóa
                              </Button>
                            </>
                          ) : (
                            <Button
                              type="button"
                              size="sm"
                              className="min-h-11 gap-1.5 sm:min-h-9"
                              onClick={() => {
                                setReplyFormError(null)
                                setReplyFormTarget({
                                  reviewType: activeTargetType,
                                  reviewId: review.id,
                                  authorName,
                                  initialReply: null,
                                })
                              }}
                            >
                              <MessageSquareReply className="size-3.5" aria-hidden="true" />
                              Phản hồi đánh giá
                            </Button>
                          )}
                        </div>
                      }
                    />
                  )
                })}
              </div>
            )}

            <ReviewPagination
              page={filters.page}
              totalPages={totalPages}
              totalElements={totalElements}
              isFetching={listQuery.isFetching && !listQuery.isLoading}
              onPageChange={(nextPage) =>
                setFilters((prev) => ({ ...prev, page: Math.max(0, nextPage) }))
              }
            />
          </div>
        ) : null}
      </div>

      <SellerReplyFormDialog
        open={Boolean(replyFormTarget)}
        reviewType={replyFormTarget?.reviewType || 'PRODUCT'}
        reviewId={replyFormTarget?.reviewId}
        authorName={replyFormTarget?.authorName}
        initialReply={replyFormTarget?.initialReply}
        isSubmitting={upsertMutation.isPending}
        errorMessage={replyFormError}
        onClose={() => {
          if (!upsertMutation.isPending) {
            setReplyFormTarget(null)
            setReplyFormError(null)
          }
        }}
        onSubmit={handleReplySubmit}
      />

      <DeleteSellerReplyDialog
        open={Boolean(deleteTarget)}
        authorName={deleteTarget?.authorName}
        isPending={deleteMutation.isPending}
        errorMessage={deleteError}
        onClose={() => {
          if (!deleteMutation.isPending) {
            setDeleteTarget(null)
            setDeleteError(null)
          }
        }}
        onConfirm={handleConfirmDelete}
      />
    </AppShell>
  )
}
