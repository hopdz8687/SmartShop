import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, AlertTriangle, Loader2, X } from 'lucide-react'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'

const cancelOrderSchema = z.object({
  reason: z
    .string()
    .max(1000, 'Lý do hủy đơn tối đa 1000 ký tự')
    .optional()
    .or(z.literal('')),
})

export function CancelOrderDialog({
  open,
  onClose,
  onConfirm,
  isPending,
  error,
  actor = 'CUSTOMER',
  targetLabel = '',
}) {
  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(cancelOrderSchema),
    defaultValues: { reason: '' },
  })

  useEffect(() => {
    if (!open) {
      reset({ reason: '' })
    }
  }, [open, reset])

  useEffect(() => {
    if (!open) return undefined
    const handleKeyDown = (e) => {
      if (e.key === 'Escape' && !isPending) {
        onClose()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [open, isPending, onClose])

  const submitForm = (values) => {
    const trimmed = values.reason?.trim()
    onConfirm(trimmed ? { reason: trimmed } : {})
  }

  return (
    <AnimatePresence>
      {open && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="cancel-order-dialog-title"
        >
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            onClick={() => {
              if (!isPending) onClose()
            }}
            className="fixed inset-0 bg-slate-950/50 backdrop-blur-[2px]"
          />

          <motion.div
            initial={{ opacity: 0, scale: 0.96, y: 8 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.96, y: 8 }}
            transition={{ duration: 0.18 }}
            className="relative z-10 w-full max-w-md rounded-xl border border-border bg-card p-6 shadow-xl"
          >
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-start gap-3">
                <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-red-50 text-destructive border border-red-200">
                  <AlertTriangle className="size-5" aria-hidden="true" />
                </span>
                <div>
                  <h2
                    id="cancel-order-dialog-title"
                    className="text-lg font-bold text-foreground"
                  >
                    Xác nhận hủy đơn hàng
                  </h2>
                  <p className="mt-1 text-sm text-muted-foreground">
                    {actor === 'SELLER'
                      ? `Bạn có chắc chắn muốn hủy đơn ${targetLabel}? Tồn kho sản phẩm sẽ được hoàn lại cho cửa hàng và thao tác này không thể hoàn tác.`
                      : `Bạn có chắc chắn muốn hủy đơn ${targetLabel}? Thanh toán COD sẽ bị hủy và thao tác này không thể hoàn tác.`}
                  </p>
                </div>
              </div>

              <button
                type="button"
                disabled={isPending}
                onClick={onClose}
                aria-label="Đóng hộp thoại"
                className="rounded-md p-1 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground disabled:opacity-40"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>

            {error && (
              <div
                role="alert"
                className="mt-4 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-800"
              >
                <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                <span>{error}</span>
              </div>
            )}

            <form
              onSubmit={handleSubmit(submitForm)}
              className="mt-4 space-y-4"
              noValidate
            >
              <div className="space-y-1.5">
                <Label htmlFor="cancelReason">Lý do hủy đơn (không bắt buộc)</Label>
                <textarea
                  id="cancelReason"
                  rows={3}
                  disabled={isPending}
                  placeholder={
                    actor === 'SELLER'
                      ? 'Ví dụ: Hết hàng trong kho, không liên hệ được người nhận...'
                      : 'Ví dụ: Muốn thay đổi địa chỉ hoặc sản phẩm khác...'
                  }
                  aria-invalid={Boolean(errors.reason)}
                  className="w-full min-w-0 rounded-lg border border-input bg-transparent px-3 py-2 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 disabled:opacity-50"
                  {...register('reason')}
                />
                {errors.reason && (
                  <p className="text-xs font-medium text-destructive">
                    {errors.reason.message}
                  </p>
                )}
              </div>

              <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
                <Button
                  type="button"
                  variant="outline"
                  disabled={isPending}
                  onClick={onClose}
                  className="cursor-pointer"
                >
                  Giữ lại đơn
                </Button>
                <Button
                  type="submit"
                  variant="destructive"
                  disabled={isPending}
                  className="cursor-pointer font-semibold"
                >
                  {isPending && (
                    <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  )}
                  Xác nhận hủy đơn
                </Button>
              </div>
            </form>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}
