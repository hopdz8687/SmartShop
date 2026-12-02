import { useEffect, useRef } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, Loader2, Trash2, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'

export function DeleteSellerReplyDialog({
  open,
  authorName = 'khách hàng',
  isPending = false,
  errorMessage = null,
  onClose,
  onConfirm,
}) {
  const escapeStateRef = useRef({ blocked: false, onClose })

  useEffect(() => {
    escapeStateRef.current = { blocked: isPending, onClose }
  }, [isPending, onClose])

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
          aria-labelledby="delete-seller-reply-title"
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
                  id="delete-seller-reply-title"
                  className="text-base font-semibold text-foreground"
                >
                  Xóa phản hồi của cửa hàng?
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
              Thao tác này chỉ xóa <strong className="text-foreground">phản hồi của cửa hàng</strong>{' '}
              đối với đánh giá của {authorName}. Đánh giá gốc của khách hàng vẫn được giữ nguyên.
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
