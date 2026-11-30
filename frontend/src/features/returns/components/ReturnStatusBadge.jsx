const RETURN_STATUS_MAP = {
  REQUESTED: {
    label: 'Chờ duyệt',
    className: 'border-amber-200 bg-amber-50 text-amber-700',
  },
  APPROVED: {
    label: 'Đã duyệt hoàn',
    className: 'border-blue-200 bg-blue-50 text-blue-700',
  },
  REJECTED: {
    label: 'Đã từ chối',
    className: 'border-red-200 bg-red-50 text-red-700',
  },
  DISPUTED: {
    label: 'Đang khiếu nại',
    className: 'border-orange-200 bg-orange-50 text-orange-700',
  },
  RETURN_SHIPPED: {
    label: 'Đang gửi hàng hoàn',
    className: 'border-purple-200 bg-purple-50 text-purple-700',
  },
  RETURN_RECEIVED: {
    label: 'Đã nhận hàng hoàn',
    className: 'border-indigo-200 bg-indigo-50 text-indigo-700',
  },
  REFUNDED: {
    label: 'Đã hoàn tiền',
    className: 'border-emerald-200 bg-emerald-50 text-emerald-700',
  },
  CANCELLED: {
    label: 'Đã hủy yêu cầu',
    className: 'border-slate-200 bg-slate-100 text-slate-600',
  },
}

export function ReturnStatusBadge({ status }) {
  const meta = RETURN_STATUS_MAP[status] || {
    label: status || 'Không rõ',
    className: 'border-border bg-secondary text-secondary-foreground',
  }

  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold ${meta.className}`}
    >
      {meta.label}
    </span>
  )
}
