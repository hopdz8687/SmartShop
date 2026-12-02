import { useEffect, useId, useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, CheckCircle2, Flag, Loader2, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { useReportReviewMutation } from '@/features/review/hooks/useCustomerReviews'
import {
  REVIEW_REPORT_REASONS,
  reviewReportSchema,
} from '@/features/review/schemas/reviewSchemas'
import { mapReviewErrorMessage } from '@/features/review/utils/reviewFormatters'
import { cn } from '@/lib/utils'

export function ReviewReportDialog({
  open,
  reviewType = 'PRODUCT',
  reviewId,
  authorName = 'người dùng này',
  onClose,
  onReported,
}) {
  const detailId = useId()
  const [confirmStep, setConfirmStep] = useState(false)
  const [serverError, setServerError] = useState(null)
  const [submittedSuccess, setSubmittedSuccess] = useState(false)
  const reportMutation = useReportReviewMutation()

  const {
    control,
    register,
    setValue,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(reviewReportSchema),
    defaultValues: {
      reasonCode: 'SPAM',
      reasonDetail: '',
    },
  })

  const selectedReason = useWatch({ control, name: 'reasonCode' })
  const reasonDetailValue = useWatch({ control, name: 'reasonDetail' }) || ''

  useEffect(() => {
    if (!open) return undefined
    reset({ reasonCode: 'SPAM', reasonDetail: '' })
    setConfirmStep(false)
    setServerError(null)
    setSubmittedSuccess(false)

    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !reportMutation.isPending) {
        onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [open, reset, onClose, reportMutation.isPending])

  const handleValidatedSubmit = (values) => {
    if (!confirmStep) {
      setConfirmStep(true)
      setServerError(null)
      return
    }
    if (!reviewId || reportMutation.isPending) return

    setServerError(null)
    reportMutation.mutate(
      {
        reviewType,
        reviewId,
        payload: {
          reasonCode: values.reasonCode,
          reasonDetail: values.reasonDetail?.trim() || undefined,
        },
      },
      {
        onSuccess: () => {
          setSubmittedSuccess(true)
          onReported?.(reviewId)
        },
        onError: (err) => {
          const code = err?.errorCode
          if (code === 'REVIEW_REPORT_ALREADY_EXISTS' || code === 'REPORT_ALREADY_EXISTS') {
            onReported?.(reviewId)
          }
          setServerError(mapReviewErrorMessage(err, 'Không thể gửi báo cáo.'))
          setConfirmStep(false)
        },
      },
    )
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
          aria-labelledby="report-review-dialog-title"
          className="fixed inset-0 z-50 flex items-center justify-center bg-foreground/60 p-4 backdrop-blur-xs"
          onClick={() => !reportMutation.isPending && onClose?.()}
        >
          <motion.div
            initial={{ opacity: 0, scale: 0.98 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 0.98 }}
            transition={{ duration: 0.16 }}
            className="w-full max-w-lg rounded-xl border border-border bg-card p-5 shadow-lg"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-center gap-2.5">
                <div className="flex size-10 shrink-0 items-center justify-center rounded-full bg-warning/10 text-warning">
                  <Flag className="size-5" aria-hidden="true" />
                </div>
                <div>
                  <h2
                    id="report-review-dialog-title"
                    className="text-base font-semibold text-foreground"
                  >
                    Báo cáo đánh giá vi phạm
                  </h2>
                  <p className="text-xs text-muted-foreground">
                    Báo cáo đánh giá của {authorName}
                  </p>
                </div>
              </div>

              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="size-11 shrink-0"
                aria-label="Đóng hộp thoại báo cáo"
                disabled={reportMutation.isPending}
                onClick={onClose}
              >
                <X className="size-4" aria-hidden="true" />
              </Button>
            </div>

            {submittedSuccess ? (
              <div className="mt-4 space-y-4">
                <Alert className="border-success/30 bg-success/10 text-success">
                  <CheckCircle2 className="size-4" aria-hidden="true" />
                  <AlertDescription className="text-sm text-foreground">
                    Đã gửi báo cáo thành công. Quản trị viên sẽ xem xét và xử lý theo quy định.
                  </AlertDescription>
                </Alert>
                <div className="flex justify-end">
                  <Button type="button" className="min-h-11" onClick={onClose}>
                    Đóng
                  </Button>
                </div>
              </div>
            ) : (
              <form
                onSubmit={handleSubmit(handleValidatedSubmit)}
                className="mt-4 space-y-4"
                noValidate
              >
                <fieldset className="space-y-2">
                  <legend className="text-sm font-medium text-foreground">
                    Lý do báo cáo <span className="text-destructive">*</span>
                  </legend>
                  <div className="space-y-2">
                    {REVIEW_REPORT_REASONS.map((option) => {
                      const active = selectedReason === option.value
                      return (
                        <button
                          key={option.value}
                          type="button"
                          aria-pressed={active}
                          disabled={confirmStep || reportMutation.isPending}
                          onClick={() =>
                            setValue('reasonCode', option.value, { shouldValidate: true })
                          }
                          className={cn(
                            'flex min-h-11 w-full items-center justify-between rounded-lg border px-3.5 text-left text-sm transition-colors focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
                            active
                              ? 'border-primary bg-secondary text-secondary-foreground font-medium'
                              : 'border-border bg-card text-foreground hover:bg-muted/60',
                          )}
                        >
                          <span>{option.label}</span>
                        </button>
                      )
                    })}
                  </div>
                  {errors.reasonCode && (
                    <p className="text-xs text-destructive">{errors.reasonCode.message}</p>
                  )}
                </fieldset>

                <div className="space-y-1.5">
                  <div className="flex items-center justify-between gap-2">
                    <Label htmlFor={detailId}>Chi tiết bổ sung (tùy chọn)</Label>
                    <span className="text-xs text-muted-foreground tabular-nums">
                      {reasonDetailValue.length}/1000
                    </span>
                  </div>
                  <textarea
                    id={detailId}
                    rows={3}
                    maxLength={1000}
                    disabled={confirmStep || reportMutation.isPending}
                    placeholder="Mô tả thêm nội dung vi phạm nếu cần..."
                    className="w-full rounded-lg border border-input bg-card px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50 disabled:opacity-60"
                    {...register('reasonDetail')}
                  />
                  {errors.reasonDetail && (
                    <p className="text-xs text-destructive">{errors.reasonDetail.message}</p>
                  )}
                </div>

                {confirmStep && (
                  <Alert className="border-warning/30 bg-warning/10">
                    <AlertCircle className="size-4 text-warning" aria-hidden="true" />
                    <AlertDescription className="text-xs text-foreground">
                      Mỗi khách hàng chỉ được gửi báo cáo một lần cho cùng một đánh giá. Vui lòng
                      xác nhận gửi báo cáo này?
                    </AlertDescription>
                  </Alert>
                )}

                {serverError && (
                  <Alert variant="destructive">
                    <AlertCircle className="size-4" aria-hidden="true" />
                    <AlertDescription className="text-xs">{serverError}</AlertDescription>
                  </Alert>
                )}

                <div className="flex flex-wrap items-center justify-end gap-2 pt-1">
                  {confirmStep ? (
                    <Button
                      type="button"
                      variant="outline"
                      className="min-h-11"
                      disabled={reportMutation.isPending}
                      onClick={() => setConfirmStep(false)}
                    >
                      Quay lại chỉnh sửa
                    </Button>
                  ) : (
                    <Button
                      type="button"
                      variant="outline"
                      className="min-h-11"
                      disabled={reportMutation.isPending}
                      onClick={onClose}
                    >
                      Hủy
                    </Button>
                  )}

                  <Button
                    type="submit"
                    className="min-h-11 gap-1.5"
                    disabled={reportMutation.isPending}
                  >
                    {reportMutation.isPending && (
                      <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                    )}
                    {confirmStep ? 'Xác nhận gửi báo cáo' : 'Tiếp tục'}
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
