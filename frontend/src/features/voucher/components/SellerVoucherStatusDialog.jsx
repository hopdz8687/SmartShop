import { useEffect, useRef } from 'react'
import { AnimatePresence, motion, useReducedMotion } from 'framer-motion'
import { AlertCircle, Loader2, Power, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'

export function SellerVoucherStatusDialog({
  open,
  voucher = null,
  isPending = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  const prefersReducedMotion = useReducedMotion()
  const dialogPanelRef = useRef(null)
  const targetStatus = voucher?.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE'
  const isActivating = targetStatus === 'ACTIVE'

  useEffect(() => {
    if (!open) return
    const previousActive =
      document.activeElement instanceof HTMLElement ? document.activeElement : null
    const focusFrame = requestAnimationFrame(() => dialogPanelRef.current?.focus())

    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isPending) {
        event.preventDefault()
        onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => {
      cancelAnimationFrame(focusFrame)
      window.removeEventListener('keydown', handleKeyDown)
      if (previousActive && document.contains(previousActive)) {
        requestAnimationFrame(() => previousActive.focus())
      }
    }
  }, [open, isPending, onClose])

  return (
    <AnimatePresence>
      {open && voucher && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="seller-voucher-status-title"
        >
          <motion.div
            initial={prefersReducedMotion ? false : { opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            onClick={() => !isPending && onClose?.()}
            className="fixed inset-0 bg-slate-950/50 backdrop-blur-[2px]"
            aria-hidden="true"
          />

          <motion.div
            ref={dialogPanelRef}
            tabIndex={-1}
            initial={prefersReducedMotion ? false : { opacity: 0, scale: 0.96 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={prefersReducedMotion ? { opacity: 0 } : { opacity: 0, scale: 0.96 }}
            transition={{ duration: 0.18, ease: 'easeOut' }}
            className="relative z-10 w-full max-w-md overflow-hidden rounded-2xl border border-border bg-card shadow-xl outline-none"
          >
            <div className="flex items-start justify-between gap-3 border-b border-border/70 px-5 py-4">
              <div className="flex items-center gap-2.5">
                <span
                  className={`flex size-9 shrink-0 items-center justify-center rounded-xl ${
                    isActivating
                      ? 'bg-emerald-50 text-emerald-700'
                      : 'bg-amber-50 text-amber-700'
                  }`}
                >
                  <Power className="size-4" aria-hidden="true" />
                </span>
                <div>
                  <h2
                    id="seller-voucher-status-title"
                    className="text-base font-bold text-foreground"
                  >
                    {isActivating ? 'Kích hoạt Voucher' : 'Tạm tắt Voucher'}
                  </h2>
                  <p className="text-xs text-muted-foreground font-mono">{voucher.code}</p>
                </div>
              </div>
              <button
                type="button"
                disabled={isPending}
                onClick={onClose}
                aria-label="Đóng xác nhận"
                className="flex size-8 cursor-pointer items-center justify-center rounded-lg text-muted-foreground hover:bg-muted hover:text-foreground disabled:opacity-50"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>

            <div className="space-y-3 px-5 py-4 text-sm">
              {errorMessage && (
                <Alert variant="destructive" role="alert">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription>{errorMessage}</AlertDescription>
                </Alert>
              )}
              <p className="text-foreground">
                Bạn có chắc chắn muốn{' '}
                <strong>{isActivating ? 'kích hoạt lại' : 'tạm tắt'}</strong> voucher{' '}
                <span className="font-semibold">{voucher.name}</span>?
              </p>
              <p className="text-xs text-muted-foreground">
                {isActivating
                  ? 'Khách hàng sẽ có thể nhìn thấy và áp dụng voucher này nếu còn trong thời hạn hiệu lực.'
                  : 'Khách hàng sẽ không thể áp dụng voucher này cho các đơn hàng mới cho đến khi được bật lại.'}
              </p>
            </div>

            <div className="flex items-center justify-end gap-2 border-t border-border/70 bg-muted/20 px-5 py-3">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={isPending}
                onClick={onClose}
                className="cursor-pointer"
              >
                Hủy
              </Button>
              <Button
                type="button"
                size="sm"
                disabled={isPending}
                onClick={() => onConfirm?.(voucher.id, targetStatus)}
                className="cursor-pointer gap-1.5"
              >
                {isPending && <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />}
                {isActivating ? 'Xác nhận kích hoạt' : 'Xác nhận tạm tắt'}
              </Button>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}
