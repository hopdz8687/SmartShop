import { useCallback, useEffect, useId, useRef } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, Eye, Loader2, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { adminModerationNoteSchema } from '@/features/review/schemas/reviewSchemas'

function ModerationFormContent({
  action,
  isSubmitting,
  errorMessage,
  onCancel,
  onConfirm,
}) {
  const reasonId = useId()
  const isUnhide = action === 'UNHIDE'

  const {
    control,
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(adminModerationNoteSchema),
    defaultValues: { note: '' },
  })

  const reasonValue = useWatch({ control, name: 'note' }) || ''

  const handleFormSubmit = (values) => {
    if (isSubmitting) return
    onConfirm?.({
      action,
      reason: values.note?.trim() || undefined,
    })
  }

  return (
    <form onSubmit={handleSubmit(handleFormSubmit)} className="mt-4 space-y-4" noValidate>
      <Alert className="border-info/30 bg-info/5">
        <Eye className="size-4 text-info" aria-hidden="true" />
        <AlertDescription className="text-xs text-muted-foreground">
          {isUnhide
            ? 'Thao tác này sẽ khôi phục đánh giá từ HIDDEN về VISIBLE (nếu đánh giá đang bị ẩn) và không làm thay đổi trạng thái của các báo cáo cũ.'
            : 'Thao tác này sẽ ẩn đánh giá khỏi hiển thị công khai.'}
        </AlertDescription>
      </Alert>

      <div className="space-y-1.5">
        <div className="flex items-center justify-between gap-2">
          <Label htmlFor={reasonId}>Lý do kiểm duyệt (tùy chọn)</Label>
          <span className="text-xs text-muted-foreground tabular-nums">
            {reasonValue.length}/1000
          </span>
        </div>
        <textarea
          id={reasonId}
          rows={3}
          maxLength={1000}
          disabled={isSubmitting}
          placeholder="Nhập lý do khôi phục hoặc kiểm duyệt..."
          className="w-full rounded-lg border border-input bg-card px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50 disabled:opacity-60"
          {...register('note')}
        />
        {errors.note && <p className="text-xs text-destructive">{errors.note.message}</p>}
      </div>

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
          disabled={isSubmitting}
          onClick={onCancel}
        >
          Hủy
        </Button>
        <Button type="submit" className="min-h-11 gap-1.5" disabled={isSubmitting}>
          {isSubmitting && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
          {isUnhide ? 'Xác nhận khôi phục' : 'Xác nhận ẩn'}
        </Button>
      </div>
    </form>
  )
}

export function AdminReviewModerationDialog({
  open,
  reviewType = 'PRODUCT',
  reviewId = null,
  action = 'UNHIDE',
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  const escapeStateRef = useRef({ blocked: false, onClose })

  useEffect(() => {
    escapeStateRef.current = { blocked: isSubmitting, onClose }
  }, [isSubmitting, onClose])

  useEffect(() => {
    if (!open) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !escapeStateRef.current.blocked) {
        escapeStateRef.current.onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [open])

  const handleClose = useCallback(() => {
    if (isSubmitting) return
    onClose?.()
  }, [isSubmitting, onClose])

  const reviewTypeLabel =
    reviewType === 'STORE' ? 'Đánh giá cửa hàng' : 'Đánh giá sản phẩm'

  return (
    <AnimatePresence>
      {open && reviewId != null && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.16 }}
          role="dialog"
          aria-modal="true"
          aria-labelledby="admin-direct-moderation-title"
          className="fixed inset-0 z-50 flex items-center justify-center bg-foreground/60 p-4 backdrop-blur-xs"
          onClick={handleClose}
        >
          <motion.div
            initial={{ opacity: 0, scale: 0.98 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 0.98 }}
            transition={{ duration: 0.16 }}
            className="w-full max-w-lg rounded-xl border border-border bg-card p-5 shadow-lg"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-3 border-b border-border/60 pb-3.5">
              <div>
                <h2
                  id="admin-direct-moderation-title"
                  className="text-base font-semibold text-foreground"
                >
                  {action === 'UNHIDE' ? 'Khôi phục đánh giá (UNHIDE)' : 'Ẩn đánh giá (HIDE)'}
                </h2>
                <p className="mt-0.5 text-xs text-muted-foreground tabular-nums">
                  {reviewTypeLabel} #{reviewId}
                </p>
              </div>

              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="size-11 shrink-0"
                aria-label="Đóng hộp thoại"
                disabled={isSubmitting}
                onClick={handleClose}
              >
                <X className="size-4" aria-hidden="true" />
              </Button>
            </div>

            <ModerationFormContent
              key={`${reviewType}-${reviewId}-${action}`}
              action={action}
              isSubmitting={isSubmitting}
              errorMessage={errorMessage}
              onCancel={handleClose}
              onConfirm={onConfirm}
            />
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}
