import {
  Check,
  CheckCircle2,
  ClipboardCheck,
  Clock,
  Package,
  Truck,
  XCircle,
} from 'lucide-react'

const SELLER_LIFECYCLE_STEPS = [
  { key: 'PENDING', label: 'Chờ xác nhận', icon: Clock },
  { key: 'CONFIRMED', label: 'Đã xác nhận', icon: ClipboardCheck },
  { key: 'PROCESSING', label: 'Chuẩn bị hàng', icon: Package },
  { key: 'SHIPPED', label: 'Đã gửi hàng', icon: Truck },
  { key: 'DELIVERED', label: 'Đã giao hàng', icon: CheckCircle2 },
]

export function OrderLifecycleTimeline({ status }) {
  if (status === 'CANCELLED') {
    return (
      <div className="flex items-center gap-3 rounded-xl border border-red-200 bg-red-50/70 px-4 py-3 text-red-800">
        <span className="flex size-8 shrink-0 items-center justify-center rounded-full bg-red-100 text-red-600">
          <XCircle className="size-4" aria-hidden="true" />
        </span>
        <div className="text-xs">
          <p className="font-semibold">Đơn hàng đã bị hủy</p>
          <p className="mt-0.5 text-red-700/90">
            Đơn hàng đã kết thúc và không thể tiếp tục xử lý hoặc giao hàng.
          </p>
        </div>
      </div>
    )
  }

  const currentIndex = SELLER_LIFECYCLE_STEPS.findIndex((s) => s.key === status)

  return (
    <div className="rounded-xl border border-border/70 bg-muted/15 px-3.5 py-4 sm:px-4">
      {/* Desktop horizontal */}
      <ol className="hidden md:grid md:grid-cols-5 md:gap-2" aria-label="Quy trình xử lý đơn hàng">
        {SELLER_LIFECYCLE_STEPS.map((step, index) => {
          const Icon = step.icon
          const isCompleted = currentIndex > index
          const isCurrent = currentIndex === index
          const isReached = currentIndex >= index

          const circleClass = isCurrent
            ? 'border-primary bg-primary text-primary-foreground ring-4 ring-primary/15'
            : isCompleted
              ? 'border-emerald-600 bg-emerald-600 text-white'
              : 'border-border bg-background text-muted-foreground'

          const leftLine =
            index === 0 ? 'invisible' : currentIndex >= index ? 'bg-emerald-500' : 'bg-border'
          const rightLine =
            index === SELLER_LIFECYCLE_STEPS.length - 1
              ? 'invisible'
              : currentIndex > index
                ? 'bg-emerald-500'
                : 'bg-border'

          return (
            <li key={step.key} className="flex flex-col items-center text-center">
              <div className="flex w-full items-center">
                <div className={`h-0.5 flex-1 ${leftLine}`} aria-hidden="true" />
                <div
                  className={`flex size-9 shrink-0 items-center justify-center rounded-full border-2 transition-colors ${circleClass}`}
                >
                  {isCompleted ? (
                    <Check className="size-4" aria-hidden="true" />
                  ) : (
                    <Icon className="size-4" aria-hidden="true" />
                  )}
                </div>
                <div className={`h-0.5 flex-1 ${rightLine}`} aria-hidden="true" />
              </div>
              <span
                className={`mt-2 text-xs leading-snug ${
                  isCurrent
                    ? 'font-semibold text-primary'
                    : isReached
                      ? 'font-medium text-foreground'
                      : 'text-muted-foreground'
                }`}
              >
                {step.label}
              </span>
            </li>
          )
        })}
      </ol>

      {/* Mobile vertical */}
      <ol className="space-y-3 md:hidden" aria-label="Quy trình xử lý đơn hàng">
        {SELLER_LIFECYCLE_STEPS.map((step, index) => {
          const Icon = step.icon
          const isLast = index === SELLER_LIFECYCLE_STEPS.length - 1
          const isCompleted = currentIndex > index
          const isCurrent = currentIndex === index
          const isReached = currentIndex >= index

          const circleClass = isCurrent
            ? 'border-primary bg-primary text-primary-foreground ring-4 ring-primary/15'
            : isCompleted
              ? 'border-emerald-600 bg-emerald-600 text-white'
              : 'border-border bg-background text-muted-foreground'

          const lineClass = currentIndex > index ? 'bg-emerald-500' : 'bg-border'

          return (
            <li key={step.key} className="flex gap-3">
              <div className="flex flex-col items-center">
                <div
                  className={`flex size-8 shrink-0 items-center justify-center rounded-full border-2 ${circleClass}`}
                >
                  {isCompleted ? (
                    <Check className="size-3.5" aria-hidden="true" />
                  ) : (
                    <Icon className="size-3.5" aria-hidden="true" />
                  )}
                </div>
                {!isLast && <div className={`mt-1 h-5 w-0.5 ${lineClass}`} aria-hidden="true" />}
              </div>
              <div className="pt-1">
                <p
                  className={`text-xs ${
                    isCurrent
                      ? 'font-semibold text-primary'
                      : isReached
                        ? 'font-medium text-foreground'
                        : 'text-muted-foreground'
                  }`}
                >
                  {step.label}
                </p>
              </div>
            </li>
          )
        })}
      </ol>
    </div>
  )
}
