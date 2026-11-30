import { useState } from 'react'

export function SellerVoucherStatusBadge({ voucher }) {
  const [nowMs] = useState(() => Date.now())
  if (!voucher) return null

  const startMs = voucher.startAt ? Date.parse(voucher.startAt) : NaN
  const isExhausted =
    voucher.usageLimit != null && Number(voucher.usedCount || 0) >= Number(voucher.usageLimit)
  const isNotStarted =
    voucher.status === 'ACTIVE' &&
    !voucher.expired &&
    !Number.isNaN(startMs) &&
    startMs > nowMs

  let label = 'Đang hoạt động'
  let className =
    'border-emerald-200 bg-emerald-50 text-emerald-700 dark:border-emerald-800/60 dark:bg-emerald-950/40 dark:text-emerald-300'

  if (voucher.status === 'INACTIVE') {
    label = 'Đã tắt'
    className =
      'border-slate-200 bg-slate-100 text-slate-700 dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300'
  } else if (voucher.expired) {
    label = 'Hết hạn'
    className =
      'border-red-200 bg-red-50 text-red-700 dark:border-red-800/60 dark:bg-red-950/40 dark:text-red-300'
  } else if (isExhausted) {
    label = 'Hết lượt'
    className =
      'border-amber-200 bg-amber-50 text-amber-800 dark:border-amber-800/60 dark:bg-amber-950/40 dark:text-amber-300'
  } else if (isNotStarted) {
    label = 'Chưa bắt đầu'
    className =
      'border-sky-200 bg-sky-50 text-sky-700 dark:border-sky-800/60 dark:bg-sky-950/40 dark:text-sky-300'
  }

  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${className}`}
    >
      {label}
    </span>
  )
}
