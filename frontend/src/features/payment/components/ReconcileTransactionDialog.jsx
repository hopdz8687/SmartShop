import { useEffect, useMemo, useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AnimatePresence, motion, useReducedMotion } from 'framer-motion'
import {
  AlertCircle,
  AlertTriangle,
  Ban,
  CheckCircle2,
  Loader2,
  RefreshCw,
  Scale,
  X,
} from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { createReconcileSchema } from '@/features/payment/schemas/reconciliationSchema'

const OUTCOME_OPTIONS = [
  {
    value: 'SETTLED_MANUALLY',
    title: 'Xác nhận đã thanh toán (SETTLED_MANUALLY)',
    description: 'Đã đối chiếu VNPay Merchant Portal và xác nhận tiền đã vào hợp lệ.',
    icon: CheckCircle2,
    activeClass: 'border-emerald-600 bg-emerald-50/70 ring-1 ring-emerald-600',
  },
  {
    value: 'REFUNDED_TO_CUSTOMER',
    title: 'Đã hoàn tiền thủ công (REFUNDED_TO_CUSTOMER)',
    description: 'Đã hoàn tiền cho khách hàng bên ngoài qua VNPay Merchant Portal.',
    icon: RefreshCw,
    activeClass: 'border-blue-600 bg-blue-50/70 ring-1 ring-blue-600',
  },
  {
    value: 'DUPLICATE_OR_INVALID',
    title: 'Giao dịch trùng / Không hợp lệ (DUPLICATE_OR_INVALID)',
    description: 'Đóng giao dịch trùng hoặc vô hiệu, không đánh dấu Payment là PAID.',
    icon: Ban,
    activeClass: 'border-slate-700 bg-slate-100/80 ring-1 ring-slate-700',
  },
]

function ReconcileDialogContent({
  transaction,
  isPending,
  errorMessage,
  onClose,
  onConfirm,
}) {
  const shouldReduceMotion = useReducedMotion()
  const [confirmStep, setConfirmStep] = useState(false)
  const [pendingValues, setPendingValues] = useState(null)

  const maxAmount = Number(transaction?.amount ?? 0)
  const schema = useMemo(() => createReconcileSchema(maxAmount), [maxAmount])

  const {
    register,
    handleSubmit,
    setValue,
    control,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(schema),
    defaultValues: {
      outcome: 'SETTLED_MANUALLY',
      refundAmount: '',
      reconciliationReference: '',
      reconciliationNote: '',
    },
  })

  const selectedOutcome = useWatch({ control, name: 'outcome' }) || 'SETTLED_MANUALLY'
  const noteValue = useWatch({ control, name: 'reconciliationNote' }) || ''

  useEffect(() => {
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !isPending) {
        onClose()
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [isPending, onClose])

  const handleSelectOutcome = (outcomeValue) => {
    setValue('outcome', outcomeValue, { shouldValidate: true })
    if (outcomeValue !== 'REFUNDED_TO_CUSTOMER') {
      setValue('refundAmount', '', { shouldValidate: true })
    }
    setConfirmStep(false)
    setPendingValues(null)
  }

  const handleValidatedSubmit = (values) => {
    setPendingValues(values)
    setConfirmStep(true)
  }

  const handleFinalConfirm = () => {
    if (!pendingValues) return
    const payload = {
      outcome: pendingValues.outcome,
      reconciliationReference: pendingValues.reconciliationReference?.trim() || null,
      reconciliationNote: pendingValues.reconciliationNote.trim(),
    }
    if (pendingValues.outcome === 'REFUNDED_TO_CUSTOMER') {
      payload.refundAmount = Number(pendingValues.refundAmount)
    }
    onConfirm(payload)
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="reconcile-dialog-title"
    >
      <motion.div
        initial={shouldReduceMotion ? false : { opacity: 0 }}
        animate={{ opacity: 1 }}
        exit={shouldReduceMotion ? { opacity: 0 } : { opacity: 0 }}
        transition={{ duration: shouldReduceMotion ? 0 : 0.15 }}
        onClick={() => !isPending && onClose()}
        className="fixed inset-0 bg-slate-950/50"
      />

      <motion.div
        initial={shouldReduceMotion ? false : { opacity: 0, scale: 0.97, y: 8 }}
        animate={{ opacity: 1, scale: 1, y: 0 }}
        exit={shouldReduceMotion ? { opacity: 0 } : { opacity: 0, scale: 0.97, y: 8 }}
        transition={{ duration: shouldReduceMotion ? 0 : 0.18 }}
        className="relative z-10 max-h-[90vh] w-full max-w-xl overflow-y-auto rounded-xl border border-border bg-card p-6 shadow-xl"
      >
        <div className="flex items-start justify-between gap-3 border-b border-border pb-4">
          <div className="flex items-start gap-3">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-secondary text-primary">
              <Scale className="size-5" aria-hidden="true" />
            </span>
            <div>
              <h2 id="reconcile-dialog-title" className="text-lg font-semibold text-foreground">
                Xử lý đối soát giao dịch
              </h2>
              <p className="mt-0.5 text-xs text-muted-foreground">
                Mã giao dịch:{' '}
                <span className="font-mono font-semibold text-foreground">
                  {transaction.txnRef}
                </span>{' '}
                · Số tiền:{' '}
                <span className="font-semibold text-foreground tabular-nums">
                  {formatCurrency(transaction.amount)}
                </span>
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            disabled={isPending}
            aria-label="Đóng hộp thoại đối soát"
            className="cursor-pointer rounded-lg p-1.5 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground disabled:cursor-not-allowed disabled:opacity-50"
          >
            <X className="size-4" aria-hidden="true" />
          </button>
        </div>

        {errorMessage && (
          <Alert variant="destructive" className="mt-4">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể thực hiện đối soát</AlertTitle>
            <AlertDescription>{errorMessage}</AlertDescription>
          </Alert>
        )}

        {!confirmStep ? (
          <form onSubmit={handleSubmit(handleValidatedSubmit)} className="mt-4 space-y-4" noValidate>
            <div className="space-y-2">
              <Label className="text-sm font-medium text-foreground">
                Chọn kết quả đối soát <span className="text-destructive">*</span>
              </Label>
              <div className="space-y-2" role="radiogroup" aria-label="Kết quả đối soát">
                {OUTCOME_OPTIONS.map((opt) => {
                  const Icon = opt.icon
                  const isSelected = selectedOutcome === opt.value
                  return (
                    <button
                      key={opt.value}
                      type="button"
                      role="radio"
                      aria-checked={isSelected}
                      onClick={() => handleSelectOutcome(opt.value)}
                      className={`flex w-full cursor-pointer items-start gap-3 rounded-lg border p-3 text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring ${
                        isSelected
                          ? opt.activeClass
                          : 'border-border bg-background hover:bg-muted/60'
                      }`}
                    >
                      <Icon
                        className={`mt-0.5 size-4 shrink-0 ${
                          isSelected ? 'text-foreground' : 'text-muted-foreground'
                        }`}
                        aria-hidden="true"
                      />
                      <div className="min-w-0 flex-1">
                        <p className="text-sm font-semibold text-foreground">{opt.title}</p>
                        <p className="mt-0.5 text-xs text-muted-foreground">{opt.description}</p>
                      </div>
                    </button>
                  )
                })}
              </div>
              {errors.outcome && (
                <p className="text-xs text-destructive">{errors.outcome.message}</p>
              )}
            </div>

            {selectedOutcome === 'SETTLED_MANUALLY' && (
              <Alert className="border-amber-200 bg-amber-50 text-amber-900">
                <AlertTriangle className="size-4 text-amber-700" aria-hidden="true" />
                <AlertTitle>Lưu ý khi xác nhận thanh toán thủ công</AlertTitle>
                <AlertDescription className="text-amber-800">
                  Hệ thống sẽ chuyển các Payment liên quan từ PENDING sang PAID nếu tất cả
                  SellerOrder vẫn đang PENDING và khớp phân bổ. SellerOrder{' '}
                  <strong>không</strong> tự động chuyển sang CONFIRMED.
                </AlertDescription>
              </Alert>
            )}

            {selectedOutcome === 'REFUNDED_TO_CUSTOMER' && (
              <Alert className="border-blue-200 bg-blue-50 text-blue-900">
                <RefreshCw className="size-4 text-blue-700" aria-hidden="true" />
                <AlertTitle>Hoàn tiền thủ công ngoài hệ thống</AlertTitle>
                <AlertDescription className="text-blue-800">
                  SmartShop không tích hợp Refund API tự động. Vui lòng hoàn tiền trực tiếp trên
                  VNPay Merchant Portal trước khi xác nhận bước này. Payment sẽ không được đánh dấu
                  PAID.
                </AlertDescription>
              </Alert>
            )}

            {selectedOutcome === 'DUPLICATE_OR_INVALID' && (
              <Alert className="border-slate-200 bg-slate-50 text-slate-800">
                <Ban className="size-4 text-slate-600" aria-hidden="true" />
                <AlertTitle>Đóng giao dịch trùng / không hợp lệ</AlertTitle>
                <AlertDescription>
                  Giao dịch sẽ chuyển sang RECONCILED với kết quả DUPLICATE_OR_INVALID. Không có
                  Payment nào bị chuyển sang PAID.
                </AlertDescription>
              </Alert>
            )}

            {selectedOutcome === 'REFUNDED_TO_CUSTOMER' && (
              <div className="space-y-1.5">
                <div className="flex items-center justify-between gap-2">
                  <Label htmlFor="reconcile-refund-amount">
                    Số tiền đã hoàn (VND) <span className="text-destructive">*</span>
                  </Label>
                  <button
                    type="button"
                    onClick={() =>
                      setValue('refundAmount', String(maxAmount), { shouldValidate: true })
                    }
                    className="cursor-pointer text-xs font-medium text-primary hover:underline"
                  >
                    Điền toàn bộ ({formatCurrency(maxAmount)})
                  </button>
                </div>
                <Input
                  id="reconcile-refund-amount"
                  type="number"
                  step="1"
                  min="1"
                  max={maxAmount}
                  placeholder={`Tối đa ${maxAmount}`}
                  aria-invalid={Boolean(errors.refundAmount)}
                  {...register('refundAmount')}
                />
                {errors.refundAmount && (
                  <p className="text-xs text-destructive">{errors.refundAmount.message}</p>
                )}
              </div>
            )}

            <div className="space-y-1.5">
              <Label htmlFor="reconcile-reference">
                Mã tham chiếu đối soát{' '}
                {selectedOutcome !== 'DUPLICATE_OR_INVALID' ? (
                  <span className="text-destructive">*</span>
                ) : (
                  <span className="text-xs font-normal text-muted-foreground">(tùy chọn)</span>
                )}
              </Label>
              <Input
                id="reconcile-reference"
                maxLength={120}
                placeholder={
                  selectedOutcome === 'SETTLED_MANUALLY'
                    ? 'VD: VNP-PORTAL-20261201-01'
                    : selectedOutcome === 'REFUNDED_TO_CUSTOMER'
                      ? 'VD: VNP-REFUND-8899'
                      : 'VD: DUP-TRACE-01'
                }
                aria-invalid={Boolean(errors.reconciliationReference)}
                {...register('reconciliationReference')}
              />
              {errors.reconciliationReference && (
                <p className="text-xs text-destructive">{errors.reconciliationReference.message}</p>
              )}
            </div>

            <div className="space-y-1.5">
              <div className="flex items-center justify-between">
                <Label htmlFor="reconcile-note">
                  Ghi chú đối soát <span className="text-destructive">*</span>
                </Label>
                <span className="text-xs text-muted-foreground tabular-nums">
                  {noteValue.length}/1000
                </span>
              </div>
              <textarea
                id="reconcile-note"
                rows={3}
                maxLength={1000}
                placeholder="Ghi rõ bằng chứng kiểm tra trên VNPay Merchant Portal hoặc lý do xử lý..."
                aria-invalid={Boolean(errors.reconciliationNote)}
                className="flex w-full rounded-lg border border-input bg-background px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring disabled:cursor-not-allowed disabled:opacity-50 aria-[invalid=true]:border-destructive"
                {...register('reconciliationNote')}
              />
              {errors.reconciliationNote && (
                <p className="text-xs text-destructive">{errors.reconciliationNote.message}</p>
              )}
            </div>

            <div className="flex items-center justify-end gap-2 border-t border-border pt-4">
              <Button
                type="button"
                variant="outline"
                onClick={onClose}
                disabled={isPending}
                className="cursor-pointer"
              >
                Hủy
              </Button>
              <Button type="submit" disabled={isPending} className="cursor-pointer">
                Tiếp tục xác nhận
              </Button>
            </div>
          </form>
        ) : (
          <div className="mt-4 space-y-4">
            <Alert className="border-amber-200 bg-amber-50 text-amber-900">
              <AlertTriangle className="size-4 text-amber-700" aria-hidden="true" />
              <AlertTitle>Xác nhận thao tác đối soát cuối cùng</AlertTitle>
              <AlertDescription className="text-amber-800">
                Thao tác này sẽ chuyển giao dịch sang trạng thái <strong>RECONCILED</strong> và
                không thể hoàn tác qua giao diện. Vui lòng kiểm tra kỹ thông tin bên dưới.
              </AlertDescription>
            </Alert>

            <dl className="space-y-2 rounded-lg border border-border bg-muted/40 p-4 text-sm">
              <div className="flex justify-between gap-4">
                <dt className="text-muted-foreground">Kết quả đối soát</dt>
                <dd className="font-semibold text-foreground">{pendingValues?.outcome}</dd>
              </div>
              {pendingValues?.outcome === 'REFUNDED_TO_CUSTOMER' && (
                <div className="flex justify-between gap-4">
                  <dt className="text-muted-foreground">Số tiền hoàn</dt>
                  <dd className="font-semibold text-foreground tabular-nums">
                    {formatCurrency(Number(pendingValues.refundAmount))}
                  </dd>
                </div>
              )}
              <div className="flex justify-between gap-4">
                <dt className="text-muted-foreground">Mã tham chiếu</dt>
                <dd className="font-mono text-foreground">
                  {pendingValues?.reconciliationReference?.trim() || '—'}
                </dd>
              </div>
              <div className="space-y-1 border-t border-border/70 pt-2">
                <dt className="text-muted-foreground">Ghi chú</dt>
                <dd className="whitespace-pre-wrap text-foreground">
                  {pendingValues?.reconciliationNote?.trim()}
                </dd>
              </div>
            </dl>

            <div className="flex items-center justify-end gap-2 border-t border-border pt-4">
              <Button
                type="button"
                variant="outline"
                onClick={() => setConfirmStep(false)}
                disabled={isPending}
                className="cursor-pointer"
              >
                Quay lại chỉnh sửa
              </Button>
              <Button
                type="button"
                onClick={handleFinalConfirm}
                disabled={isPending}
                className="cursor-pointer"
              >
                {isPending && <Loader2 className="mr-2 size-4 animate-spin" aria-hidden="true" />}
                Xác nhận đối soát
              </Button>
            </div>
          </div>
        )}
      </motion.div>
    </div>
  )
}

export function ReconcileTransactionDialog({
  open,
  transaction,
  isPending,
  errorMessage,
  onClose,
  onConfirm,
}) {
  return (
    <AnimatePresence>
      {open && transaction && (
        <ReconcileDialogContent
          key={transaction.id}
          transaction={transaction}
          isPending={isPending}
          errorMessage={errorMessage}
          onClose={onClose}
          onConfirm={onConfirm}
        />
      )}
    </AnimatePresence>
  )
}
