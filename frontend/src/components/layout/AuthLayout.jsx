import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowLeft, Play, ShoppingBag } from 'lucide-react'

const CURRENT_YEAR = new Date().getFullYear()

export function AuthLayout({
  activeTab = 'login',
  reelsPath = '/videos',
  title,
  subtitle,
  children,
}) {
  const headerRef = useRef(null)
  const [spotlight, setSpotlight] = useState({ x: 50, y: 35, visible: false })

  const handleMouseMove = (event) => {
    const rect = headerRef.current?.getBoundingClientRect()
    if (!rect) return
    setSpotlight({
      x: ((event.clientX - rect.left) / rect.width) * 100,
      y: ((event.clientY - rect.top) / rect.height) * 100,
      visible: true,
    })
  }

  return (
    <div className="min-h-dvh w-full overflow-x-hidden flex flex-col bg-white md:bg-[#F1F5F9] text-slate-900 selection:bg-blue-600/20">
      {/* TOP HORIZON — NỀN MIDNIGHT (#060B18) */}
      <header
        ref={headerRef}
        onMouseMove={handleMouseMove}
        onMouseLeave={() => setSpotlight((prev) => ({ ...prev, visible: false }))}
        className="relative overflow-hidden bg-[#060B18] text-white pt-5 pb-11 md:pt-6 md:pb-24 px-5 md:px-8"
      >
        <div className="auth-grid-bg absolute inset-0 opacity-70 pointer-events-none" />
        <div
          className="animate-auth-aurora absolute -top-24 -right-16 h-72 w-72 md:h-96 md:w-96 rounded-full bg-blue-500/40 blur-[100px] pointer-events-none"
          aria-hidden="true"
        />
        <div
          className="animate-auth-aurora-slow absolute -bottom-24 -left-16 h-64 w-64 rounded-full bg-cyan-400/30 blur-[90px] pointer-events-none"
          style={{ animationDelay: '-4s' }}
          aria-hidden="true"
        />
        <div
          className="pointer-events-none absolute inset-0 transition-opacity duration-300"
          style={{
            opacity: spotlight.visible ? 1 : 0,
            background: `radial-gradient(380px circle at ${spotlight.x}% ${spotlight.y}%, rgba(59,130,246,0.28), transparent 65%)`,
          }}
          aria-hidden="true"
        />

        {/* Thanh điều hướng trên cùng */}
        <div className="relative z-10 mx-auto flex max-w-5xl items-center justify-between gap-3">
          <Link to="/" className="group inline-flex items-center gap-2.5 active:scale-95 transition-transform">
            <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-blue-500 to-indigo-600 shadow-lg shadow-blue-600/30 ring-1 ring-white/15 transition-all duration-200 group-hover:-rotate-3 group-hover:scale-105 group-hover:shadow-blue-500/50">
              <ShoppingBag className="h-4.5 w-4.5 text-white" aria-hidden="true" />
            </span>
            <span className="text-lg font-bold tracking-tight text-white">
              SmartShop
            </span>
          </Link>

          <div className="flex items-center gap-3 md:gap-5">
            <Link
              to="/"
              className="group hidden md:inline-flex items-center gap-1.5 text-sm font-medium text-slate-300 transition-colors hover:text-white"
            >
              <ArrowLeft
                className="h-4 w-4 transition-transform duration-200 group-hover:-translate-x-1"
                aria-hidden="true"
              />
              <span>Về trang chủ</span>
            </Link>

            <Link
              to={reelsPath}
              className="group inline-flex items-center gap-1.5 rounded-full border border-white/15 bg-white/[0.08] px-3.5 py-1.5 text-xs font-medium text-slate-100 backdrop-blur-md transition-all duration-200 hover:-translate-y-0.5 hover:border-blue-400/40 hover:bg-white/[0.14] hover:shadow-[0_0_20px_rgba(59,130,246,0.35)] active:scale-95"
            >
              <Play
                className="h-3 w-3 fill-blue-400 text-blue-400 transition-transform duration-200 group-hover:scale-110"
                aria-hidden="true"
              />
              <span>Khám phá Video Reels</span>
            </Link>
          </div>
        </div>

        {/* Tiêu đề chính căn giữa trên Desktop, căn trái trên Mobile */}
        <div className="relative z-10 mx-auto mt-5 md:mt-7 max-w-2xl text-left md:text-center">
          <h1 className="text-[22px] sm:text-2xl md:text-[32px] font-bold tracking-tight leading-snug">
            <span className="animate-auth-text-shimmer bg-gradient-to-r from-blue-300 via-sky-100 to-indigo-300 bg-clip-text text-transparent">
              Mua sắm thông minh,
            </span>{' '}
            <span className="text-white">trải nghiệm tiện lợi.</span>
          </h1>
          <p className="mt-1.5 md:mt-2 text-xs md:text-sm text-slate-400">
            Trợ lý AI · Video Reels · Nhắn tin người bán · Quản lý đơn hàng
          </p>
        </div>
      </header>

      {/* MAIN CONTENT — MOBILE FULL SHEET / DESKTOP FLOATING CARD */}
      <main className="relative z-20 flex-1 flex flex-col items-center md:px-6 md:pb-8">
        <div className="w-full flex-1 md:flex-none md:max-w-[440px] -mt-6 md:-mt-16 bg-white rounded-t-[28px] md:rounded-3xl border-0 md:border md:border-slate-200/80 px-6 pt-6 pb-8 md:p-8 shadow-[0_-10px_30px_rgba(6,11,24,0.16)] md:shadow-[0_20px_50px_-12px_rgba(15,23,42,0.14)] md:transition-shadow md:duration-300 md:hover:shadow-[0_24px_60px_-12px_rgba(37,99,235,0.18)]">
          {/* Link về trang chủ riêng cho Mobile */}
          <div className="mb-4 md:hidden">
            <Link
              to="/"
              className="group inline-flex items-center gap-1.5 text-xs font-medium text-slate-500 transition-colors hover:text-slate-900"
            >
              <ArrowLeft
                className="h-3.5 w-3.5 transition-transform duration-200 group-hover:-translate-x-1"
                aria-hidden="true"
              />
              <span>Về trang chủ</span>
            </Link>
          </div>

          {/* Segmented Tab Switcher */}
          <div className="grid grid-cols-2 rounded-xl bg-slate-100 p-1">
            <Link
              to="/login"
              className={`flex items-center justify-center rounded-lg py-2 text-sm transition-all duration-200 active:scale-[0.98] ${
                activeTab === 'login'
                  ? 'bg-white font-semibold text-slate-900 shadow-xs'
                  : 'font-medium text-slate-500 hover:text-slate-900'
              }`}
            >
              Đăng nhập
            </Link>
            <Link
              to="/register"
              className={`flex items-center justify-center rounded-lg py-2 text-sm transition-all duration-200 active:scale-[0.98] ${
                activeTab === 'register'
                  ? 'bg-white font-semibold text-slate-900 shadow-xs'
                  : 'font-medium text-slate-500 hover:text-slate-900'
              }`}
            >
              Đăng ký
            </Link>
          </div>

          <div key={activeTab} className="animate-auth-fade-up">
            {(title || subtitle) ? (
              <div className="mt-6">
                {title ? (
                  <h2 className="text-2xl font-bold tracking-tight text-slate-900">
                    {title}
                  </h2>
                ) : null}
                {subtitle ? (
                  <p className="mt-1.5 text-sm text-slate-500">{subtitle}</p>
                ) : null}
              </div>
            ) : null}

            <div className="mt-5">{children}</div>
          </div>
        </div>

        {/* Footer tối giản dưới thẻ */}
        <footer className="mt-6 pb-6 md:pb-0 flex flex-wrap items-center justify-center gap-x-3 gap-y-1 text-xs text-slate-400">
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
          <Link to={reelsPath} className="transition-colors hover:text-slate-600">
            Video Reels
          </Link>
        </footer>
      </main>
    </div>
  )
}
