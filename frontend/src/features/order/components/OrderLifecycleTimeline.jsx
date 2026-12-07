import {
  Check,
  CheckCircle2,
  ClipboardCheck,
  PackageCheck,
  Truck,
  XCircle,
} from 'lucide-react'

const SELLER_LIFECYCLE_STEPS = [
  { key: 'PENDING', label: 'Chờ xác nhận', icon: ClipboardCheck },
  { key: 'AWAITING_PICKUP', label: 'Chờ lấy hàng', icon: PackageCheck },
  { key: 'SHIPPED', label: 'Đang giao hàng', icon: Truck },
  { key: 'DELIVERED', label: 'Đã giao', icon: CheckCircle2 },
]

function resolveSellerLifecycleState(status) {
  switch (status) {
    case 'PENDING':
      return {
        stepIndex: 0,
        description: 'Đơn hàng đang chờ cửa hàng xác nhận.',
      }
    case 'CONFIRMED':
      return {
        stepIndex: 1,
        description:
          'Đơn hàng đã được xác nhận, sẵn sàng chuẩn bị hàng để bàn giao.',
      }
    case 'PROCESSING':
      return {
        stepIndex: 1,
        description:
          'Cửa hàng đang chuẩn bị hàng để bàn giao cho đơn vị vận chuyển.',
      }
    case 'PARTIALLY_SHIPPED':
      return {
        stepIndex: 2,
        description:
          'Một phần đơn hàng đang được giao hoặc đã giao; phần còn lại đang tiếp tục xử lý.',
      }
    case 'SHIPPED':
      return {
        stepIndex: 2,
        description:
          'Đơn hàng đã bàn giao cho đơn vị vận chuyển và đang giao đến khách hàng.',
      }
    case 'DELIVERED':
      return {
        stepIndex: 3,
        description: 'Đơn hàng đã được giao thành công đến khách hàng.',
      }
    default:
      return null
  }
}

export function OrderLifecycleTimeline({ status }) {
  if (status === 'CANCELLED') {
    return (
      <div className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50/80 px-4 py-3 text-red-800">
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

  const state = resolveSellerLifecycleState(status)
  if (!state) return null

  const currentIndex = state.stepIndex

  return (
    <div className="space-y-3 rounded-xl border border-border/70 bg-muted/15 px-3 py-4 sm:px-4">
      <ol
        className="grid grid-cols-4 gap-1 sm:gap-2"
        aria-label="Quy trình xử lý đơn hàng"
      >
        {SELLER_LIFECYCLE_STEPS.map((step, index) => {
          const Icon = step.icon
          const isDeliveredDone =
            status === 'DELIVERED' && index === currentIndex
          const isCompleted = index < currentIndex || isDeliveredDone
          const isCurrent = index === currentIndex && !isDeliveredDone
          const isReached = index <= currentIndex

          const circleClass = isCurrent
            ? 'border-blue-600 bg-blue-600 text-white ring-4 ring-blue-100 motion-reduce:transition-none'
            : isCompleted
              ? 'border-emerald-600 bg-emerald-600 text-white motion-reduce:transition-none'
              : 'border-slate-200 bg-white text-slate-400 motion-reduce:transition-none'

          const leftLine =
            index === 0
              ? 'invisible'
              : index <= currentIndex
                ? 'bg-emerald-500'
                : 'bg-slate-200'
          const rightLine =
            index === SELLER_LIFECYCLE_STEPS.length - 1
              ? 'invisible'
              : index < currentIndex
                ? 'bg-emerald-500'
                : 'bg-slate-200'

          return (
            <li
              key={step.key}
              className="flex min-w-0 flex-col items-center text-center"
              aria-current={isCurrent || isDeliveredDone ? 'step' : undefined}
            >
              <div className="flex w-full items-center">
                <div
                  className={`h-0.5 flex-1 transition-colors duration-300 motion-reduce:transition-none ${leftLine}`}
                  aria-hidden="true"
                />
                <div className="relative flex shrink-0 items-center justify-center">
                  {isCurrent && (
                    <span
                      className="absolute inset-0 rounded-full bg-blue-400/30 animate-ping motion-reduce:hidden"
                      aria-hidden="true"
                    />
                  )}
                  <div
                    className={`relative flex size-8 items-center justify-center rounded-full border-2 transition-colors duration-300 sm:size-10 ${circleClass}`}
                  >
                    {isCompleted && !isDeliveredDone ? (
                      <Check className="size-4 sm:size-4.5" aria-hidden="true" />
                    ) : (
                      <Icon className="size-4 sm:size-4.5" aria-hidden="true" />
                    )}
                  </div>
                </div>
                <div
                  className={`h-0.5 flex-1 transition-colors duration-300 motion-reduce:transition-none ${rightLine}`}
                  aria-hidden="true"
                />
              </div>

              <span
                className={`mt-2 px-0.5 text-[11px] leading-tight sm:text-xs ${
                  isCurrent
                    ? 'font-semibold text-blue-600'
                    : isDeliveredDone
                      ? 'font-semibold text-emerald-700'
                      : isReached
                        ? 'font-medium text-slate-800'
                        : 'text-slate-400'
                }`}
              >
                {step.label}
              </span>
            </li>
          )
        })}
      </ol>

      <div className="rounded-lg border border-slate-100 bg-white/80 px-3 py-2 text-center sm:text-left">
        <p className="text-xs font-medium text-slate-700">{state.description}</p>
      </div>
    </div>
  )
}
