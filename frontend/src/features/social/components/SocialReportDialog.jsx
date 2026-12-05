import { useEffect, useId, useRef, useState } from 'react'
import { motion, useReducedMotion } from 'framer-motion'
import { AlertCircle, CheckCircle2, Flag, Loader2, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { useCreateSocialReportMutation } from '@/features/social/hooks/useSocialComments'
import {
  SOCIAL_REPORT_REASON_LABELS,
  mapSocialErrorMessage,
} from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const MAX_REASON_DETAIL_LENGTH = 1000
const REPORT_REASON_ENTRIES = Object.entries(SOCIAL_REPORT_REASON_LABELS)
const FOCUSABLE_SELECTOR =
  'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"]):not([disabled])'

function getFocusableElements(container) {
  if (!container) return []
  return Array.from(container.querySelectorAll(FOCUSABLE_SELECTOR)).filter(
    (element) =>
      element instanceof HTMLElement &&
      (element.getClientRects().length > 0 || element === document.activeElement),
  )
}

function SocialReportDialogContent({ target, onClose }) {
  const detailId = useId()
  const titleId = useId()
  const dialogRef = useRef(null)
  const shouldReduceMotion = useReducedMotion()
  const reportMutation = useCreateSocialReportMutation()

  const [reasonCode, setReasonCode] = useState('')
  const [reasonDetail, setReasonDetail] = useState('')
  const [validationError, setValidationError] = useState(null)
  const [serverError, setServerError] = useState(null)
  const [submittedSuccess, setSubmittedSuccess] = useState(false)

  const isPending = reportMutation.isPending
  const targetType = target?.targetType || 'COMMENT'
  const targetId = target?.targetId
  const authorName = target?.authorName || 'người dùng SmartShop'
  const contentPreview = target?.contentPreview || ''
  const isTargetValid = Boolean(targetType && Number(targetId) > 0)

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
    if (!submittedSuccess) return undefined
    const frameId = window.requestAnimationFrame(() => {
      const container = dialogRef.current
      if (!container) return
      const focusables = getFocusableElements(container)
      const targetButton = focusables[focusables.length - 1]
      if (targetButton) {
        targetButton.focus()
      } else {
        container.focus()
      }
    })
    return () => window.cancelAnimationFrame(frameId)
  }, [submittedSuccess])

  useEffect(() => {
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isPending) {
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
  }, [isPending, onClose])

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (isPending) return

    setValidationError(null)
    setServerError(null)

    if (!isTargetValid) {
      setValidationError('Không xác định được nội dung cần báo cáo.')
      return
    }

    if (!reasonCode || !SOCIAL_REPORT_REASON_LABELS[reasonCode]) {
      setValidationError('Vui lòng chọn lý do báo cáo.')
      return
    }

    const trimmedDetail = reasonDetail.trim()
    if (trimmedDetail.length > MAX_REASON_DETAIL_LENGTH) {
      setValidationError(
        `Mô tả chi tiết báo cáo không được vượt quá ${MAX_REASON_DETAIL_LENGTH.toLocaleString('vi-VN')} ký tự.`,
      )
      return
    }

    try {
      await reportMutation.mutateAsync({
        targetType,
        targetId,
        reasonCode,
        reasonDetail: trimmedDetail || undefined,
      })
      setSubmittedSuccess(true)
    } catch (err) {
      setServerError(
        mapSocialErrorMessage(err, 'Không thể gửi báo cáo. Vui lòng thử lại.'),
      )
    }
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
          <div className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-amber-500/15 text-amber-600 dark:text-amber-400">
            <Flag className="size-5" aria-hidden="true" />
          </div>
          <div>
            <h2 id={titleId} className="text-base font-bold tracking-tight sm:text-lg">
              {targetType === 'POST' ? 'Báo cáo bài viết' : 'Báo cáo bình luận'}
            </h2>
            <p className="text-xs text-muted-foreground">
              Nội dung của <span className="font-medium text-foreground">{authorName}</span>
            </p>
          </div>
        </div>

        <Button
          type="button"
          variant="ghost"
          size="icon"
          aria-label="Đóng hộp thoại báo cáo"
          disabled={isPending}
          onClick={onClose}
          className="size-9 shrink-0 cursor-pointer rounded-full"
        >
          <X className="size-4" aria-hidden="true" />
        </Button>
      </div>

      {contentPreview && (
        <div className="mt-4 rounded-xl border border-border/80 bg-muted/40 px-3.5 py-2.5">
          <p className="line-clamp-3 whitespace-pre-wrap break-words text-xs leading-relaxed text-foreground/90 sm:text-sm">
            {contentPreview}
          </p>
        </div>
      )}

      {submittedSuccess ? (
        <div className="mt-5 space-y-4">
          <Alert className="border-emerald-300 bg-emerald-50 text-emerald-950 dark:border-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-100">
            <CheckCircle2 className="size-4" aria-hidden="true" />
            <AlertDescription className="text-sm">
              Đã tiếp nhận báo cáo. Quản trị viên sẽ xem xét và xử lý theo quy định cộng đồng.
            </AlertDescription>
          </Alert>
          <div className="flex justify-end">
            <Button type="button" onClick={onClose} className="cursor-pointer">
              Đóng
            </Button>
          </div>
        </div>
      ) : (
        <form onSubmit={handleSubmit} className="mt-4 space-y-4" noValidate>
          <fieldset className="space-y-2" disabled={isPending}>
            <legend className="text-sm font-semibold text-foreground">
              Lý do báo cáo <span className="text-destructive">*</span>
            </legend>
            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
              {REPORT_REASON_ENTRIES.map(([code, label]) => {
                const isSelected = reasonCode === code
                return (
                  <label
                    key={code}
                    className={cn(
                      'flex cursor-pointer items-center gap-2.5 rounded-xl border px-3 py-2.5 text-xs font-medium transition-colors sm:text-sm',
                      isSelected
                        ? 'border-primary bg-primary/10 text-foreground'
                        : 'border-border bg-background text-foreground/85 hover:bg-muted/60',
                      isPending && 'cursor-not-allowed opacity-60',
                    )}
                  >
                    <input
                      type="radio"
                      name="social-report-reason"
                      value={code}
                      checked={isSelected}
                      disabled={isPending}
                      onChange={() => {
                        setReasonCode(code)
                        if (validationError) setValidationError(null)
                      }}
                      className="size-4 accent-primary"
                    />
                    <span className="leading-snug">{label}</span>
                  </label>
                )
              })}
            </div>
          </fieldset>

          <div className="space-y-1.5">
            <div className="flex items-center justify-between gap-2">
              <Label htmlFor={detailId} className="text-sm font-semibold">
                Mô tả thêm (không bắt buộc)
              </Label>
              <span
                className={cn(
                  'text-[11px] tabular-nums',
                  reasonDetail.length > MAX_REASON_DETAIL_LENGTH * 0.9
                    ? 'font-medium text-amber-600 dark:text-amber-400'
                    : 'text-muted-foreground',
                )}
              >
                {reasonDetail.length.toLocaleString('vi-VN')}/
                {MAX_REASON_DETAIL_LENGTH.toLocaleString('vi-VN')} ký tự
              </span>
            </div>
            <textarea
              id={detailId}
              rows={3}
              maxLength={MAX_REASON_DETAIL_LENGTH}
              disabled={isPending}
              value={reasonDetail}
              onChange={(event) => {
                setReasonDetail(event.target.value)
                if (validationError) setValidationError(null)
              }}
              placeholder="Cung cấp thêm thông tin giúp quản trị viên xem xét chính xác hơn..."
              className="flex min-h-[84px] w-full resize-y rounded-xl border border-input bg-background px-3 py-2 text-sm leading-relaxed text-foreground shadow-xs transition-[color,box-shadow] placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-60"
            />
          </div>

          {(validationError || serverError) && (
            <Alert variant="destructive">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription>{validationError || serverError}</AlertDescription>
            </Alert>
          )}

          <div className="flex flex-col-reverse gap-2 pt-1 sm:flex-row sm:justify-end">
            <Button
              type="button"
              variant="outline"
              disabled={isPending}
              onClick={onClose}
              className="w-full cursor-pointer sm:w-auto"
            >
              Hủy
            </Button>
            <Button
              type="submit"
              disabled={isPending || !isTargetValid}
              className="w-full cursor-pointer sm:w-auto"
            >
              {isPending ? (
                <>
                  <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  Đang gửi báo cáo...
                </>
              ) : (
                <>
                  <Flag className="size-4" aria-hidden="true" />
                  Gửi báo cáo
                </>
              )}
            </Button>
          </div>
        </form>
      )}
    </div>
  )

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
      className="fixed inset-0 z-50 flex items-center justify-center bg-foreground/65 p-4 backdrop-blur-xs"
      onClick={() => !isPending && onClose?.()}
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

export function SocialReportDialog({ open, target, onClose }) {
  if (!open || !target) return null

  const dialogKey = `${target.targetType || 'COMMENT'}-${target.targetId ?? 'none'}`

  return (
    <SocialReportDialogContent
      key={dialogKey}
      target={target}
      onClose={onClose}
    />
  )
}
