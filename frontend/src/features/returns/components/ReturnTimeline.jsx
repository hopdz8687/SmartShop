import {
  AlertTriangle,
  Banknote,
  Check,
  CheckCircle2,
  ClipboardCheck,
  Clock,
  PackageCheck,
  Truck,
  XCircle,
} from 'lucide-react'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

const MAIN_STEPS = [
  { key: 'REQUESTED', label: 'Gửi yêu cầu', icon: Clock, timeField: 'createdAt' },
  { key: 'APPROVED', label: 'Đã duyệt', icon: ClipboardCheck, timeField: 'reviewedAt' },
  { key: 'RETURN_SHIPPED', label: 'Gửi hàng hoàn', icon: Truck, timeField: 'returnShippedAt' },
  { key: 'RETURN_RECEIVED', label: 'Nhận hàng hoàn', icon: PackageCheck, timeField: 'receivedAt' },
  { key: 'REFUNDED', label: 'Đã hoàn tiền', icon: Banknote, timeField: 'refundedAt' },
]

export function ReturnTimeline({ returnRequest }) {
  if (!returnRequest) return null

  const { status } = returnRequest

  if (status === 'CANCELLED') {
    return (
      <div className="flex items-start gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4 text-slate-800">
        <span className="flex size-9 shrink-0 items-center justify-center rounded-full bg-slate-200 text-slate-700">
          <XCircle className="size-4" aria-hidden="true" />
        </span>
        <div className="text-xs">
          <p className="text-sm font-semibold">Yêu cầu trả hàng đã bị hủy</p>
          <p className="mt-0.5 text-slate-600">
            Tạo lúc: {formatDateTime(returnRequest.createdAt)} • Cập nhật:{' '}
            {formatDateTime(returnRequest.updatedAt)}
          </p>
        </div>
      </div>
    )
  }

  if (status === 'REJECTED' || status === 'DISPUTED') {
    const isDisputed = status === 'DISPUTED'
    return (
      <div
        className={`flex items-start gap-3 rounded-xl border p-4 ${
          isDisputed
            ? 'border-orange-200 bg-orange-50/80 text-orange-900'
            : 'border-red-200 bg-red-50/80 text-red-900'
        }`}
      >
        <span
          className={`flex size-9 shrink-0 items-center justify-center rounded-full ${
            isDisputed ? 'bg-orange-100 text-orange-600' : 'bg-red-100 text-red-600'
          }`}
        >
          {isDisputed ? (
            <AlertTriangle className="size-4" aria-hidden="true" />
          ) : (
            <XCircle className="size-4" aria-hidden="true" />
          )}
        </span>
        <div className="space-y-1 text-xs">
          <p className="text-sm font-semibold">
            {isDisputed ? 'Đang khiếu nại lên Admin' : 'Yêu cầu trả hàng bị từ chối'}
          </p>
          <p className="opacity-90">
            Gửi yêu cầu: {formatDateTime(returnRequest.createdAt)}
            {returnRequest.rejectedAt
              ? ` • Từ chối: ${formatDateTime(returnRequest.rejectedAt)}`
              : ''}
            {returnRequest.disputedAt
              ? ` • Khiếu nại: ${formatDateTime(returnRequest.disputedAt)}`
              : ''}
          </p>
        </div>
      </div>
    )
  }

  const currentIndex = MAIN_STEPS.findIndex((s) => s.key === status)

  return (
    <div className="rounded-xl border border-border/70 bg-muted/15 px-3.5 py-4 sm:px-4">
      <ol className="hidden md:grid md:grid-cols-5 md:gap-2" aria-label="Tiến trình đổi trả hoàn tiền">
        {MAIN_STEPS.map((step, index) => {
          const Icon = step.icon
          const isCompleted =
            currentIndex > index || (status === 'REFUNDED' && index === currentIndex)
          const isCurrent = currentIndex === index
          const isReached = currentIndex >= index
          const timestamp = returnRequest[step.timeField]

          const circleClass = isCurrent
            ? 'border-primary bg-primary text-primary-foreground ring-4 ring-primary/15'
            : isCompleted
              ? 'border-emerald-600 bg-emerald-600 text-white'
              : 'border-border bg-background text-muted-foreground'

          const leftLine =
            index === 0 ? 'invisible' : currentIndex >= index ? 'bg-emerald-500' : 'bg-border'
          const rightLine =
            index === MAIN_STEPS.length - 1
              ? 'invisible'
              : currentIndex > index
                ? 'bg-emerald-500'
                : 'bg-border'

          return (
            <li key={step.key} className="flex flex-col items-center text-center">
              <div className="flex w-full items-center">
                <div className={`h-0.5 flex-1 ${leftLine}`} aria-hidden="true" />
                <div
                  className={`flex size-9 shrink-0 items-center justify-center rounded-full border-2 ${circleClass}`}
                >
                  {isCompleted && !isCurrent ? (
                    <Check className="size-4" aria-hidden="true" />
                  ) : status === 'REFUNDED' && isCurrent ? (
                    <CheckCircle2 className="size-4" aria-hidden="true" />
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
              {timestamp ? (
                <span className="mt-0.5 text-[11px] text-muted-foreground tabular-nums">
                  {formatDateTime(timestamp)}
                </span>
              ) : null}
            </li>
          )
        })}
      </ol>

      <ol className="space-y-3 md:hidden" aria-label="Tiến trình đổi trả hoàn tiền">
        {MAIN_STEPS.map((step, index) => {
          const Icon = step.icon
          const isLast = index === MAIN_STEPS.length - 1
          const isCompleted =
            currentIndex > index || (status === 'REFUNDED' && index === currentIndex)
          const isCurrent = currentIndex === index
          const isReached = currentIndex >= index
          const timestamp = returnRequest[step.timeField]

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
                  {isCompleted && !isCurrent ? (
                    <Check className="size-3.5" aria-hidden="true" />
                  ) : (
                    <Icon className="size-3.5" aria-hidden="true" />
                  )}
                </div>
                {!isLast && <div className={`mt-1 h-5 w-0.5 ${lineClass}`} aria-hidden="true" />}
              </div>
              <div className="pt-0.5">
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
                {timestamp ? (
                  <p className="text-[11px] text-muted-foreground tabular-nums">
                    {formatDateTime(timestamp)}
                  </p>
                ) : null}
              </div>
            </li>
          )
        })}
      </ol>
    </div>
  )
}
