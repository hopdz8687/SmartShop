import { useCallback, useEffect, useId, useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, Loader2, Star, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { ReviewMediaPicker } from '@/features/review/components/ReviewMediaPicker'
import {
  PRODUCT_REVIEW_WRITING_HINTS,
  STORE_REVIEW_WRITING_HINTS,
  reviewFormSchema,
} from '@/features/review/schemas/reviewSchemas'
import { cn } from '@/lib/utils'

const RATING_LABELS = {
  1: 'Rất tệ',
  2: 'Không hài lòng',
  3: 'Bình thường',
  4: 'Hài lòng',
  5: 'Tuyệt vời',
}

export function ReviewFormDialog({
  open,
  mode = 'create',
  targetType = 'PRODUCT',
  targetTitle = '',
  targetSubtitle = '',
  initialReview = null,
  isLoadingInitial = false,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onSubmit,
}) {
  const commentId = useId()
  const [hoverRating, setHoverRating] = useState(0)
  const [mediaState, setMediaState] = useState({
    mediaIds: [],
    isUploading: false,
    hasErrors: false,
  })

  const {
    control,
    register,
    setValue,
    reset,
    handleSubmit,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(reviewFormSchema),
    defaultValues: {
      rating: 5,
      comment: '',
    },
  })

  const currentRating = useWatch({ control, name: 'rating' }) || 0
  const currentComment = useWatch({ control, name: 'comment' }) || ''

  useEffect(() => {
    if (!open) return undefined
    reset({
      rating: initialReview?.rating ?? 5,
      comment: initialReview?.comment ?? '',
    })
    setHoverRating(0)
    setMediaState({
      mediaIds: (initialReview?.media || []).map((m) => m.mediaId).filter((id) => id != null),
      isUploading: false,
      hasErrors: false,
    })

    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isSubmitting && !mediaState.isUploading) {
        onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [open, initialReview, reset, onClose, isSubmitting, mediaState.isUploading])

  const handleMediaChange = useCallback((next) => {
    setMediaState(next)
  }, [])

  const hints =
    targetType === 'PRODUCT' ? PRODUCT_REVIEW_WRITING_HINTS : STORE_REVIEW_WRITING_HINTS
  const mediaPurpose = targetType === 'PRODUCT' ? 'PRODUCT_REVIEW' : 'STORE_REVIEW'
  const displayedRating = hoverRating || currentRating

  const submitBlocked =
    isLoadingInitial || isSubmitting || mediaState.isUploading || mediaState.hasErrors

  const handleFormSubmit = (values) => {
    if (submitBlocked) return
    onSubmit?.({
      rating: values.rating,
      comment: values.comment?.trim() || '',
      mediaIds: mediaState.mediaIds,
    })
  }

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.16 }}
          role="dialog"
          aria-modal="true"
          aria-labelledby="review-form-dialog-title"
          className="fixed inset-0 z-50 flex items-center justify-center overflow-y-auto bg-foreground/60 p-4 backdrop-blur-xs"
          onClick={() => !isSubmitting && !mediaState.isUploading && onClose?.()}
        >
          <motion.div
            initial={{ opacity: 0, scale: 0.98 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 0.98 }}
            transition={{ duration: 0.16 }}
            className="my-auto max-h-[92vh] w-full max-w-xl overflow-y-auto rounded-xl border border-border bg-card p-5 shadow-lg"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-3 border-b border-border/60 pb-3.5">
              <div className="min-w-0">
                <h2
                  id="review-form-dialog-title"
                  className="text-base font-semibold text-foreground"
                >
                  {mode === 'edit'
                    ? targetType === 'PRODUCT'
                      ? 'Chỉnh sửa đánh giá sản phẩm'
                      : 'Chỉnh sửa đánh giá cửa hàng'
                    : targetType === 'PRODUCT'
                      ? 'Đánh giá sản phẩm'
                      : 'Đánh giá cửa hàng'}
                </h2>
                {targetTitle && (
                  <p className="mt-0.5 truncate text-sm font-medium text-foreground/90">
                    {targetTitle}
                  </p>
                )}
                {targetSubtitle && (
                  <p className="truncate text-xs text-muted-foreground">{targetSubtitle}</p>
                )}
              </div>

              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="size-11 shrink-0"
                aria-label="Đóng biểu mẫu đánh giá"
                disabled={isSubmitting || mediaState.isUploading}
                onClick={onClose}
              >
                <X className="size-4" aria-hidden="true" />
              </Button>
            </div>

            {isLoadingInitial ? (
              <div className="flex flex-col items-center justify-center gap-2 py-12 text-sm text-muted-foreground">
                <Loader2 className="size-6 animate-spin text-primary" aria-hidden="true" />
                <span>Đang tải nội dung đánh giá hiện tại...</span>
              </div>
            ) : (
              <form
                onSubmit={handleSubmit(handleFormSubmit)}
                className="mt-4 space-y-5"
                noValidate
              >
                <div className="space-y-2">
                  <Label>
                    Mức độ hài lòng <span className="text-destructive">*</span>
                  </Label>
                  <div className="flex flex-wrap items-center gap-2">
                    <div
                      className="flex items-center gap-1"
                      role="radiogroup"
                      aria-label="Chọn số sao đánh giá"
                      onMouseLeave={() => setHoverRating(0)}
                    >
                      {[1, 2, 3, 4, 5].map((star) => {
                        const active = star <= displayedRating
                        return (
                          <button
                            key={star}
                            type="button"
                            role="radio"
                            aria-checked={currentRating === star}
                            aria-label={`${star} sao - ${RATING_LABELS[star]}`}
                            onMouseEnter={() => setHoverRating(star)}
                            onClick={() =>
                              setValue('rating', star, { shouldValidate: true })
                            }
                            className="flex size-11 items-center justify-center rounded-lg transition-transform hover:scale-105 focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
                          >
                            <Star
                              className={cn(
                                'size-7 transition-colors',
                                active
                                  ? 'fill-star-filled text-star-filled'
                                  : 'fill-transparent text-star-empty',
                              )}
                              aria-hidden="true"
                            />
                          </button>
                        )
                      })}
                    </div>
                    {displayedRating > 0 && (
                      <Badge variant="secondary" className="text-xs">
                        {RATING_LABELS[displayedRating]}
                      </Badge>
                    )}
                  </div>
                  {errors.rating && (
                    <p className="text-xs text-destructive">{errors.rating.message}</p>
                  )}
                </div>

                <div className="space-y-2">
                  <p className="text-xs font-medium text-muted-foreground">
                    Gợi ý nội dung nhận xét (không chấm điểm riêng):
                  </p>
                  <div className="flex flex-wrap gap-1.5">
                    {hints.map((hint) => (
                      <Badge key={hint} variant="outline" className="text-xs font-normal">
                        {hint}
                      </Badge>
                    ))}
                  </div>
                </div>

                <div className="space-y-1.5">
                  <div className="flex items-center justify-between gap-2">
                    <Label htmlFor={commentId}>Nhận xét chi tiết (tùy chọn)</Label>
                    <span className="text-xs text-muted-foreground tabular-nums">
                      {currentComment.length}/2000
                    </span>
                  </div>
                  <textarea
                    id={commentId}
                    rows={4}
                    maxLength={2000}
                    disabled={isSubmitting}
                    placeholder="Chia sẻ trải nghiệm thực tế của bạn..."
                    className="w-full rounded-lg border border-input bg-card px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50 disabled:opacity-60"
                    {...register('comment')}
                  />
                  {errors.comment && (
                    <p className="text-xs text-destructive">{errors.comment.message}</p>
                  )}
                </div>

                <ReviewMediaPicker
                  key={`${open}-${mode}-${initialReview?.id || 'new'}`}
                  purpose={mediaPurpose}
                  initialMedia={initialReview?.media || []}
                  disabled={isSubmitting}
                  onChange={handleMediaChange}
                />

                {(mediaState.isUploading || mediaState.hasErrors) && (
                  <Alert className="border-warning/30 bg-warning/10">
                    <AlertCircle className="size-4 text-warning" aria-hidden="true" />
                    <AlertDescription className="text-xs text-foreground">
                      {mediaState.isUploading
                        ? 'Vui lòng chờ tệp phương tiện tải lên hoàn tất trước khi gửi đánh giá.'
                        : 'Có tệp tải lên thất bại. Vui lòng thử lại hoặc xóa tệp lỗi trước khi gửi.'}
                    </AlertDescription>
                  </Alert>
                )}

                {errorMessage && (
                  <Alert variant="destructive">
                    <AlertCircle className="size-4" aria-hidden="true" />
                    <AlertDescription className="text-xs">{errorMessage}</AlertDescription>
                  </Alert>
                )}

                <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border/60 pt-3.5">
                  <Button
                    type="button"
                    variant="outline"
                    className="min-h-11"
                    disabled={isSubmitting || mediaState.isUploading}
                    onClick={onClose}
                  >
                    Hủy
                  </Button>
                  <Button
                    type="submit"
                    className="min-h-11 gap-1.5"
                    disabled={submitBlocked}
                  >
                    {isSubmitting && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
                    {mode === 'edit' ? 'Lưu thay đổi' : 'Gửi đánh giá'}
                  </Button>
                </div>
              </form>
            )}
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}
