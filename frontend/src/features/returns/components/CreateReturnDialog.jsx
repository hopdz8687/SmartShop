import { useEffect, useRef } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, Loader2, RotateCcw, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { createReturnSchema } from '@/features/returns/schemas/returnSchema'
import {
  mapReturnErrorMessage,
  RETURN_REASON_OPTIONS,
} from '@/features/returns/utils/returnFormatters'

const FOCUSABLE_SELECTOR =
  'a[href], button:not([disabled]), textarea:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])'

export function CreateReturnDialog({
  open,
  sellerOrder,
  isPending = false,
  submitError = null,
  onClose,
  onSubmit,
}) {
  const dialogRef = useRef(null)
  const previousFocusRef = useRef(null)

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(createReturnSchema),
    defaultValues: {
      reasonType: 'DEFECTIVE',
      reasonDetail: '',
      evidenceUrls: '',
      refundBankName: '',
      refundBankAccount: '',
      refundAccountHolder: '',
    },
  })

  useEffect(() => {
    if (!open) return
    reset({
      reasonType: 'DEFECTIVE',
      reasonDetail: '',
      evidenceUrls: '',
      refundBankName: '',
      refundBankAccount: '',
      refundAccountHolder: '',
    })
  }, [open, reset])

  useEffect(() => {
    if (!open) return undefined
    previousFocusRef.current = document.activeElement
    const dialogEl = dialogRef.current
    const focusTimer = window.setTimeout(() => {
      if (!dialogEl) return
      const firstInput = dialogEl.querySelector(FOCUSABLE_SELECTOR)
      if (firstInput) firstInput.focus()
      else dialogEl.focus()
    }, 0)

    const onKeyDown = (event) => {
      if (event.key === 'Escape' && !isPending) {
        event.preventDefault()
        onClose?.()
      }
    }
    document.addEventListener('keydown', onKeyDown)
    return () => {
      window.clearTimeout(focusTimer)
      document.removeEventListener('keydown', onKeyDown)
      if (previousFocusRef.current && typeof previousFocusRef.current.focus === 'function') {
        previousFocusRef.current.focus()
      }
    }
  }, [open, isPending, onClose])

  if (!open || !sellerOrder) return null

  const estimatedBaseRefund = Math.max(
    0,
    Number(sellerOrder.subtotal || 0) - Number(sellerOrder.discountAmount || 0),
  )

  const submitForm = (values) => {
    if (isPending) return
    onSubmit?.({
      reasonType: values.reasonType,
      reasonDetail: values.reasonDetail.trim(),
      evidenceUrls: values.evidenceUrls?.trim() || null,
      refundBankName: values.refundBankName?.trim() || null,
      refundBankAccount: values.refundBankAccount?.trim() || null,
      refundAccountHolder: values.refundAccountHolder?.trim() || null,
    })
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-[2px]"
      role="presentation"
      onClick={(e) => {
        if (e.target === e.currentTarget && !isPending) onClose?.()
      }}
    >
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="create-return-title"
        tabIndex={-1}
        className="flex max-h-[90vh] w-full max-w-xl flex-col overflow-hidden rounded-2xl border border-border bg-card shadow-2xl outline-none"
      >
        <div className="flex items-start justify-between gap-3 border-b border-border/70 px-6 py-4">
          <div className="flex items-center gap-2.5">
            <span className="flex size-9 shrink-0 items-center justify-center rounded-xl bg-secondary text-primary">
              <RotateCcw className="size-4" aria-hidden="true" />
            </span>
            <div>
              <h2 id="create-return-title" className="text-lg font-semibold text-foreground">
                Yêu cầu trả hàng / hoàn tiền
              </h2>
              <p className="text-xs text-muted-foreground">
                Đơn <span className="font-mono font-semibold">{sellerOrder.sellerOrderCode}</span> •{' '}
                {sellerOrder.storeName}
              </p>
            </div>
          </div>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            onClick={onClose}
            disabled={isPending}
            aria-label="Đóng hộp thoại"
          >
            <X className="size-4" aria-hidden="true" />
          </Button>
        </div>

        <form onSubmit={handleSubmit(submitForm)} className="flex-1 overflow-y-auto px-6 py-5" noValidate>
          <div className="space-y-4">
            <div className="rounded-xl border border-border/70 bg-muted/30 px-4 py-3 text-xs">
              <div className="flex items-center justify-between gap-2">
                <span className="text-muted-foreground">Tiền hàng dự kiến hoàn (chưa gồm phí ship):</span>
                <span className="text-sm font-bold text-primary tabular-nums">
                  {formatCurrency(estimatedBaseRefund)}
                </span>
              </div>
              <p className="mt-1 text-muted-foreground">
                Yêu cầu áp dụng cho toàn bộ đơn cửa hàng này trong vòng 15 ngày kể từ khi nhận hàng.
              </p>
            </div>

            {submitError ? (
              <Alert variant="destructive" className="border-red-200 bg-red-50 text-red-800">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertDescription className="text-xs text-current/90">
                  {mapReturnErrorMessage(submitError)}
                </AlertDescription>
              </Alert>
            ) : null}

            <div className="space-y-1.5">
              <Label htmlFor="return-reason-type">Lý do trả hàng *</Label>
              <select
                id="return-reason-type"
                disabled={isPending}
                {...register('reasonType')}
                className="flex h-10 w-full rounded-lg border border-input bg-background px-3 py-2 text-sm text-foreground outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                {RETURN_REASON_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
              {errors.reasonType ? (
                <p className="text-xs text-destructive">{errors.reasonType.message}</p>
              ) : null}
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="return-reason-detail">Mô tả chi tiết *</Label>
              <textarea
                id="return-reason-detail"
                rows={3}
                disabled={isPending}
                placeholder="Mô tả tình trạng sản phẩm, lỗi gặp phải..."
                {...register('reasonDetail')}
                className="flex w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
              />
              {errors.reasonDetail ? (
                <p className="text-xs text-destructive">{errors.reasonDetail.message}</p>
              ) : null}
            </div>

            <div className="space-y-1.5">
              <Label htmlFor="return-evidence-urls">Link ảnh / video minh chứng (tùy chọn)</Label>
              <textarea
                id="return-evidence-urls"
                rows={2}
                disabled={isPending}
                placeholder="Nhập mỗi URL một dòng hoặc cách nhau bởi dấu phẩy..."
                {...register('evidenceUrls')}
                className="flex w-full rounded-lg border border-input bg-transparent px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
              />
              {errors.evidenceUrls ? (
                <p className="text-xs text-destructive">{errors.evidenceUrls.message}</p>
              ) : null}
            </div>

            <div className="space-y-3 rounded-xl border border-border/70 bg-muted/20 p-4">
              <p className="text-xs font-semibold text-foreground">
                Thông tin tài khoản nhận hoàn tiền (tùy chọn)
              </p>
              <div className="grid gap-3 sm:grid-cols-2">
                <div className="space-y-1">
                  <Label htmlFor="refund-bank-name" className="text-xs">
                    Ngân hàng
                  </Label>
                  <Input
                    id="refund-bank-name"
                    placeholder="VD: Vietcombank"
                    disabled={isPending}
                    {...register('refundBankName')}
                  />
                </div>
                <div className="space-y-1">
                  <Label htmlFor="refund-bank-account" className="text-xs">
                    Số tài khoản
                  </Label>
                  <Input
                    id="refund-bank-account"
                    placeholder="VD: 0123456789"
                    disabled={isPending}
                    {...register('refundBankAccount')}
                  />
                </div>
                <div className="space-y-1 sm:col-span-2">
                  <Label htmlFor="refund-account-holder" className="text-xs">
                    Tên chủ tài khoản
                  </Label>
                  <Input
                    id="refund-account-holder"
                    placeholder="VD: NGUYEN VAN A"
                    disabled={isPending}
                    {...register('refundAccountHolder')}
                  />
                </div>
              </div>
            </div>
          </div>

          <div className="mt-6 flex items-center justify-end gap-2 border-t border-border/60 pt-4">
            <Button type="button" variant="outline" onClick={onClose} disabled={isPending}>
              Hủy
            </Button>
            <Button type="submit" disabled={isPending} className="font-semibold">
              {isPending ? (
                <>
                  <Loader2 className="mr-1.5 size-4 animate-spin" aria-hidden="true" />
                  Đang gửi...
                </>
              ) : (
                'Gửi yêu cầu trả hàng'
              )}
            </Button>
          </div>
        </form>
      </div>
    </div>
  )
}
