import { useEffect } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, Loader2, Trash2, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'

export function DeleteAddressDialog({
  address,
  isPending = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  useEffect(() => {
    if (!address) return undefined
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !isPending) onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [address, isPending, onClose])

  return (
    <AnimatePresence>
      {address && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="delete-address-title"
        >
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            onClick={() => !isPending && onClose()}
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
                <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-red-50 text-destructive">
                  <Trash2 className="size-5" aria-hidden="true" />
                </span>
                <div>
                  <h2
                    id="delete-address-title"
                    className="text-lg font-semibold text-foreground"
                  >
                    Xác nhận xóa địa chỉ
                  </h2>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    Hành động này không thể hoàn tác.
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => !isPending && onClose()}
                disabled={isPending}
                aria-label="Đóng hộp thoại"
                className="rounded-md p-1 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground disabled:opacity-50"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>

            <div className="mt-4 space-y-1.5 rounded-lg border border-border/80 bg-muted/30 p-3.5 text-xs">
              <p className="font-semibold text-foreground">
                {address.recipientName} • {address.phone}
              </p>
              <p className="text-muted-foreground">
                {[
                  address.addressDetail,
                  address.ward,
                  address.district,
                  address.province,
                ]
                  .filter(Boolean)
                  .join(', ')}
              </p>
              {address.isDefault && (
                <p className="pt-1 font-medium text-amber-700">
                  Đây là địa chỉ mặc định. Nếu còn địa chỉ khác, hệ thống sẽ tự chuyển
                  mặc định sang địa chỉ gần nhất.
                </p>
              )}
            </div>

            {errorMessage && (
              <Alert
                variant="destructive"
                className="mt-4 border-red-200 bg-red-50 text-red-800"
              >
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertDescription className="text-xs text-current/90">
                  {errorMessage}
                </AlertDescription>
              </Alert>
            )}

            <div className="mt-5 flex flex-wrap justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                onClick={onClose}
                disabled={isPending}
                className="cursor-pointer"
              >
                Hủy bỏ
              </Button>
              <Button
                type="button"
                variant="destructive"
                onClick={() => onConfirm(address.id)}
                disabled={isPending}
                className="cursor-pointer font-semibold"
              >
                {isPending ? (
                  <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                ) : (
                  <Trash2 className="size-4" aria-hidden="true" />
                )}
                {isPending ? 'Đang xóa...' : 'Xóa địa chỉ'}
              </Button>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}
