import { Link } from 'react-router-dom'
import { ArrowLeft, Play, RotateCcw, ShoppingBag } from 'lucide-react'

const CURRENT_YEAR = new Date().getFullYear()

export function AuthLayout({ activeTab = 'login', title, subtitle, children }) {
  return (
    <div className="min-h-dvh w-full overflow-x-hidden bg-white text-slate-900 flex flex-col selection:bg-blue-600/20">
      {/* Unified Midnight Header (Mobile, Tablet, Laptop, Desktop) */}
      <header className="relative overflow-hidden bg-[#060B18] text-white px-5 pt-6 pb-11 sm:px-8 sm:pt-7 sm:pb-12 lg:px-10 lg:pt-8 lg:pb-14">
        <div className="auth-grid-bg absolute inset-0 opacity-60 pointer-events-none" />
        <div
          className="animate-auth-aurora absolute -top-16 -right-12 h-56 w-56 rounded-full bg-blue-600 blur-3xl pointer-events-none sm:h-72 sm:w-72"
          aria-hidden="true"
        />
        <div
          className="animate-auth-aurora absolute -bottom-20 -left-16 h-48 w-48 rounded-full bg-cyan-500/20 blur-3xl pointer-events-none"
          style={{ animationDelay: '-6s' }}
          aria-hidden="true"
        />

        <div className="relative z-10 mx-auto w-full max-w-[540px]">
          <div className="flex items-center justify-between gap-3">
            <Link to="/" className="group inline-flex items-center gap-2.5">
              <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-blue-500 to-indigo-600 shadow-lg shadow-blue-600/30 ring-1 ring-white/15 transition-transform duration-300 group-hover:scale-105">
                <ShoppingBag className="size-4.5 text-white" aria-hidden="true" />
              </span>
              <span className="text-lg font-bold tracking-tight sm:text-xl">
                SmartShop
              </span>
            </Link>

            <Link
              to="/videos"
              className="inline-flex items-center gap-1.5 rounded-full border border-white/15 bg-white/8 px-3 py-1.5 text-xs font-medium text-blue-100 transition-colors hover:border-blue-400/40 hover:bg-white/15 hover:text-white"
            >
              <Play className="size-3.5 fill-current text-blue-300" aria-hidden="true" />
              <span>Khám phá Video Reels</span>
            </Link>
          </div>

          <div className="mt-5 sm:mt-6">
            <h1 className="text-2xl font-bold tracking-tight leading-snug sm:text-[28px]">
              SmartShop –{' '}
              <span className="bg-gradient-to-r from-blue-300 via-sky-200 to-indigo-300 bg-clip-text text-transparent">
                Mua sắm thông minh,
              </span>{' '}
              trải nghiệm tiện lợi.
            </h1>
            <p className="mt-1.5 text-xs text-slate-400 sm:text-sm">
              Trợ lý AI · Video Reels · Nhắn tin người bán · Quản lý đơn hàng.
            </p>
          </div>
        </div>
      </header>

      {/* Unified White Rounded-Top Auth Container */}
      <main className="relative flex-1 flex flex-col bg-white -mt-6 rounded-t-[28px] px-5 pt-6 pb-8 sm:px-8 sm:pt-7 sm:pb-10 shadow-[0_-12px_32px_rgba(6,11,24,0.18)]">
        <div className="mx-auto flex w-full max-w-[540px] flex-1 flex-col justify-between">
          <div className="flex items-center justify-between text-sm">
            <Link
              to="/"
              className="inline-flex items-center gap-1.5 font-medium text-slate-500 transition-colors hover:text-slate-900"
            >
              <ArrowLeft className="h-4 w-4" aria-hidden="true" />
              <span>Về trang chủ</span>
            </Link>

            <span className="hidden sm:inline-flex items-center gap-1.5 text-xs font-medium text-slate-400">
              <RotateCcw className="h-3.5 w-3.5" aria-hidden="true" />
              Hỗ trợ mua sắm an toàn
            </span>
          </div>

          <div className="my-auto py-5 sm:py-6 animate-auth-fade-up">
            {/* Segmented Auth Switcher */}
            <div className="grid grid-cols-2 rounded-xl bg-slate-100 p-1">
              {activeTab === 'login' ? (
                <span className="flex items-center justify-center rounded-lg bg-white py-2 text-sm font-semibold text-slate-900 shadow-xs">
                  Đăng nhập
                </span>
              ) : (
                <Link
                  to="/login"
                  className="flex items-center justify-center rounded-lg py-2 text-sm font-medium text-slate-500 transition-colors hover:text-slate-900"
                >
                  Đăng nhập
                </Link>
              )}
              {activeTab === 'register' ? (
                <span className="flex items-center justify-center rounded-lg bg-white py-2 text-sm font-semibold text-slate-900 shadow-xs">
                  Đăng ký
                </span>
              ) : (
                <Link
                  to="/register"
                  className="flex items-center justify-center rounded-lg py-2 text-sm font-medium text-slate-500 transition-colors hover:text-slate-900"
                >
                  Đăng ký
                </Link>
              )}
            </div>

            <div className="mt-6">
              <h2 className="text-2xl font-bold tracking-tight text-slate-900">
                {title}
              </h2>
              {subtitle ? (
                <p className="mt-1.5 text-sm text-slate-500">{subtitle}</p>
              ) : null}
            </div>

            {children}
          </div>

          <footer className="flex flex-wrap items-center justify-center gap-3 pt-2 text-xs text-slate-400">
            <span>© {CURRENT_YEAR} SmartShop</span>
            <span>·</span>
            <Link to="/products" className="transition-colors hover:text-slate-600">
              Sản phẩm
            </Link>
            <span>·</span>
            <Link to="/feed" className="transition-colors hover:text-slate-600">
              Bảng tin
            </Link>
            <span>·</span>
            <Link to="/videos" className="transition-colors hover:text-slate-600">
              Video Reels
            </Link>
          </footer>
        </div>
      </main>
    </div>
  )
}
