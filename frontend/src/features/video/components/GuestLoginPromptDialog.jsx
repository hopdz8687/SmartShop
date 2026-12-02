import { useEffect } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { LogIn, Sparkles, X } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function GuestLoginPromptDialog({ open, actionLabel = 'tương tác với video', onClose }) {
  const navigate = useNavigate()
  const location = useLocation()

  useEffect(() => {
    if (!open) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [open, onClose])

  if (!open) return null

  const handleLogin = () => {
    onClose?.()
    navigate('/login', { state: { from: location } })
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="guest-login-title"
      className="fixed inset-0 z-50 flex items-center justify-center bg-foreground/65 p-4 backdrop-blur-xs"
      onClick={onClose}
    >
      <div
        className="relative w-full max-w-sm rounded-2xl border border-border bg-card p-6 text-card-foreground shadow-2xl"
        onClick={(e) => e.stopPropagation()}
      >
        <Button
          type="button"
          variant="ghost"
          size="icon"
          aria-label="Đóng thông báo đăng nhập"
          onClick={onClose}
          className="absolute top-3 right-3 size-9 rounded-full"
        >
          <X className="size-4" aria-hidden="true" />
        </Button>

        <div className="mb-4 flex size-11 items-center justify-center rounded-xl bg-primary/10 text-primary">
          <Sparkles className="size-5" aria-hidden="true" />
        </div>

        <h2 id="guest-login-title" className="text-lg font-bold tracking-tight">
          Đăng nhập để tiếp tục
        </h2>
        <p className="mt-1.5 text-sm leading-relaxed text-muted-foreground">
          Bạn cần đăng nhập tài khoản SmartShop để {actionLabel}.
        </p>

        <div className="mt-6 flex flex-col gap-2 sm:flex-row-reverse">
          <Button type="button" onClick={handleLogin} className="w-full cursor-pointer sm:w-auto">
            <LogIn className="size-4" aria-hidden="true" />
            Đăng nhập ngay
          </Button>
          <Button
            type="button"
            variant="outline"
            onClick={onClose}
            className="w-full cursor-pointer sm:w-auto"
          >
            Để sau
          </Button>
        </div>
      </div>
    </div>
  )
}
