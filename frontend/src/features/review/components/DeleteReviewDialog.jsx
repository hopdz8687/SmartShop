import { useEffect } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, Loader2, Trash2, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'

export function DeleteReviewDialog({
  open,
  targetLabel = 'đánh giá này',
  isPending = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  useEffect(() => {
    if (!open) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isPending) {
        onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [open, isPending, onClose])

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          transition={{ duration: 0.16 }}
          role="dialog"
          aria-modal="true"
          aria-labelledby="delete-review-dialog-title"
          className="fixed inset-0 z-50 flex items-center justify-center bg-foreground/60 p-4 backdrop-blur-xs"
          onClick={() => !isPending && onClose?.()}
        >
          <motion.div
            initial={{ opacity: 0, scale: 0.98 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 0.98 }}
            transition={{ duration: 0.16 }}
            className="w-full max-w-md rounded-xl border border-border bg-card p-5 shadow-lg"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-center gap-2.5">
                <div className="flex size-10 shrink-0 items-center justify-center rounded-full bg-destructive/10 text-destructive">
                  <Trash2 className="size-5" aria-hidden="true" />
                </div>
                <h2
                  id="delete-review-dialog-title"
                  className="text-base font-semibold text-foreground"
                >
                  Xóa đánh giá vĩnh viễn?
                </h2>
              </div>

              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="size-11 shrink-0"
                aria-label="Đóng hộp thoại"
                disabled={isPending}
                onClick={onClose}
              >
                <X className="size-4" aria-hidden="true" />
              </Button>
            </div>

            <p className="mt-3 text-sm leading-relaxed text-muted-foreground">
              Bạn có chắc muốn xóa <strong className="text-foreground">{targetLabel}</strong>?
              Đánh giá cùng ảnh/video đính kèm và phản hồi của người bán (nếu có) sẽ bị xóa
              khỏi hiển thị. Nếu đơn hàng vẫn đủ điều kiện, bạn có thể viết lại đánh giá mới sau
              khi xóa.
            </p>

            {errorMessage && (
              <Alert variant="destructive" className="mt-3">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertDescription className="text-xs">{errorMessage}</AlertDescription>
              </Alert>
            )}

            <div className="mt-5 flex flex-wrap items-center justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                className="min-h-11"
                disabled={isPending}
                onClick={onClose}
              >
                Hủy
              </Button>
              <Button
                type="button"
                variant="destructive"
                className="min-h-11 gap-1.5"
                disabled={isPending}
                onClick={onConfirm}
              >
                {isPending && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
                Xác nhận xóa
              </Button>
            </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}
