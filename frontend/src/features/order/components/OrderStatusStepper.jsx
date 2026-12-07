import {
  Check,
  CheckCircle2,
  ClipboardCheck,
  PackageCheck,
  Truck,
  XCircle,
} from 'lucide-react'
import {
  Card,
  CardContent,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'

const STEPS = [
  { key: 'PENDING', label: 'Chờ xác nhận', icon: ClipboardCheck },
  { key: 'AWAITING_PICKUP', label: 'Chờ lấy hàng', icon: PackageCheck },
  { key: 'SHIPPED', label: 'Đang giao hàng', icon: Truck },
  { key: 'DELIVERED', label: 'Đã giao', icon: CheckCircle2 },
]

function resolveStepperState(orderStatus, sellerOrders = []) {
  if (!orderStatus) return null

  const activeChildren = sellerOrders.filter((so) => so.status !== 'CANCELLED')
  const cancelledCount = sellerOrders.length - activeChildren.length
  const hasMultipleStores = sellerOrders.length > 1

  if (orderStatus === 'CANCELLED') {
    return {
      isCancelled: true,
      stepIndex: -1,
      title: 'Đơn hàng đã được hủy',
      description:
        'Toàn bộ đơn hàng đã bị hủy. Bạn có thể xem chi tiết từng đơn cửa hàng bên dưới.',
      multiStoreNote: null,
    }
  }

  let stepIndex = null
  let description = ''

  switch (orderStatus) {
    case 'PENDING':
      stepIndex = 0
      description = 'Đơn hàng đang chờ cửa hàng xác nhận.'
      break
    case 'CONFIRMED':
    case 'PROCESSING':
      stepIndex = 1
      description =
        'Đơn hàng đã được xác nhận và đang được chuẩn bị để bàn giao vận chuyển.'
      break
    case 'PARTIALLY_SHIPPED':
      stepIndex = 2
      description =
        'Một phần đơn hàng đang được giao hoặc đã giao; các đơn cửa hàng còn lại đang được chuẩn bị.'
      break
    case 'SHIPPED': {
      stepIndex = 2
      const hasDeliveredChild = activeChildren.some((so) => so.status === 'DELIVERED')
      description = hasDeliveredChild
        ? 'Một số đơn cửa hàng đã giao thành công; các đơn còn lại đang trên đường giao đến bạn.'
        : 'Đơn hàng đang được đơn vị vận chuyển giao đến bạn.'
      break
    }
    case 'DELIVERED':
      stepIndex = 3
      description = 'Đơn hàng đã được giao thành công.'
      break
    default:
      return null
  }

  let multiStoreNote = null
  if (hasMultipleStores && activeChildren.length > 0) {
    const deliveredCount = activeChildren.filter((so) => so.status === 'DELIVERED').length
    const shippedCount = activeChildren.filter((so) => so.status === 'SHIPPED').length
    const preparingCount = activeChildren.filter(
      (so) => so.status === 'CONFIRMED' || so.status === 'PROCESSING',
    ).length
    const pendingCount = activeChildren.filter((so) => so.status === 'PENDING').length

    const parts = []
    if (deliveredCount > 0) parts.push(`${deliveredCount} đã giao`)
    if (shippedCount > 0) parts.push(`${shippedCount} đang giao`)
    if (preparingCount > 0) parts.push(`${preparingCount} chờ lấy hàng`)
    if (pendingCount > 0) parts.push(`${pendingCount} chờ xác nhận`)
    if (cancelledCount > 0) parts.push(`${cancelledCount} đã hủy`)

    if (parts.length > 0) {
      multiStoreNote = `Tổng hợp từ ${sellerOrders.length} đơn cửa hàng: ${parts.join(' · ')}.`
    }
  }

  return {
    isCancelled: false,
    stepIndex,
    description,
    multiStoreNote,
  }
}

export function OrderStatusStepper({ orderStatus, sellerOrders = [] }) {
  const state = resolveStepperState(orderStatus, sellerOrders)
  if (!state) return null

  return (
    <Card className="border-border/80 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <CardTitle className="text-base font-semibold text-foreground">
          Trạng thái đơn hàng
        </CardTitle>
      </CardHeader>

      <CardContent className="pt-5">
        {state.isCancelled ? (
          <div className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50/80 p-4 text-red-800">
            <span className="flex size-9 shrink-0 items-center justify-center rounded-full bg-red-100 text-red-600">
              <XCircle className="size-5" aria-hidden="true" />
            </span>
            <div className="min-w-0 space-y-0.5">
              <p className="text-sm font-semibold">{state.title}</p>
              <p className="text-xs text-red-700/90">{state.description}</p>
            </div>
          </div>
        ) : (
          <div className="space-y-4">
            <ol
              className="grid grid-cols-4 gap-1 sm:gap-2"
              aria-label="Tiến trình trạng thái đơn hàng"
            >
              {STEPS.map((step, index) => {
                const Icon = step.icon
                const isDeliveredDone =
                  orderStatus === 'DELIVERED' && index === state.stepIndex
                const isCompleted = index < state.stepIndex || isDeliveredDone
                const isCurrent = index === state.stepIndex && !isDeliveredDone
                const isReached = index <= state.stepIndex

                const circleClass = isCurrent
                  ? 'border-blue-600 bg-blue-600 text-white ring-4 ring-blue-100 motion-reduce:transition-none'
                  : isCompleted
                    ? 'border-emerald-600 bg-emerald-600 text-white motion-reduce:transition-none'
                    : 'border-slate-200 bg-white text-slate-400 motion-reduce:transition-none'

                const leftLine =
                  index === 0
                    ? 'invisible'
                    : index <= state.stepIndex
                      ? 'bg-emerald-500'
                      : 'bg-slate-200'
                const rightLine =
                  index === STEPS.length - 1
                    ? 'invisible'
                    : index < state.stepIndex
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

            <div className="rounded-lg border border-slate-100 bg-slate-50/80 px-3.5 py-2.5 text-center sm:text-left">
              <p className="text-xs font-medium text-slate-700 sm:text-sm">
                {state.description}
              </p>
              {state.multiStoreNote ? (
                <p className="mt-1 text-xs text-slate-500">{state.multiStoreNote}</p>
              ) : null}
            </div>
          </div>
        )}
      </CardContent>
    </Card>
  )
}
