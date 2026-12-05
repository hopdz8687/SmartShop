import { useEffect, useId, useRef } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { motion, useReducedMotion } from 'framer-motion'
import {
  AlertCircle,
  AlertTriangle,
  Eye,
  EyeOff,
  Loader2,
  X,
} from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { z } from 'zod'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import {
  SOCIAL_COMMENT_STATUS_LABELS,
  SOCIAL_POST_STATUS_LABELS,
} from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const MAX_REASON_LENGTH = 1000
const FOCUSABLE_SELECTOR =
  'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"]):not([disabled])'

const directModerationSchema = z.object({
  reason: z
    .string()
    .max(
      MAX_REASON_LENGTH,
      `Ghi chú kiểm duyệt không được vượt quá ${MAX_REASON_LENGTH.toLocaleString('vi-VN')} ký tự.`,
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

function AdminSocialDirectModerationDialogContent({
  target,
  action,
  isSubmitting,
  errorMessage,
  onClose,
  onConfirm,
}) {
  const titleId = useId()
  const reasonId = useId()
  const dialogRef = useRef(null)
  const shouldReduceMotion = useReducedMotion()

  const isHide = action === 'HIDE'
  const isPostTarget = target.targetType === 'POST'
  const isCommentTarget = target.targetType === 'COMMENT'
  const statusLabel = target.targetStatus
    ? (isPostTarget
        ? SOCIAL_POST_STATUS_LABELS[target.targetStatus]
        : SOCIAL_COMMENT_STATUS_LABELS[target.targetStatus]) || target.targetStatus
    : null

  const {
    register,
    handleSubmit,
    control,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(directModerationSchema),
    defaultValues: {
      reason: '',
    },
  })

  const reasonValue = useWatch({ control, name: 'reason', defaultValue: '' }) || ''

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
    const trimmed = (values.reason || '').trim()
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
              isHide
                ? 'bg-destructive/10 text-destructive'
                : 'bg-emerald-500/15 text-emerald-700 dark:text-emerald-300',
            )}
          >
            {isHide ? (
              <EyeOff className="size-5" aria-hidden="true" />
            ) : (
              <Eye className="size-5" aria-hidden="true" />
            )}
          </div>
          <div>
            <h2 id={titleId} className="text-base font-bold tracking-tight sm:text-lg">
              {isHide
                ? isPostTarget
                  ? 'Ẩn bài viết trực tiếp'
                  : 'Ẩn bình luận trực tiếp'
                : isPostTarget
                  ? 'Khôi phục bài viết'
                  : 'Khôi phục bình luận'}
            </h2>
            <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-muted-foreground">
              <span>
                {isPostTarget ? 'Bài viết' : 'Bình luận'} #{target.targetId}
              </span>
              {statusLabel && (
                <Badge variant="outline" className="h-4 px-1.5 text-[10px]">
                  Hiện tại: {statusLabel}
                </Badge>
              )}
            </div>
          </div>
        </div>

        <Button
          type="button"
          variant="ghost"
          size="icon"
          aria-label="Đóng hộp thoại kiểm duyệt trực tiếp"
          disabled={isSubmitting}
          onClick={onClose}
          className="size-9 shrink-0 cursor-pointer rounded-full"
        >
          <X className="size-4" aria-hidden="true" />
        </Button>
      </div>

      {target.contentPreview && (
        <div className="mt-4 rounded-xl border border-border/80 bg-muted/40 px-3.5 py-2.5">
          <p className="text-[11px] font-medium text-muted-foreground">
            Nội dung xem trước
          </p>
          <p className="mt-1 line-clamp-3 whitespace-pre-wrap break-words text-xs leading-relaxed text-foreground sm:text-sm">
            {target.contentPreview}
          </p>
        </div>
      )}

      <div className="mt-4 space-y-2.5">
        <div
          className={cn(
            'rounded-xl border px-3.5 py-2.5 text-xs leading-relaxed sm:text-sm',
            isHide
              ? 'border-destructive/30 bg-destructive/5 text-foreground'
              : 'border-emerald-300/60 bg-emerald-50/70 text-foreground dark:border-emerald-800 dark:bg-emerald-950/30',
          )}
        >
          {isPostTarget ? (
            isHide ? (
              <p>
                Bài viết sẽ chuyển sang trạng thái <strong>Đã ẩn (HIDDEN)</strong> và không còn
                hiển thị trên bảng tin công khai.
              </p>
            ) : (
              <p>
                Bài viết sẽ được khôi phục về trạng thái{' '}
                <strong>Đang hiển thị (PUBLISHED)</strong> trên bảng tin công khai.
              </p>
            )
          ) : isHide ? (
            <p>
              Bình luận mục tiêu và toàn bộ các bình luận con đang hiển thị (VISIBLE) trong nhánh
              sẽ bị chuyển sang trạng thái <strong>Đã ẩn (HIDDEN)</strong>, gán cùng mã batch và
              cập nhật lại số lượng bình luận của bài viết.
            </p>
          ) : (
            <p>
              Thao tác này chỉ khôi phục các bình luận đang Ẩn thuộc cùng đợt kiểm duyệt (
              <code>hiddenByLogId</code>) với bình luận mục tiêu và cập nhật lại số lượng bình
              luận.
            </p>
          )}
        </div>

        {isCommentTarget && !isHide && (
          <div className="flex items-start gap-2 rounded-xl border border-amber-300 bg-amber-50/90 px-3.5 py-2.5 text-xs leading-relaxed text-amber-950 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-100">
            <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
            <p>
              Lưu ý: Tất cả bình luận cha (ancestors) phải đang hiển thị mới có thể khôi phục, và
              các bình luận con bị ẩn ở đợt kiểm duyệt khác sẽ không tự động được khôi phục theo.
            </p>
          </div>
        )}
      </div>

      <form onSubmit={handleSubmit(submitForm)} className="mt-4 space-y-4" noValidate>
        <div className="space-y-1.5">
          <div className="flex items-center justify-between gap-2">
            <Label htmlFor={reasonId} className="text-sm font-semibold">
              Lý do kiểm duyệt (không bắt buộc)
            </Label>
            <span
              className={cn(
                'text-[11px] tabular-nums',
                reasonValue.length > MAX_REASON_LENGTH * 0.9
                  ? 'font-medium text-amber-600 dark:text-amber-400'
                  : 'text-muted-foreground',
              )}
            >
              {reasonValue.length.toLocaleString('vi-VN')}/
              {MAX_REASON_LENGTH.toLocaleString('vi-VN')} ký tự
            </span>
          </div>
          <textarea
            id={reasonId}
            rows={3}
            maxLength={MAX_REASON_LENGTH}
            disabled={isSubmitting}
            {...register('reason')}
            placeholder="Nhập lý do ẩn hoặc khôi phục nội dung (tùy chọn)..."
            className={cn(
              'flex min-h-[84px] w-full resize-y rounded-xl border border-input bg-background px-3 py-2 text-sm leading-relaxed text-foreground shadow-xs transition-[color,box-shadow] placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-60',
              errors.reason && 'border-destructive focus-visible:ring-destructive/30',
            )}
          />
          {errors.reason?.message && (
            <p role="alert" className="text-xs text-destructive">
              {errors.reason.message}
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
            variant={isHide ? 'destructive' : 'default'}
            disabled={isSubmitting}
            className="w-full cursor-pointer sm:w-auto"
          >
            {isSubmitting ? (
              <>
                <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                Đang xử lý...
              </>
            ) : isHide ? (
              <>
                <EyeOff className="size-4" aria-hidden="true" />
                {isPostTarget ? 'Xác nhận Ẩn bài viết' : 'Xác nhận Ẩn bình luận'}
              </>
            ) : (
              <>
                <Eye className="size-4" aria-hidden="true" />
                {isPostTarget ? 'Xác nhận Khôi phục bài viết' : 'Xác nhận Khôi phục bình luận'}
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

export function AdminSocialDirectModerationDialog({
  open,
  target,
  action,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  if (!open || !target || !action) return null

  const dialogKey = `${target.targetType}-${target.targetId}-${action}`

  return (
    <AdminSocialDirectModerationDialogContent
      key={dialogKey}
      target={target}
      action={action}
      isSubmitting={isSubmitting}
      errorMessage={errorMessage}
      onClose={onClose}
      onConfirm={onConfirm}
    />
  )
}
