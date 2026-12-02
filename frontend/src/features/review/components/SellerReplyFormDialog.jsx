import { useCallback, useEffect, useId, useRef } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, Loader2, MessageSquareReply, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Label } from '@/components/ui/label'
import { sellerReplySchema } from '@/features/review/schemas/reviewSchemas'

function SellerReplyFormContent({
  initialReply,
  isSubmitting,
  errorMessage,
  onCancel,
  onSubmit,
}) {
  const textareaId = useId()
  const isEditing = Boolean(initialReply?.id)

  const {
    control,
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(sellerReplySchema),
    defaultValues: {
      replyText: initialReply?.replyText ?? '',
    },
  })

  const replyTextValue = useWatch({ control, name: 'replyText' }) || ''

  const handleFormSubmit = (values) => {
    if (isSubmitting) return
    onSubmit?.({ replyText: values.replyText.trim() })
  }

  return (
    <form onSubmit={handleSubmit(handleFormSubmit)} className="mt-4 space-y-4" noValidate>
      <div className="space-y-1.5">
        <div className="flex items-center justify-between gap-2">
          <Label htmlFor={textareaId}>
            Nội dung phản hồi <span className="text-destructive">*</span>
          </Label>
          <span className="text-xs text-muted-foreground tabular-nums">
            {replyTextValue.length}/2000
          </span>
        </div>

        <textarea
          id={textareaId}
          rows={5}
          maxLength={2000}
          disabled={isSubmitting}
          placeholder="Cảm ơn khách hàng hoặc giải đáp chi tiết về đánh giá này..."
          className="w-full rounded-lg border border-input bg-card px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50 disabled:opacity-60"
          {...register('replyText')}
        />

        {errors.replyText && (
          <p className="text-xs text-destructive">{errors.replyText.message}</p>
        )}
      </div>

      {errorMessage && (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="text-xs">{errorMessage}</AlertDescription>
        </Alert>
      )}

      <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border/60 pt-3.5">
        <Button
          type="button"
          variant="outline"
          className="min-h-11"
          disabled={isSubmitting}
          onClick={onCancel}
        >
          Hủy
        </Button>
        <Button type="submit" className="min-h-11 gap-1.5" disabled={isSubmitting}>
          {isSubmitting && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
          {isEditing ? 'Lưu thay đổi' : 'Gửi phản hồi'}
        </Button>
      </div>
    </form>
  )
}

export function SellerReplyFormDialog({
  open,
  reviewType = 'PRODUCT',
  reviewId,
  authorName = 'Khách hàng',
  initialReply = null,
  isSubmitting = false,
  errorMessage = null,
  onClose,
  onSubmit,
}) {
  const escapeStateRef = useRef({ blocked: false, onClose })

  useEffect(() => {
    escapeStateRef.current = {
      blocked: isSubmitting,
      onClose,
    }
  }, [isSubmitting, onClose])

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

  const handleClose = useCallback(() => {
    if (isSubmitting) return
    onClose?.()
  }, [isSubmitting, onClose])

  const isEditing = Boolean(initialReply?.id)
  const formKey = `${reviewType}-${reviewId ?? 'none'}-${initialReply?.id ?? 'new'}-${initialReply?.updatedAt ?? ''}`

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
          aria-labelledby="seller-reply-dialog-title"
          className="fixed inset-0 z-50 flex items-center justify-center bg-foreground/60 p-4 backdrop-blur-xs"
          onClick={handleClose}
        >
          <motion.div
            initial={{ opacity: 0, scale: 0.98 }}
            animate={{ opacity: 1, scale: 1 }}
            exit={{ opacity: 0, scale: 0.98 }}
            transition={{ duration: 0.16 }}
            className="w-full max-w-lg rounded-xl border border-border bg-card p-5 shadow-lg"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-3 border-b border-border/60 pb-3.5">
              <div className="flex items-center gap-2.5">
                <div className="flex size-10 shrink-0 items-center justify-center rounded-full bg-secondary text-primary">
                  <MessageSquareReply className="size-5" aria-hidden="true" />
                </div>
                <div>
                  <h2
                    id="seller-reply-dialog-title"
                    className="text-base font-semibold text-foreground"
                  >
                    {isEditing ? 'Chỉnh sửa phản hồi' : 'Phản hồi đánh giá'}
                  </h2>
                  <p className="text-xs text-muted-foreground">
                    Phản hồi đánh giá của {authorName}
                  </p>
                </div>
              </div>

              <Button
                type="button"
                variant="ghost"
                size="icon"
                className="size-11 shrink-0"
                aria-label="Đóng hộp thoại phản hồi"
                disabled={isSubmitting}
                onClick={handleClose}
              >
                <X className="size-4" aria-hidden="true" />
              </Button>
            </div>

            <SellerReplyFormContent
              key={formKey}
              initialReply={initialReply}
              isSubmitting={isSubmitting}
              errorMessage={errorMessage}
              onCancel={handleClose}
              onSubmit={onSubmit}
            />
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}
