import {
  AlertTriangle,
  Ban,
  CheckCircle2,
  Clock,
  RefreshCw,
  Scale,
  XCircle,
} from 'lucide-react'
import {
  RECONCILIATION_OUTCOME_META,
  TRANSACTION_STATUS_META,
} from '@/features/payment/utils/reconciliationFormatters'

const STATUS_ICONS = {
  RECONCILIATION_REQUIRED: AlertTriangle,
  RECONCILED: CheckCircle2,
  SUCCEEDED: CheckCircle2,
  PENDING: Clock,
  FAILED: XCircle,
  EXPIRED: Clock,
  CANCELLED: Ban,
}

export function TransactionStatusBadge({ status }) {
  const meta = TRANSACTION_STATUS_META[status] || {
    label: status || 'Không rõ',
    className: 'border-slate-200 bg-slate-100 text-slate-700',
  }
  const Icon = STATUS_ICONS[status] || Scale

  return (
    <span
      className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${meta.className}`}
    >
      <Icon className="size-3.5 shrink-0" aria-hidden="true" />
      <span>{meta.label}</span>
    </span>
  )
}

export function ReconciliationOutcomeBadge({ outcome }) {
  const meta = RECONCILIATION_OUTCOME_META[outcome] || {
    label: outcome || 'Không rõ',
    className: 'border-slate-200 bg-slate-50 text-slate-600',
  }
  const Icon = outcome === 'REFUNDED_TO_CUSTOMER' ? RefreshCw : Scale

  return (
    <span
      className={`inline-flex items-center gap-1.5 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-medium ${meta.className}`}
    >
      <Icon className="size-3 shrink-0" aria-hidden="true" />
      <span>{meta.label}</span>
    </span>
  )
}
