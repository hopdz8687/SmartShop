import { Link } from 'react-router-dom'

const ORDER_TABS = [
  { key: 'ALL', label: 'Tất cả' },
  { key: 'PENDING', label: 'Chờ xác nhận' },
  { key: 'AWAITING_PICKUP', label: 'Chờ lấy hàng' },
  { key: 'SHIPPED', label: 'Đang giao' },
  { key: 'DELIVERED', label: 'Đã giao' },
  { key: 'CANCELLED', label: 'Đã hủy' },
]

export function OrderHistoryTabs({
  activeTab = 'ALL',
  statusCounts = null,
  onSelectOrderTab = null,
}) {
  const isReturnsActive = activeTab === 'RETURNS'

  return (
    <div className="rounded-xl border border-border/80 bg-card shadow-xs">
      <nav
        aria-label="Lọc đơn hàng theo trạng thái"
        className="flex flex-nowrap items-center overflow-x-auto px-2 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden"
      >
        {ORDER_TABS.map((tab) => {
          const isActive = activeTab === tab.key
          const count = statusCounts?.[tab.key]
          const tabClasses = `relative inline-flex shrink-0 cursor-pointer items-center gap-1.5 border-b-2 px-3.5 py-3 text-sm whitespace-nowrap transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring ${
            isActive
              ? 'border-primary font-semibold text-primary'
              : 'border-transparent font-medium text-muted-foreground hover:text-foreground'
          }`

          const tabContent = (
            <>
              <span>{tab.label}</span>
              {typeof count === 'number' && (
                <span
                  className={`inline-flex min-w-5 items-center justify-center rounded-full px-1.5 py-0.5 text-[11px] font-semibold tabular-nums ${
                    isActive
                      ? 'bg-primary/10 text-primary'
                      : 'bg-muted text-muted-foreground'
                  }`}
                >
                  {count}
                </span>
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

          const targetUrl = tab.key === 'ALL' ? '/orders' : `/orders?statusGroup=${tab.key}`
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
          to="/returns"
          aria-current={isReturnsActive ? 'page' : undefined}
          className={`relative inline-flex shrink-0 cursor-pointer items-center gap-1.5 border-b-2 px-3.5 py-3 text-sm whitespace-nowrap transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring ${
            isReturnsActive
              ? 'border-primary font-semibold text-primary'
              : 'border-transparent font-medium text-muted-foreground hover:text-foreground'
          }`}
        >
          <span>Trả hàng/Hoàn tiền</span>
        </Link>
      </nav>
    </div>
  )
}
