import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom'
import { AnimatePresence, motion } from 'framer-motion'
import {
  ChevronDown,
  Loader2,
  LogIn,
  LogOut,
  Menu,
  ShoppingBag,
  ShoppingCart,
  User as UserIcon,
} from 'lucide-react'
import { Button } from '@/components/ui/button'
import { MobileNavDrawer } from '@/components/layout/MobileNavDrawer'
import {
  buildDesktopMoreGroups,
  buildDesktopPrimaryItems,
  buildNavigationGroups,
} from '@/components/layout/navigationConfig'
import { useCartQuery } from '@/features/cart/hooks/useCart'
import { useTotalUnreadCountQuery } from '@/features/chat/hooks/useChat'
import { formatUnreadBadgeCount } from '@/features/chat/utils/messageActions'
import { useAuth } from '@/hooks/useAuth'

function desktopNavLinkClass({ isActive }) {
  return isActive
    ? 'inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-lg bg-secondary px-3 py-1.5 text-sm font-semibold text-primary transition-colors'
    : 'inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-lg px-3 py-1.5 text-sm font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground'
}

export function AppShell({ children, fullViewport = false, hideMobileHeader = false, bleedMobile = false }) {
  const navigate = useNavigate()
  const location = useLocation()
  const { user, isAuthenticated, logout } = useAuth()
  const cartQuery = useCartQuery()

  const [loggingOut, setLoggingOut] = useState(false)
  const [drawerOpen, setDrawerOpen] = useState(false)
  const [moreMenuOpen, setMoreMenuOpen] = useState(false)
  const [headerVisible, setHeaderVisible] = useState(true)

  const moreMenuRef = useRef(null)
  const lastScrollYRef = useRef(0)

  const totalCartItems = cartQuery.data?.totalItems ?? 0
  const roles = user?.roles || []
  const isCustomer = roles.includes('CUSTOMER')
  const isSeller = roles.includes('SELLER')
  const isAdmin = roles.includes('ADMIN')
  const canAccessChat = isAuthenticated && (isCustomer || isSeller || isAdmin)

  const totalUnreadQuery = useTotalUnreadCountQuery({ enabled: canAccessChat })
  const totalUnreadCount = canAccessChat
    ? (totalUnreadQuery.data?.data?.totalUnreadCount ?? 0)
    : 0
  const unreadMessagesBadge = formatUnreadBadgeCount(totalUnreadCount)

  const navGroups = useMemo(
    () => buildNavigationGroups({ isAuthenticated, isCustomer, isSeller, isAdmin }),
    [isAuthenticated, isCustomer, isSeller, isAdmin],
  )

  const desktopPrimaryItems = useMemo(
    () => buildDesktopPrimaryItems({ isCustomer, isSeller, isAdmin }),
    [isCustomer, isSeller, isAdmin],
  )

  const desktopMoreGroups = useMemo(
    () => buildDesktopMoreGroups({ isAuthenticated, isCustomer, isSeller, isAdmin }),
    [isAuthenticated, isCustomer, isSeller, isAdmin],
  )

  // Close desktop dropdown on outside click or Escape
  useEffect(() => {
    if (!moreMenuOpen) return undefined
    const handleClickOutside = (event) => {
      if (moreMenuRef.current && !moreMenuRef.current.contains(event.target)) {
        setMoreMenuOpen(false)
      }
    }
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setMoreMenuOpen(false)
      }
    }
    document.addEventListener('mousedown', handleClickOutside)
    window.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('mousedown', handleClickOutside)
      window.removeEventListener('keydown', handleKeyDown)
    }
  }, [moreMenuOpen])

  // Smart scroll: hide compact header on scroll down, reveal on scroll up
  useEffect(() => {
    const handleScroll = () => {
      if (drawerOpen || moreMenuOpen) {
        setHeaderVisible(true)
        return
      }
      const currentY = window.scrollY || 0
      const lastY = lastScrollYRef.current

      if (currentY <= 24) {
        setHeaderVisible(true)
      } else if (currentY > lastY + 8 && currentY > 72) {
        setHeaderVisible(false)
      } else if (currentY < lastY - 4) {
        setHeaderVisible(true)
      }
      lastScrollYRef.current = currentY
    }

    window.addEventListener('scroll', handleScroll, { passive: true })
    return () => window.removeEventListener('scroll', handleScroll)
  }, [drawerOpen, moreMenuOpen])

  const handleLogout = async () => {
    setLoggingOut(true)
    await logout()
    navigate('/login', { replace: true })
  }

  return (
    <div
      className={
        fullViewport
          ? 'flex h-dvh flex-col overflow-hidden bg-background text-foreground'
          : 'min-h-screen bg-background text-foreground'
      }
    >
      <header
        className={`sticky top-0 z-30 border-b border-border bg-card/95 backdrop-blur transition-transform duration-200 ${
          hideMobileHeader ? 'hidden md:block ' : ''
        }${headerVisible ? 'translate-y-0' : '-translate-y-full'}`}
      >
        <div className="mx-auto flex h-14 max-w-6xl items-center justify-between gap-3 px-3 sm:px-6">
          {/* Left: Hamburger (mobile/tablet) + Brand Logo */}
          <div className="flex items-center gap-2">
            <Button
              type="button"
              variant="ghost"
              size="icon"
              aria-label={
                unreadMessagesBadge
                  ? `Mở menu điều hướng (${totalUnreadCount} tin nhắn chưa đọc)`
                  : 'Mở menu điều hướng'
              }
              aria-expanded={drawerOpen}
              onClick={() => setDrawerOpen(true)}
              className="relative size-10 cursor-pointer rounded-lg lg:hidden"
            >
              <Menu className="size-5" aria-hidden="true" />
              {unreadMessagesBadge && (
                <span className="absolute top-1 right-1 inline-flex min-w-[1.1rem] items-center justify-center rounded-full bg-primary px-1 py-0.2 text-[9px] font-bold leading-tight text-primary-foreground tabular-nums">
                  {unreadMessagesBadge}
                </span>
              )}
            </Button>

            <Link to="/products" className="flex items-center gap-2.5">
              <span className="flex size-8 items-center justify-center rounded-lg bg-primary text-primary-foreground shadow-xs">
                <ShoppingBag className="size-4" aria-hidden="true" />
              </span>
              <span className="text-base font-bold tracking-tight text-foreground sm:text-lg">
                SmartShop
              </span>
            </Link>
          </div>

          {/* Center: Single-row Desktop Navigation */}
          <nav
            aria-label="Điều hướng chính"
            className="hidden items-center gap-1 lg:flex"
          >
            {desktopPrimaryItems.map((item) => {
              const Icon = item.icon
              const showUnreadBadge = item.to === '/messages' && Boolean(unreadMessagesBadge)
              return (
                <NavLink
                  key={item.to}
                  to={item.to}
                  end={item.end}
                  className={desktopNavLinkClass}
                >
                  <Icon className="size-4" aria-hidden="true" />
                  <span>{item.label}</span>
                  {showUnreadBadge && (
                    <span
                      aria-label={`${totalUnreadCount} tin nhắn chưa đọc`}
                      className="inline-flex min-w-[1.25rem] items-center justify-center rounded-full bg-primary px-1.5 py-0.5 text-[10px] font-bold leading-none text-primary-foreground tabular-nums"
                    >
                      {unreadMessagesBadge}
                    </span>
                  )}
                </NavLink>
              )
            })}

            {desktopMoreGroups.length > 0 && (
              <div ref={moreMenuRef} className="relative">
                <button
                  type="button"
                  aria-expanded={moreMenuOpen}
                  aria-haspopup="menu"
                  onClick={() => setMoreMenuOpen((prev) => !prev)}
                  className={`inline-flex cursor-pointer items-center gap-1 whitespace-nowrap rounded-lg px-3 py-1.5 text-sm font-medium transition-colors ${
                    moreMenuOpen
                      ? 'bg-secondary font-semibold text-primary'
                      : 'text-muted-foreground hover:bg-muted hover:text-foreground'
                  }`}
                >
                  Chức năng
                  <ChevronDown
                    className={`size-3.5 transition-transform duration-150 ${
                      moreMenuOpen ? 'rotate-180' : ''
                    }`}
                    aria-hidden="true"
                  />
                </button>

                <AnimatePresence>
                  {moreMenuOpen && (
                    <motion.div
                      initial={{ opacity: 0, y: 6 }}
                      animate={{ opacity: 1, y: 0 }}
                      exit={{ opacity: 0, y: 6 }}
                      transition={{ duration: 0.14 }}
                      role="menu"
                      className="absolute top-full left-0 z-40 mt-2 max-h-[75vh] w-64 overflow-y-auto rounded-xl border border-border bg-card p-2 shadow-xl"
                    >
                      {desktopMoreGroups.map((group) => (
                        <div key={group.id} className="mb-2 last:mb-0">
                          <p className="px-2.5 py-1 text-[11px] font-bold tracking-wider text-muted-foreground uppercase">
                            {group.label}
                          </p>
                          <div className="space-y-0.5">
                            {group.items.map((item) => {
                              const Icon = item.icon
                              return (
                                <NavLink
                                  key={item.to}
                                  to={item.to}
                                  end={item.end}
                                  onClick={() => setMoreMenuOpen(false)}
                                  className={({ isActive }) =>
                                    `flex items-center gap-2.5 rounded-lg px-2.5 py-2 text-sm transition-colors ${
                                      isActive
                                        ? 'bg-secondary font-semibold text-primary'
                                        : 'font-medium text-foreground/85 hover:bg-muted hover:text-foreground'
                                    }`
                                  }
                                >
                                  <Icon className="size-4 shrink-0" aria-hidden="true" />
                                  <span className="truncate">{item.label}</span>
                                </NavLink>
                              )
                            })}
                          </div>
                        </div>
                      ))}
                    </motion.div>
                  )}
                </AnimatePresence>
              </div>
            )}
          </nav>

          {/* Right: Cart, Account & Auth actions */}
          <div className="flex items-center gap-2">
            {isAuthenticated ? (
              <>
                <NavLink
                  to="/account"
                  aria-label="Tài khoản"
                  className={({ isActive }) =>
                    `hidden h-8 items-center gap-1.5 rounded-lg border px-2.5 text-sm font-medium transition-colors sm:inline-flex ${
                      isActive
                        ? 'border-primary bg-secondary font-semibold text-primary'
                        : 'border-border bg-card text-foreground hover:bg-muted'
                    }`
                  }
                >
                  {user?.avatarUrl ? (
                    <img
                      src={user.avatarUrl}
                      alt={user.fullName || 'Tài khoản'}
                      className="size-5 rounded-full object-cover"
                    />
                  ) : (
                    <UserIcon className="size-4" aria-hidden="true" />
                  )}
                  <span className="hidden xl:inline">Tài khoản</span>
                </NavLink>

                <NavLink
                  to="/cart"
                  aria-label={`Giỏ hàng (${totalCartItems} sản phẩm)`}
                  className={({ isActive }) =>
                    `inline-flex h-8 items-center gap-1.5 rounded-lg border px-2.5 text-sm font-medium transition-colors sm:px-3 ${
                      isActive
                        ? 'border-primary bg-secondary font-semibold text-primary'
                        : 'border-border bg-card text-foreground hover:bg-muted'
                    }`
                  }
                >
                  <ShoppingCart className="size-4 text-primary" aria-hidden="true" />
                  <span className="hidden md:inline">Giỏ hàng</span>
                  <span className="inline-flex min-w-[1.35rem] items-center justify-center rounded-full bg-primary px-1.5 py-0.5 text-[11px] font-bold leading-none text-primary-foreground tabular-nums">
                    <AnimatePresence mode="popLayout" initial={false}>
                      <motion.span
                        key={totalCartItems}
                        initial={{ scale: 0.75, opacity: 0 }}
                        animate={{ scale: 1, opacity: 1 }}
                        exit={{ scale: 0.75, opacity: 0 }}
                        transition={{ duration: 0.18 }}
                      >
                        {totalCartItems}
                      </motion.span>
                    </AnimatePresence>
                  </span>
                </NavLink>

                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={handleLogout}
                  disabled={loggingOut}
                  aria-label="Đăng xuất"
                  className="hidden cursor-pointer sm:inline-flex"
                >
                  {loggingOut ? (
                    <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  ) : (
                    <LogOut className="size-4" aria-hidden="true" />
                  )}
                  <span className="hidden lg:inline">Đăng xuất</span>
                </Button>
              </>
            ) : (
              <>
                <Button asChild variant="outline" size="sm" className="cursor-pointer">
                  <NavLink to="/login" state={{ from: location }}>
                    <LogIn className="size-4" aria-hidden="true" />
                    Đăng nhập
                  </NavLink>
                </Button>
                <Button asChild size="sm" className="hidden cursor-pointer sm:inline-flex">
                  <NavLink to="/register">Đăng ký</NavLink>
                </Button>
              </>
            )}
          </div>
        </div>
      </header>

      <MobileNavDrawer
        key={location.pathname}
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        groups={navGroups}
        isAuthenticated={isAuthenticated}
        user={user}
        onLogout={handleLogout}
        loggingOut={loggingOut}
        totalUnreadCount={totalUnreadCount}
      />

      <main
        className={
          fullViewport
            ? 'flex min-h-0 flex-1 flex-col overflow-hidden'
            : bleedMobile
              ? 'w-full'
              : 'mx-auto max-w-6xl px-4 py-6 sm:px-6'
        }
      >
        {children}
      </main>
    </div>
  )
}
