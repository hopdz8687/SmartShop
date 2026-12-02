import { useCallback, useEffect, useId, useRef } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, EyeOff, Loader2, ShieldCheck, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { adminModerationNoteSchema } from '@/features/review/schemas/reviewSchemas'

function ReportHandleFormContent({
  action,
  isSubmitting,
  errorMessage,
  onCancel,
  onConfirm,
}) {
  const noteId = useId()
  const isResolveHide = action === 'RESOLVE_HIDE'

  const {
    control,
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(adminModerationNoteSchema),
    defaultValues: { note: '' },
  })

  const noteValue = useWatch({ control, name: 'note' }) || ''

  const handleFormSubmit = (values) => {
    if (isSubmitting) return
    onConfirm?.({
      action,
      resolutionNote: values.note?.trim() || undefined,
    })
  }

  return (
    <form onSubmit={handleSubmit(handleFormSubmit)} className="mt-4 space-y-4" noValidate>
      {isResolveHide ? (
        <Alert className="border-warning/30 bg-warning/10">
          <EyeOff className="size-4 text-warning" aria-hidden="true" />
          <AlertDescription className="text-xs text-foreground">
            Thao tác <strong>Ẩn đánh giá</strong> sẽ chuyển trạng thái báo cáo thành{' '}
            <strong>RESOLVED_HIDDEN</strong> và ẩn đánh giá khỏi hiển thị công khai (nếu đánh
            giá đang ở trạng thái <strong>VISIBLE</strong>).
          </AlertDescription>
        </Alert>
      ) : (
        <Alert className="border-border bg-muted/40">
          <ShieldCheck className="size-4 text-primary" aria-hidden="true" />
          <AlertDescription className="text-xs text-muted-foreground">
            Thao tác <strong>Bác bỏ báo cáo</strong> sẽ đóng báo cáo với trạng thái{' '}
            <strong className="text-foreground">DISMISSED</strong> và không làm thay đổi trạng
            thái hiển thị của đánh giá.
          </AlertDescription>
        </Alert>
      )}

      <div className="space-y-1.5">
        <div className="flex items-center justify-between gap-2">
          <Label htmlFor={noteId}>Ghi chú xử lý (tùy chọn)</Label>
          <span className="text-xs text-muted-foreground tabular-nums">
            {noteValue.length}/1000
          </span>
        </div>
        <textarea
          id={noteId}
          rows={3}
          maxLength={1000}
          disabled={isSubmitting}
          placeholder="Nhập lý do hoặc ghi chú kiểm duyệt..."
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
        <Button
          type="submit"
          variant={isResolveHide ? 'destructive' : 'default'}
          className="min-h-11 gap-1.5"
          disabled={isSubmitting}
        >
          {isSubmitting && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
          {isResolveHide ? 'Xác nhận ẩn đánh giá' : 'Xác nhận bác bỏ'}
        </Button>
      </div>
    </form>
  )
}

export function AdminReviewReportDialog({
  open,
  report = null,
  action = 'RESOLVE_HIDE',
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

  const isResolveHide = action === 'RESOLVE_HIDE'
  const reviewTypeLabel =
    report?.reviewType === 'STORE' ? 'Đánh giá cửa hàng' : 'Đánh giá sản phẩm'

  return (
    <AnimatePresence>
      {open && report && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.16 }}
          role="dialog"
          aria-modal="true"
          aria-labelledby="admin-handle-report-title"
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
                  id="admin-handle-report-title"
                  className="text-base font-semibold text-foreground"
                >
                  {isResolveHide ? 'Xử lý báo cáo & Ẩn đánh giá' : 'Bác bỏ báo cáo đánh giá'}
                </h2>
                <p className="mt-0.5 text-xs text-muted-foreground tabular-nums">
                  Báo cáo #{report.id} · {reviewTypeLabel} #{report.reviewId}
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

            <ReportHandleFormContent
              key={`${report.id}-${action}`}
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
