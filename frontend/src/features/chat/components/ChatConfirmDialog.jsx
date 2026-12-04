import { useEffect } from 'react'
import { AlertCircle, Loader2, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'

export function ChatConfirmDialog({
  open,
  title,
  description,
  confirmLabel = 'Xác nhận',
  cancelLabel = 'Hủy',
  confirmVariant = 'destructive',
  isPending = false,
  errorMessage = null,
  onConfirm,
  onCancel,
}) {
  useEffect(() => {
    if (!open) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isPending) {
        onCancel?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [open, isPending, onCancel])

  if (!open) return null

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="chat-confirm-dialog-title"
      onClick={() => !isPending && onCancel?.()}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-xs"
    >
      <div
        onClick={(e) => e.stopPropagation()}
        className="w-full max-w-md overflow-hidden rounded-2xl border border-border bg-card text-card-foreground shadow-2xl"
      >
        <div className="flex items-center justify-between gap-3 border-b border-border px-4 py-3 sm:px-5">
          <h3 id="chat-confirm-dialog-title" className="text-base font-bold text-foreground">
            {title}
          </h3>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            disabled={isPending}
            onClick={onCancel}
            aria-label="Đóng hộp thoại xác nhận"
            className="size-8 cursor-pointer rounded-full"
          >
            <X className="size-4" aria-hidden="true" />
          </Button>
        </div>

        <div className="space-y-3 px-4 py-4 sm:px-5">
          <p className="text-sm leading-relaxed text-muted-foreground">{description}</p>

          {errorMessage && (
            <Alert variant="destructive" className="border-red-200 bg-red-50 py-2 text-red-800">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription className="text-xs text-current/90">
                {errorMessage}
              </AlertDescription>
            </Alert>
          )}
        </div>

        <div className="flex flex-col-reverse gap-2 border-t border-border bg-muted/20 px-4 py-3 sm:flex-row sm:justify-end sm:px-5">
          <Button
            type="button"
            variant="outline"
            disabled={isPending}
            onClick={onCancel}
            className="w-full cursor-pointer sm:w-auto"
          >
            {cancelLabel}
          </Button>
          <Button
            type="button"
            variant={confirmVariant}
            disabled={isPending}
            onClick={onConfirm}
            className="w-full cursor-pointer sm:w-auto"
          >
            {isPending && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
            {confirmLabel}
          </Button>
        </div>
      </div>
    </div>
  )
}
