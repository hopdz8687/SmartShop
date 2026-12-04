import { useEffect } from 'react'
import { AlertTriangle, Loader2, Trash2, X } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function SocialDeleteCommentDialog({
  open,
  isDeleting = false,
  errorMessage = null,
  onConfirm,
  onClose,
}) {
  useEffect(() => {
    if (!open || isDeleting) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [open, isDeleting, onClose])

  if (!open) return null

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="delete-social-comment-title"
      className="fixed inset-0 z-50 flex items-center justify-center bg-foreground/65 p-4 backdrop-blur-xs"
      onClick={() => !isDeleting && onClose?.()}
    >
      <div
        className="relative w-full max-w-md rounded-2xl border border-border bg-card p-6 text-card-foreground shadow-2xl"
        onClick={(event) => event.stopPropagation()}
      >
        <Button
          type="button"
          variant="ghost"
          size="icon"
          aria-label="Đóng hộp thoại xóa bình luận"
          disabled={isDeleting}
          onClick={onClose}
          className="absolute top-3 right-3 size-9 cursor-pointer rounded-full"
        >
          <X className="size-4" aria-hidden="true" />
        </Button>

        <div className="mb-4 flex size-11 items-center justify-center rounded-xl bg-destructive/10 text-destructive">
          <AlertTriangle className="size-5" aria-hidden="true" />
        </div>

        <h2
          id="delete-social-comment-title"
          className="text-lg font-bold tracking-tight"
        >
          Xóa bình luận này?
        </h2>
        <p className="mt-1.5 text-sm leading-relaxed text-muted-foreground">
          Xóa bình luận này cũng sẽ xóa toàn bộ phản hồi bên dưới. Bạn có chắc chắn muốn tiếp tục?
        </p>

        {errorMessage && (
          <p
            role="alert"
            className="mt-3 rounded-lg bg-destructive/10 px-3 py-2 text-xs text-destructive"
          >
            {errorMessage}
          </p>
        )}

        <div className="mt-6 flex flex-col gap-2 sm:flex-row-reverse">
          <Button
            type="button"
            variant="destructive"
            disabled={isDeleting}
            onClick={onConfirm}
            className="w-full cursor-pointer sm:w-auto"
          >
            {isDeleting ? (
              <>
                <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                Đang xóa...
              </>
            ) : (
              <>
                <Trash2 className="size-4" aria-hidden="true" />
                Xóa bình luận
              </>
            )}
          </Button>
          <Button
            type="button"
            variant="outline"
            disabled={isDeleting}
            onClick={onClose}
            className="w-full cursor-pointer sm:w-auto"
          >
            Hủy
          </Button>
        </div>
      </div>
    </div>
  )
}
