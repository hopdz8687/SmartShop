import { useEffect, useId, useRef } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { motion, useReducedMotion } from 'framer-motion'
import {
  AlertCircle,
  AlertTriangle,
  CheckCircle2,
  EyeOff,
  Loader2,
  X,
  XCircle,
} from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { z } from 'zod'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { cn } from '@/lib/utils'

const MAX_NOTE_LENGTH = 1000
const FOCUSABLE_SELECTOR =
  'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"]):not([disabled])'

const handleReportSchema = z.object({
  note: z
    .string()
    .max(
      MAX_NOTE_LENGTH,
      `Ghi chú kiểm duyệt không được vượt quá ${MAX_NOTE_LENGTH.toLocaleString('vi-VN')} ký tự.`,
    ),
})

function getFocusableElements(container) {
  if (!container) return []
  return Array.from(container.querySelectorAll(FOCUSABLE_SELECTOR)).filter(
    (element) =>
      element instanceof HTMLElement &&
      (element.getClientRects().length > 0 || element === document.activeElement),
  )
}

function AdminSocialHandleReportDialogContent({
  report,
  action,
  isSubmitting,
  errorMessage,
  onClose,
  onConfirm,
}) {
  const titleId = useId()
  const noteId = useId()
  const dialogRef = useRef(null)
  const shouldReduceMotion = useReducedMotion()

  const isResolveHide = action === 'RESOLVE_HIDE'
  const isCommentTarget = report.targetType === 'COMMENT'
  const previewText = report.targetPreview?.contentPreview

  const {
    register,
    handleSubmit,
    control,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(handleReportSchema),
    defaultValues: {
      note: '',
    },
  })

  const noteValue = useWatch({ control, name: 'note', defaultValue: '' }) || ''

  useEffect(() => {
    const previousActiveElement =
      document.activeElement instanceof HTMLElement ? document.activeElement : null

    const frameId = window.requestAnimationFrame(() => {
      const container = dialogRef.current
      if (!container) return
      const focusables = getFocusableElements(container)
      if (focusables.length > 0) {
        focusables[0].focus()
      } else {
        container.focus()
      }
    })

    return () => {
      window.cancelAnimationFrame(frameId)
      if (previousActiveElement && previousActiveElement.isConnected) {
        previousActiveElement.focus()
      }
    }
  }, [])

  useEffect(() => {
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isSubmitting) {
        onClose?.()
        return
      }

      if (event.key === 'Tab') {
        const container = dialogRef.current
        if (!container) return
        const focusables = getFocusableElements(container)
        if (focusables.length === 0) {
          event.preventDefault()
          container.focus()
          return
        }

        const first = focusables[0]
        const last = focusables[focusables.length - 1]
        const active = document.activeElement

        if (event.shiftKey) {
          if (active === first || !container.contains(active)) {
            event.preventDefault()
            last.focus()
          }
        } else if (active === last || !container.contains(active)) {
          event.preventDefault()
          first.focus()
        }
      }
    }

    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [isSubmitting, onClose])

  const submitForm = (values) => {
    if (isSubmitting) return
    const trimmed = (values.note || '').trim()
    onConfirm?.(trimmed || undefined)
  }

  const dialogCard = (
    <div
      ref={dialogRef}
      tabIndex={-1}
      className="relative max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-2xl border border-border bg-card p-5 text-card-foreground shadow-2xl focus:outline-none sm:p-6"
      onClick={(event) => event.stopPropagation()}
    >
      <div className="flex items-start justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <div
            className={cn(
              'flex size-10 shrink-0 items-center justify-center rounded-xl',
              isResolveHide
                ? 'bg-destructive/10 text-destructive'
                : 'bg-muted text-foreground',
            )}
          >
            {isResolveHide ? (
              <EyeOff className="size-5" aria-hidden="true" />
            ) : (
              <XCircle className="size-5" aria-hidden="true" />
            )}
          </div>
          <div>
            <h2 id={titleId} className="text-base font-bold tracking-tight sm:text-lg">
              {isResolveHide ? 'Xử lý báo cáo & Ẩn nội dung' : 'Bác bỏ báo cáo'}
            </h2>
            <p className="text-xs text-muted-foreground">
              Báo cáo #{report.id} · {isCommentTarget ? 'Bình luận' : 'Bài viết'} #
              {report.targetId}
            </p>
          </div>
        </div>

        <Button
          type="button"
          variant="ghost"
          size="icon"
          aria-label="Đóng hộp thoại xử lý báo cáo"
          disabled={isSubmitting}
          onClick={onClose}
          className="size-9 shrink-0 cursor-pointer rounded-full"
        >
          <X className="size-4" aria-hidden="true" />
        </Button>
      </div>

      {previewText && (
        <div className="mt-4 rounded-xl border border-border/80 bg-muted/40 px-3.5 py-2.5">
          <p className="text-[11px] font-medium text-muted-foreground">
            Nội dung xem trước
          </p>
          <p className="mt-1 line-clamp-3 whitespace-pre-wrap break-words text-xs leading-relaxed text-foreground sm:text-sm">
            {previewText}
          </p>
        </div>
      )}

      <div className="mt-4 space-y-2.5">
        <div
          className={cn(
            'rounded-xl border px-3.5 py-2.5 text-xs leading-relaxed sm:text-sm',
            isResolveHide
              ? 'border-destructive/30 bg-destructive/5 text-foreground'
              : 'border-border bg-muted/30 text-foreground',
          )}
        >
          {isResolveHide ? (
            <p>
              Báo cáo sẽ chuyển sang trạng thái{' '}
              <strong>Đã xử lý – Ẩn nội dung (RESOLVED_HIDDEN)</strong> và nội dung bị báo
              cáo sẽ bị ẩn khỏi người dùng.
            </p>
          ) : (
            <p>
              Báo cáo sẽ chuyển sang trạng thái <strong>Đã bác bỏ (DISMISSED)</strong> và{' '}
              <strong>không làm thay đổi</strong> trạng thái hiển thị của nội dung.
            </p>
          )}
        </div>

        {isResolveHide && isCommentTarget && (
          <div className="flex items-start gap-2 rounded-xl border border-amber-300 bg-amber-50/90 px-3.5 py-2.5 text-xs leading-relaxed text-amber-950 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-100">
            <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <p>
              Cảnh báo: Ẩn bình luận này có thể ẩn toàn bộ các bình luận con trong cùng nhánh
              và tự động cập nhật lại số lượng bình luận của bài viết.
            </p>
          </div>
        )}
      </div>

      <form onSubmit={handleSubmit(submitForm)} className="mt-4 space-y-4" noValidate>
        <div className="space-y-1.5">
          <div className="flex items-center justify-between gap-2">
            <Label htmlFor={noteId} className="text-sm font-semibold">
              Ghi chú xử lý (không bắt buộc)
            </Label>
            <span
              className={cn(
                'text-[11px] tabular-nums',
                noteValue.length > MAX_NOTE_LENGTH * 0.9
                  ? 'font-medium text-amber-600 dark:text-amber-400'
                  : 'text-muted-foreground',
              )}
            >
              {noteValue.length.toLocaleString('vi-VN')}/
              {MAX_NOTE_LENGTH.toLocaleString('vi-VN')} ký tự
            </span>
          </div>
          <textarea
            id={noteId}
            rows={3}
            maxLength={MAX_NOTE_LENGTH}
            disabled={isSubmitting}
            {...register('note')}
            placeholder="Nhập ghi chú kiểm duyệt nội bộ (tùy chọn)..."
            className={cn(
              'flex min-h-[84px] w-full resize-y rounded-xl border border-input bg-background px-3 py-2 text-sm leading-relaxed text-foreground shadow-xs transition-[color,box-shadow] placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-60',
              errors.note && 'border-destructive focus-visible:ring-destructive/30',
            )}
          />
          {errors.note?.message && (
            <p role="alert" className="text-xs text-destructive">
              {errors.note.message}
            </p>
          )}
        </div>

        {errorMessage && (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertDescription>{errorMessage}</AlertDescription>
          </Alert>
        )}

        <div className="flex flex-col-reverse gap-2 pt-1 sm:flex-row sm:justify-end">
          <Button
            type="button"
            variant="outline"
            disabled={isSubmitting}
            onClick={onClose}
            className="w-full cursor-pointer sm:w-auto"
          >
            Hủy
          </Button>
          <Button
            type="submit"
            variant={isResolveHide ? 'destructive' : 'default'}
            disabled={isSubmitting}
            className="w-full cursor-pointer sm:w-auto"
          >
            {isSubmitting ? (
              <>
                <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                Đang xử lý...
              </>
            ) : isResolveHide ? (
              <>
                <EyeOff className="size-4" aria-hidden="true" />
                Xác nhận Ẩn nội dung
              </>
            ) : (
              <>
                <CheckCircle2 className="size-4" aria-hidden="true" />
                Xác nhận Bác bỏ
              </>
            )}
          </Button>
        </div>
      </form>
    </div>
  )

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
      className="fixed inset-0 z-50 flex items-center justify-center bg-foreground/65 p-4 backdrop-blur-xs"
      onClick={() => !isSubmitting && onClose?.()}
    >
      {shouldReduceMotion ? (
        dialogCard
      ) : (
        <motion.div
          initial={{ opacity: 0, scale: 0.97 }}
          animate={{ opacity: 1, scale: 1 }}
          transition={{ duration: 0.16, ease: 'easeOut' }}
          className="flex w-full justify-center"
        >
          {dialogCard}
        </motion.div>
      )}
    </div>
  )
}

export function AdminSocialHandleReportDialog({
  open,
  report,
  action,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  if (!open || !report || !action) return null

  const dialogKey = `${report.id}-${action}`

  return (
    <AdminSocialHandleReportDialogContent
      key={dialogKey}
      report={report}
      action={action}
      isSubmitting={isSubmitting}
      errorMessage={errorMessage}
      onClose={onClose}
      onConfirm={onConfirm}
    />
  )
}
