import { useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, MessageSquareOff, RefreshCw, Star } from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { ReviewCard } from '@/features/review/components/ReviewCard'
import { ReviewFilterBar } from '@/features/review/components/ReviewFilterBar'
import { ReviewPagination } from '@/features/review/components/ReviewPagination'
import { ReviewReportDialog } from '@/features/review/components/ReviewReportDialog'
import { ReviewSummary } from '@/features/review/components/ReviewSummary'
import {
  usePublicReviewList,
  usePublicReviewSummary,
} from '@/features/review/hooks/usePublicReviews'
import { useAuth } from '@/hooks/useAuth'

const DEFAULT_FILTERS = {
  rating: null,
  mediaFilter: 'ALL',
  hasComment: null,
  sort: 'newest',
  page: 0,
  size: 10,
}

function ReviewListSkeleton() {
  return (
    <div className="space-y-3" aria-label="Đang tải danh sách đánh giá">
      {[1, 2, 3].map((item) => (
        <Card key={item} className="border-border/80">
          <CardContent className="p-4 sm:p-5">
            <div className="flex items-start gap-3">
              <Skeleton className="size-10 shrink-0 rounded-full" />
              <div className="flex-1 space-y-2.5">
                <Skeleton className="h-4 w-36" />
                <Skeleton className="h-3.5 w-48" />
                <Skeleton className="h-4 w-full" />
                <Skeleton className="h-4 w-2/3" />
              </div>
            </div>
          </CardContent>
        </Card>
      ))}
    </div>
  )
}

export function ReviewSection({ targetType = 'PRODUCT', targetId, title }) {
  const { user } = useAuth()
  const isCustomer = (user?.roles || []).includes('CUSTOMER')
  const [filters, setFilters] = useState(DEFAULT_FILTERS)
  const [reportTarget, setReportTarget] = useState(null)
  const [reportedIds, setReportedIds] = useState(() => new Set())

  const summaryQuery = usePublicReviewSummary({ targetType, targetId })
  const listQuery = usePublicReviewList({ targetType, targetId, filters })

  if (!targetId) return null

  const sectionTitle =
    title || (targetType === 'PRODUCT' ? 'Đánh giá sản phẩm' : 'Đánh giá cửa hàng')
  const summary = summaryQuery.data
  const pageData = listQuery.data
  const reviews = pageData?.content || []
  const totalElements = pageData?.totalElements ?? 0
  const totalPages = pageData?.totalPages ?? 0

  const hasActiveFilters =
    filters.rating !== null ||
    filters.mediaFilter !== 'ALL' ||
    filters.hasComment === true

  const handleResetFilters = () => {
    setFilters(DEFAULT_FILTERS)
  }

  const handleSelectRatingFromSummary = (rating) => {
    setFilters((prev) => ({
      ...prev,
      rating,
      page: 0,
    }))
  }

  return (
    <section
      aria-labelledby={`review-section-heading-${targetType}-${targetId}`}
      className="min-w-0 w-full lg:col-span-12 space-y-4 border-t border-border/60 pt-6"
    >
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Star className="size-5 fill-star-filled text-star-filled" aria-hidden="true" />
          <h2
            id={`review-section-heading-${targetType}-${targetId}`}
            className="text-lg font-semibold tracking-tight text-foreground"
          >
            {sectionTitle}
          </h2>
        </div>
        {typeof summary?.totalVisibleReviews === 'number' && (
          <span className="text-xs text-muted-foreground tabular-nums">
            Hiển thị {summary.totalVisibleReviews} đánh giá đã kiểm duyệt
          </span>
        )}
      </div>

      {summaryQuery.isError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertTitle>Không thể tải thống kê đánh giá</AlertTitle>
          <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
            <span>
              {summaryQuery.error?.message || 'Đã xảy ra lỗi khi tải tổng quan đánh giá.'}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="min-h-11 gap-1.5"
              onClick={() => summaryQuery.refetch()}
            >
              <RefreshCw className="size-3.5" aria-hidden="true" />
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : (
        <ReviewSummary
          summary={summary}
          isLoading={summaryQuery.isLoading}
          selectedRating={filters.rating}
          onSelectRating={handleSelectRatingFromSummary}
        />
      )}

      <ReviewFilterBar
        filters={filters}
        summary={summary}
        onChangeFilters={setFilters}
        onResetFilters={handleResetFilters}
      />

      {listQuery.isLoading ? (
        <ReviewListSkeleton />
      ) : listQuery.isError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertTitle>Không thể tải danh sách đánh giá</AlertTitle>
          <AlertDescription className="flex flex-wrap items-center justify-between gap-3">
            <span>
              {listQuery.error?.message || 'Vui lòng thử lại sau ít phút.'}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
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
                ? 'Không tìm thấy đánh giá phù hợp với bộ lọc hiện tại'
                : targetType === 'PRODUCT'
                  ? 'Sản phẩm này chưa có đánh giá nào'
                  : 'Cửa hàng này chưa có đánh giá nào'}
            </p>
            <p className="max-w-md text-xs text-muted-foreground">
              {hasActiveFilters
                ? 'Hãy thử bỏ bớt điều kiện lọc hoặc đặt lại bộ lọc để xem toàn bộ đánh giá.'
                : 'Các đánh giá từ khách hàng đã nhận hàng thành công sẽ xuất hiện tại đây.'}
            </p>
            {hasActiveFilters && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="mt-2 min-h-11"
                onClick={handleResetFilters}
              >
                Xem tất cả đánh giá
              </Button>
            )}
          </CardContent>
        </Card>
      ) : (
        <AnimatePresence mode="wait">
          <motion.div
            key={`${filters.rating}-${filters.mediaFilter}-${filters.hasComment}-${filters.page}`}
            initial={{ opacity: 0, y: 4 }}
            animate={{ opacity: 1, y: 0 }}
            exit={{ opacity: 0, y: -4 }}
            transition={{ duration: 0.16 }}
            className="space-y-3"
          >
            {reviews.map((review) => (
              <ReviewCard
                key={review.id}
                review={review}
                targetType={targetType}
                canReport={isCustomer}
                isReported={reportedIds.has(review.id)}
                onReport={(rev) =>
                  setReportTarget({
                    reviewId: rev.id,
                    authorName: rev.authorName || 'Khách hàng SmartShop',
                  })
                }
              />
            ))}
          </motion.div>
        </AnimatePresence>
      )}

      <ReviewPagination
        page={filters.page}
        totalPages={totalPages}
        totalElements={totalElements}
        isFetching={listQuery.isFetching && !listQuery.isLoading}
        onPageChange={(nextPage) =>
          setFilters((prev) => ({
            ...prev,
            page: Math.max(0, nextPage),
          }))
        }
      />

      {isCustomer && (
        <ReviewReportDialog
          open={Boolean(reportTarget)}
          reviewType={targetType}
          reviewId={reportTarget?.reviewId}
          authorName={reportTarget?.authorName}
          onClose={() => setReportTarget(null)}
          onReported={(reportedId) =>
            setReportedIds((prev) => {
              const next = new Set(prev)
              next.add(reportedId)
              return next
            })
          }
        />
      )}
    </section>
  )
}
