import { useEffect } from 'react'
import { NavLink } from 'react-router-dom'
import { AnimatePresence, motion } from 'framer-motion'
import { Loader2, LogIn, LogOut, ShoppingBag, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { formatUnreadBadgeCount } from '@/features/chat/utils/messageActions'

export function MobileNavDrawer({
  open,
  onClose,
  groups,
  isAuthenticated,
  user,
  onLogout,
  loggingOut,
  totalUnreadCount = 0,
}) {
  const unreadMessagesBadge = formatUnreadBadgeCount(totalUnreadCount)
  useEffect(() => {
    if (!open) return undefined

    const prevOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'

    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)

    return () => {
      document.body.style.overflow = prevOverflow
      window.removeEventListener('keydown', handleKeyDown)
    }
  }, [open, onClose])

  return (
    <AnimatePresence>
      {open && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Menu điều hướng SmartShop"
          className="fixed inset-0 z-50 flex lg:hidden"
        >
          {/* Backdrop */}
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.18 }}
            onClick={onClose}
            className="fixed inset-0 bg-slate-950/50 backdrop-blur-xs"
          />

          {/* Left Slide-in Drawer */}
          <motion.aside
            initial={{ x: '-100%' }}
            animate={{ x: 0 }}
            exit={{ x: '-100%' }}
            transition={{ duration: 0.22, ease: 'easeOut' }}
            className="relative z-10 flex h-full w-72 max-w-[85vw] flex-col bg-white text-foreground shadow-2xl"
          >
            {/* Drawer Header */}
            <div className="flex items-center justify-between border-b border-border px-4 py-3.5">
              <div className="flex items-center gap-2.5">
                {isAuthenticated && user?.avatarUrl ? (
                  <img
                    src={user.avatarUrl}
                    alt={user.fullName || 'Ảnh đại diện'}
                    className="size-9 shrink-0 rounded-full border border-border object-cover"
                  />
                ) : (
                  <span className="flex size-8 items-center justify-center rounded-lg bg-primary text-primary-foreground shadow-xs">
                    <ShoppingBag className="size-4" aria-hidden="true" />
                  </span>
                )}
                <div className="min-w-0">
                  <p className="text-base font-bold tracking-tight text-foreground">
                    SmartShop
                  </p>
                  {isAuthenticated && user?.fullName && (
                    <p className="truncate text-[11px] text-muted-foreground">
                      {user.fullName}
                    </p>
                  )}
                </div>
              </div>
              <Button
                type="button"
                variant="ghost"
                size="icon"
                aria-label="Đóng menu"
                onClick={onClose}
                className="size-10 cursor-pointer rounded-full"
              >
                <X className="size-5" aria-hidden="true" />
              </Button>
            </div>

            {/* Scrollable Navigation Groups */}
            <nav
              aria-label="Danh mục chức năng"
              className="flex-1 space-y-5 overflow-y-auto px-3 py-4"
            >
              {groups.map((group) => (
                <div key={group.id} className="space-y-1">
                  <p className="px-3 text-[11px] font-bold tracking-wider text-muted-foreground uppercase">
                    {group.label}
                  </p>
                  <div className="space-y-0.5">
                    {group.items.map((item) => {
                      const Icon = item.icon
                      const showUnreadBadge = item.to === '/messages' && Boolean(unreadMessagesBadge)
                      return (
                        <NavLink
                          key={item.to}
                          to={item.to}
                          end={item.end}
                          onClick={onClose}
                          className={({ isActive }) =>
                            `flex items-center gap-3 rounded-xl px-3 py-2.5 text-sm transition-colors ${
                              isActive
                                ? 'bg-secondary font-semibold text-primary'
                                : 'font-medium text-foreground/85 hover:bg-muted hover:text-foreground'
                            }`
                          }
                        >
                          <Icon className="size-4 shrink-0" aria-hidden="true" />
                          <span className="truncate">{item.label}</span>
                          {showUnreadBadge && (
                            <span
                              aria-label={`${totalUnreadCount} tin nhắn chưa đọc`}
                              className="ml-auto inline-flex min-w-[1.25rem] shrink-0 items-center justify-center rounded-full bg-primary px-1.5 py-0.5 text-[10px] font-bold leading-none text-primary-foreground tabular-nums"
                            >
                              {unreadMessagesBadge}
                            </span>
                          )}
                        </NavLink>
                      )
                    })}
                  </div>
                </div>
              ))}
            </nav>

            {/* Drawer Footer */}
            <div className="border-t border-border p-3">
              {isAuthenticated ? (
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => {
                    onClose?.()
                    onLogout?.()
                  }}
                  disabled={loggingOut}
                  className="w-full cursor-pointer justify-center"
                >
                  {loggingOut ? (
                    <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  ) : (
                    <LogOut className="size-4" aria-hidden="true" />
                  )}
                  Đăng xuất
                </Button>
              ) : (
                <div className="grid grid-cols-2 gap-2">
                  <Button asChild variant="outline" size="sm" className="cursor-pointer">
                    <NavLink to="/login" onClick={onClose}>
                      <LogIn className="size-4" aria-hidden="true" />
                      Đăng nhập
                    </NavLink>
                  </Button>
                  <Button asChild size="sm" className="cursor-pointer">
                    <NavLink to="/register" onClick={onClose}>
                      Đăng ký
                    </NavLink>
                  </Button>
                </div>
              )}
            </div>
          </motion.aside>
        </div>
      )}
    </AnimatePresence>
  )
}
