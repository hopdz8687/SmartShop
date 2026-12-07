import {
  CheckCircle2,
  Clock,
  MapPin,
  Package,
  PackageCheck,
  RotateCcw,
  Truck,
  XCircle,
} from 'lucide-react'
import { ShipmentStatusBadge } from '@/features/order/components/OrderStatusBadge'
import { TrackingCodeBadge } from '@/features/order/components/TrackingCodeBadge'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

const NORMAL_TIMELINE_STEPS = [
  { key: 'PENDING', label: 'Chờ lấy hàng', icon: Clock },
  { key: 'PICKED_UP', label: 'Đã lấy hàng', icon: PackageCheck },
  { key: 'IN_TRANSIT', label: 'Đang vận chuyển', icon: Truck },
  { key: 'OUT_FOR_DELIVERY', label: 'Đang giao hàng', icon: MapPin },
  { key: 'DELIVERED', label: 'Giao hàng thành công', icon: CheckCircle2 },
]

const EXCEPTION_STATUS_META = {
  FAILED: {
    label: 'Giao hàng thất bại',
    description: 'Đơn hàng chưa thể giao thành công tới người nhận.',
    icon: XCircle,
    containerClass: 'border-red-200 bg-red-50/70 text-red-800',
    iconWrapClass: 'bg-red-100 text-red-600',
  },
  RETURNED: {
    label: 'Đã hoàn hàng',
    description: 'Đơn hàng đã được hoàn trả về cho cửa hàng.',
    icon: RotateCcw,
    containerClass: 'border-slate-200 bg-slate-50 text-slate-800',
    iconWrapClass: 'bg-slate-200/80 text-slate-700',
  },
}

export function CustomerShipmentTracking({ shipment, sellerOrder = null }) {
  if (sellerOrder?.status === 'CANCELLED' && !shipment) {
    const hasCancelReason = Boolean(sellerOrder.cancellationReason)
    const hasCancelTime = Boolean(sellerOrder.cancelledAt)

    return (
      <div className="py-3.5">
        <div className="flex flex-col gap-3 rounded-xl border border-red-200 bg-red-50/80 px-4 py-3.5 text-red-800 sm:flex-row sm:items-start sm:justify-between">
          <div className="flex items-start gap-2.5">
            <span className="flex size-8 shrink-0 items-center justify-center rounded-full bg-red-100 text-red-600">
              <XCircle className="size-4" aria-hidden="true" />
            </span>
            <div className="min-w-0 space-y-1">
              <p className="text-sm font-semibold text-red-800">
                Đơn hàng đã được hủy
              </p>
              <p className="text-xs text-red-700/90">
                Đơn hàng này đã kết thúc và không được bàn giao cho đơn vị vận chuyển
              </p>
              {(hasCancelReason || hasCancelTime) && (
                <div className="space-y-0.5 pt-1 text-xs text-red-800/90">
                  {hasCancelReason ? (
                    <p>Lý do hủy: {sellerOrder.cancellationReason}</p>
                  ) : null}
                  {hasCancelTime ? (
                    <p className="tabular-nums">
                      Thời điểm hủy: {formatDateTime(sellerOrder.cancelledAt)}
                    </p>
                  ) : null}
                </div>
              )}
            </div>
          </div>

          <span className="inline-flex w-fit shrink-0 items-center rounded-full border border-red-200 bg-white/80 px-2.5 py-0.5 text-xs font-semibold text-red-700">
            Đã hủy
          </span>
        </div>
      </div>
    )
  }

  if (!shipment) {
    return (
      <div className="py-3.5">
        <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-dashed border-border bg-muted/25 px-4 py-3">
          <div className="flex items-center gap-2.5 text-sm text-muted-foreground">
            <span className="flex size-8 shrink-0 items-center justify-center rounded-full bg-muted text-muted-foreground">
              <Package className="size-4" aria-hidden="true" />
            </span>
            <span className="font-medium text-foreground/80">
              Chưa bàn giao cho đơn vị vận chuyển
            </span>
          </div>
          <span className="inline-flex items-center rounded-full border border-border bg-background px-2.5 py-0.5 text-xs font-medium text-muted-foreground">
            Chờ bàn giao
          </span>
        </div>
      </div>
    )
  }

  const status = shipment.shipmentStatus
  const exceptionMeta = EXCEPTION_STATUS_META[status] || null
  const currentStepIndex = NORMAL_TIMELINE_STEPS.findIndex((step) => step.key === status)

  const infoItems = [
    shipment.providerName
      ? {
          key: 'provider',
          label: 'Đơn vị vận chuyển',
          value: shipment.providerName,
          isMono: false,
        }
      : null,
    shipment.trackingCode
      ? {
          key: 'tracking',
          label: 'Mã vận đơn',
          value: shipment.trackingCode,
          isMono: true,
          copyable: true,
        }
      : null,
    shipment.shippedAt
      ? {
          key: 'shippedAt',
          label: 'Thời gian gửi hàng',
          value: formatDateTime(shipment.shippedAt),
          isMono: false,
        }
      : null,
    shipment.deliveredAt
      ? {
          key: 'deliveredAt',
          label: 'Thời gian giao hàng',
          value: formatDateTime(shipment.deliveredAt),
          isMono: false,
        }
      : null,
  ].filter(Boolean)

  return (
    <div className="space-y-4 py-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2 text-sm font-semibold text-foreground">
          <Truck className="size-4 text-primary" aria-hidden="true" />
          <span>Theo dõi vận chuyển</span>
        </div>
        <ShipmentStatusBadge status={status} />
      </div>

      {exceptionMeta ? (
        <div
          className={`flex items-start gap-3 rounded-xl border p-3.5 ${exceptionMeta.containerClass}`}
        >
          <span
            className={`flex size-9 shrink-0 items-center justify-center rounded-full ${exceptionMeta.iconWrapClass}`}
          >
            <exceptionMeta.icon className="size-4" aria-hidden="true" />
          </span>
          <div className="min-w-0">
            <p className="text-sm font-semibold">{exceptionMeta.label}</p>
            <p className="mt-0.5 text-xs opacity-90">{exceptionMeta.description}</p>
          </div>
        </div>
      ) : (
        <div className="rounded-xl border border-border/70 bg-muted/15 px-3.5 py-4 sm:px-4">
          {/* Desktop horizontal timeline */}
          <ol className="hidden md:grid md:grid-cols-5 md:gap-2" aria-label="Tiến trình vận chuyển">
            {NORMAL_TIMELINE_STEPS.map((step, index) => {
              const Icon = step.icon
              const isDeliveredDone = status === 'DELIVERED' && index === currentStepIndex
              const isCompleted = currentStepIndex > index || isDeliveredDone
              const isCurrent = currentStepIndex === index && !isDeliveredDone
              const isActiveOrDone = currentStepIndex >= index

              const circleClass = isCurrent
                ? 'border-blue-600 bg-blue-600 text-white ring-4 ring-blue-100 motion-reduce:transition-none'
                : isCompleted
                  ? 'border-emerald-600 bg-emerald-600 text-white motion-reduce:transition-none'
                  : 'border-slate-200 bg-white text-slate-400 motion-reduce:transition-none'

              const leftLineClass =
                index === 0 ? 'invisible' : currentStepIndex >= index ? 'bg-emerald-500' : 'bg-slate-200'
              const rightLineClass =
                index === NORMAL_TIMELINE_STEPS.length - 1
                  ? 'invisible'
                  : currentStepIndex > index
                    ? 'bg-emerald-500'
                    : 'bg-slate-200'

              return (
                <li key={step.key} className="flex flex-col items-center text-center">
                  <div className="flex w-full items-center">
                    <div
                      className={`h-0.5 flex-1 transition-colors duration-300 motion-reduce:transition-none ${leftLineClass}`}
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
                        className={`relative flex size-9 items-center justify-center rounded-full border-2 transition-colors duration-300 ${circleClass}`}
                      >
                        <Icon className="size-4" aria-hidden="true" />
                      </div>
                    </div>
                    <div
                      className={`h-0.5 flex-1 transition-colors duration-300 motion-reduce:transition-none ${rightLineClass}`}
                      aria-hidden="true"
                    />
                  </div>
                  <span
                    className={`mt-2 text-xs leading-snug ${
                      isCurrent
                        ? 'font-semibold text-blue-600'
                        : isDeliveredDone
                          ? 'font-semibold text-emerald-700'
                          : isActiveOrDone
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

          {/* Mobile vertical timeline */}
          <ol className="space-y-3 md:hidden" aria-label="Tiến trình vận chuyển">
            {NORMAL_TIMELINE_STEPS.map((step, index) => {
              const Icon = step.icon
              const isLast = index === NORMAL_TIMELINE_STEPS.length - 1
              const isDeliveredDone = status === 'DELIVERED' && index === currentStepIndex
              const isCompleted = currentStepIndex > index || isDeliveredDone
              const isCurrent = currentStepIndex === index && !isDeliveredDone
              const isActiveOrDone = currentStepIndex >= index

              const circleClass = isCurrent
                ? 'border-blue-600 bg-blue-600 text-white ring-4 ring-blue-100 motion-reduce:transition-none'
                : isCompleted
                  ? 'border-emerald-600 bg-emerald-600 text-white motion-reduce:transition-none'
                  : 'border-slate-200 bg-white text-slate-400 motion-reduce:transition-none'

              const verticalLineClass = currentStepIndex > index ? 'bg-emerald-500' : 'bg-slate-200'

              return (
                <li key={step.key} className="flex gap-3">
                  <div className="flex flex-col items-center">
                    <div className="relative flex shrink-0 items-center justify-center">
                      {isCurrent && (
                        <span
                          className="absolute inset-0 rounded-full bg-blue-400/30 animate-ping motion-reduce:hidden"
                          aria-hidden="true"
                        />
                      )}
                      <div
                        className={`relative flex size-8 items-center justify-center rounded-full border-2 transition-colors duration-300 ${circleClass}`}
                      >
                        <Icon className="size-3.5" aria-hidden="true" />
                      </div>
                    </div>
                    {!isLast && (
                      <div
                        className={`mt-1 h-5 w-0.5 transition-colors duration-300 motion-reduce:transition-none ${verticalLineClass}`}
                        aria-hidden="true"
                      />
                    )}
                  </div>
                  <div className="pt-1">
                    <p
                      className={`text-xs ${
                        isCurrent
                          ? 'font-semibold text-primary'
                          : isActiveOrDone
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
      )}

      {infoItems.length > 0 && (
        <dl className="grid gap-2.5 rounded-xl border border-border/70 bg-background p-3.5 text-xs sm:grid-cols-2">
          {infoItems.map((item) => (
            <div key={item.key} className="min-w-0 space-y-0.5">
              <dt className="text-muted-foreground">{item.label}</dt>
              <dd className="flex items-center gap-1.5 font-medium text-foreground">
                {item.copyable ? (
                  <TrackingCodeBadge trackingCode={item.value} />
                ) : (
                  <span className={item.isMono ? 'font-mono break-all' : 'break-words'}>
                    {item.value}
                  </span>
                )}
              </dd>
            </div>
          ))}
        </dl>
      )}
    </div>
  )
}
