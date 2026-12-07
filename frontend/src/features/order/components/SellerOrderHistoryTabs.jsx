import { Link } from 'react-router-dom'

const SELLER_ORDER_TABS = [
  { key: 'ALL', label: 'Tất cả' },
  { key: 'PENDING', label: 'Chờ xác nhận' },
  { key: 'AWAITING_PICKUP', label: 'Chờ lấy hàng' },
  { key: 'SHIPPED', label: 'Đang giao' },
  { key: 'DELIVERED', label: 'Đã giao' },
  { key: 'CANCELLED', label: 'Đã hủy' },
]

export function SellerOrderHistoryTabs({
  activeTab = 'ALL',
  statusCounts = null,
  returnCount = 0,
  onSelectOrderTab = null,
  embedded = false,
}) {
  const isReturnsActive = activeTab === 'RETURNS'

  const navContent = (
    <nav
      aria-label="Lọc trạng thái đơn hàng cửa hàng"
      className="flex flex-nowrap items-center overflow-x-auto px-2 md:px-4 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
    >
      {SELLER_ORDER_TABS.map((tab) => {
        const isActive = activeTab === tab.key
        const count = statusCounts?.[tab.key] ?? 0
        const tabClasses = `relative flex shrink-0 cursor-pointer items-center gap-1.5 px-3 py-3 text-xs font-medium whitespace-nowrap transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring sm:text-sm ${
          isActive
            ? 'font-semibold text-blue-600'
            : 'text-slate-600 hover:text-slate-900'
        }`

        const tabContent = (
          <>
            <span>{tab.label}</span>
            {count > 0 && (
              <span
                className={`rounded-full px-1.5 py-0.5 text-[11px] tabular-nums ${
                  isActive
                    ? 'bg-blue-50 font-semibold text-blue-600'
                    : 'bg-slate-100 text-slate-500'
                }`}
              >
                {count}
              </span>
            )}
            {isActive && (
              <span className="absolute inset-x-2 bottom-0 h-0.5 rounded-full bg-blue-600" />
            )}
          </>
        )

        if (onSelectOrderTab) {
          return (
            <button
              key={tab.key}
              type="button"
              onClick={() => onSelectOrderTab(tab.key)}
              aria-current={isActive ? 'page' : undefined}
              className={tabClasses}
            >
              {tabContent}
            </button>
          )
        }

        const targetUrl =
          tab.key === 'ALL' ? '/seller/orders' : `/seller/orders?statusGroup=${tab.key}`
        return (
          <Link
            key={tab.key}
            to={targetUrl}
            aria-current={isActive ? 'page' : undefined}
            className={tabClasses}
          >
            {tabContent}
          </Link>
        )
      })}

      <Link
        to="/seller/returns"
        aria-current={isReturnsActive ? 'page' : undefined}
        className={`relative flex shrink-0 cursor-pointer items-center gap-1.5 px-3 py-3 text-xs font-medium whitespace-nowrap transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring sm:text-sm ${
          isReturnsActive
            ? 'font-semibold text-blue-600'
            : 'text-slate-600 hover:text-slate-900'
        }`}
      >
        <span>Trả hàng/Hoàn tiền</span>
        {returnCount > 0 && (
          <span
            className={`rounded-full px-1.5 py-0.5 text-[11px] tabular-nums ${
              isReturnsActive
                ? 'bg-blue-50 font-semibold text-blue-600'
                : 'bg-slate-100 text-slate-500'
            }`}
          >
            {returnCount}
          </span>
        )}
        {isReturnsActive && (
          <span className="absolute inset-x-2 bottom-0 h-0.5 rounded-full bg-blue-600" />
        )}
      </Link>
    </nav>
  )

  if (embedded) {
    return navContent
  }

  return (
    <div className="rounded-xl border border-slate-200/80 bg-white shadow-xs">
      {navContent}
    </div>
  )
}
