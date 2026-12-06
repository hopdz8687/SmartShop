import { useEffect, useId, useRef } from 'react'
import { AnimatePresence, motion, useReducedMotion } from 'framer-motion'
import { X } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function AdminUserModalFrame({
  open,
  title,
  description,
  isBusy = false,
  onClose,
  maxWidthClass = 'max-w-lg',
  children,
}) {
  const titleId = useId()
  const descId = useId()
  const shouldReduceMotion = useReducedMotion()
  const closeStateRef = useRef({ blocked: false, onClose })
  const previousFocusRef = useRef(null)

  useEffect(() => {
    closeStateRef.current = { blocked: isBusy, onClose }
  }, [isBusy, onClose])

  useEffect(() => {
    if (!open) return undefined
    previousFocusRef.current = document.activeElement
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !closeStateRef.current.blocked) {
        closeStateRef.current.onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => {
      window.removeEventListener('keydown', handleKeyDown)
      if (previousFocusRef.current instanceof HTMLElement) {
        previousFocusRef.current.focus()
      }
    }
  }, [open])

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/50 p-4 backdrop-blur-[2px]"
          initial={shouldReduceMotion ? false : { opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={shouldReduceMotion ? undefined : { opacity: 0 }}
          onClick={() => {
            if (!isBusy) onClose?.()
          }}
        >
          <motion.div
            role="dialog"
            aria-modal="true"
            aria-labelledby={titleId}
            aria-describedby={description ? descId : undefined}
            className={`w-full ${maxWidthClass} max-h-[90vh] overflow-y-auto rounded-2xl border border-border bg-card p-5 shadow-xl sm:p-6`}
            initial={shouldReduceMotion ? false : { opacity: 0, scale: 0.97, y: 8 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={shouldReduceMotion ? undefined : { opacity: 0, scale: 0.97, y: 8 }}
            transition={{ duration: 0.16 }}
            onClick={(event) => event.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-3 border-b border-border/60 pb-3.5">
              <div className="min-w-0">
                <h2 id={titleId} className="text-lg font-semibold text-foreground">
                  {title}
                </h2>
                {description && (
                  <p id={descId} className="mt-1 text-sm text-muted-foreground">
                    {description}
                  </p>
                )}
              </div>
              <Button
                type="button"
                variant="ghost"
                size="icon-sm"
                aria-label="Đóng hộp thoại"
                disabled={isBusy}
                onClick={onClose}
              >
                <X className="size-4" aria-hidden="true" />
              </Button>
            </div>
            {children}
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  )
}
