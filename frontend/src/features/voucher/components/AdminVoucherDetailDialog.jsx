import { useEffect, useRef } from 'react'
import { X, Loader2, Pencil, Power, ShieldCheck, Truck } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { SellerVoucherStatusBadge } from '@/features/voucher/components/SellerVoucherStatusBadge'
import { useAdminVoucherDetailQuery } from '@/features/voucher/hooks/useVouchers'
import {
  formatVoucherBenefit,
  formatVoucherDate,
  formatVoucherMinOrder,
} from '@/features/voucher/utils/voucherFormatters'

const FOCUSABLE_SELECTOR =
  'a[href], button:not([disabled]), textarea:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])'

function ScopeBadge({ scopeType }) {
  if (scopeType === 'SHIPPING') {
    return (
      <span className="inline-flex items-center gap-1 rounded-full bg-sky-100 px-2.5 py-0.5 text-xs font-semibold text-sky-700">
        <Truck className="size-3.5" aria-hidden="true" />
        SHIPPING
      </span>
    )
  }
  return (
    <span className="inline-flex items-center gap-1 rounded-full bg-indigo-100 px-2.5 py-0.5 text-xs font-semibold text-indigo-700">
      <ShieldCheck className="size-3.5" aria-hidden="true" />
      PLATFORM
    </span>
  )
}

export function AdminVoucherDetailDialog({
  open,
  voucherId = null,
  fallbackVoucher = null,
  onClose,
  onEdit,
  onToggleStatus,
}) {
  const dialogRef = useRef(null)
  const previousFocusRef = useRef(null)

  const { data: detailData, isLoading, isError } = useAdminVoucherDetailQuery(voucherId, open)
  const voucher = detailData || fallbackVoucher

  useEffect(() => {
    if (!open) return undefined
    previousFocusRef.current = document.activeElement
    const dialogEl = dialogRef.current
    const focusTimer = window.setTimeout(() => {
      if (!dialogEl) return
      const firstBtn = dialogEl.querySelector(FOCUSABLE_SELECTOR)
      if (firstBtn) {
        firstBtn.focus()
      } else {
        dialogEl.focus()
      }
    }, 0)

    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        event.preventDefault()
        onClose?.()
        return
      }
      if (event.key === 'Tab' && dialogEl) {
        const focusables = Array.from(dialogEl.querySelectorAll(FOCUSABLE_SELECTOR))
        if (focusables.length === 0) return
        const first = focusables[0]
        const last = focusables[focusables.length - 1]
        if (event.shiftKey && document.activeElement === first) {
          event.preventDefault()
          last.focus()
        } else if (!event.shiftKey && document.activeElement === last) {
          event.preventDefault()
          first.focus()
        }
      }
    }

    document.addEventListener('keydown', handleKeyDown)
    return () => {
      window.clearTimeout(focusTimer)
      document.removeEventListener('keydown', handleKeyDown)
      if (previousFocusRef.current && typeof previousFocusRef.current.focus === 'function') {
        previousFocusRef.current.focus()
      }
    }
  }, [open, onClose])

  if (!open) return null

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-[2px]"
      role="presentation"
      onClick={(e) => {
        if (e.target === e.currentTarget) {
          onClose?.()
        }
      }}
    >
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="admin-voucher-detail-title"
        tabIndex={-1}
        className="flex max-h-[90vh] w-full max-w-xl flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-2xl outline-none"
      >
        <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4">
          <div className="flex items-center gap-2.5">
            <h2 id="admin-voucher-detail-title" className="text-lg font-semibold text-slate-900">
              Chi tiết Voucher
            </h2>
            {voucher ? <ScopeBadge scopeType={voucher.scopeType} /> : null}
          </div>
          <Button type="button" variant="ghost" size="icon" onClick={onClose} aria-label="Đóng hộp thoại">
            <X className="size-4" aria-hidden="true" />
          </Button>
        </div>

        <div className="flex-1 overflow-y-auto px-6 py-5">
          {isLoading && !voucher ? (
            <div className="flex items-center justify-center py-10 text-sm text-slate-500">
              <Loader2 className="mr-2 size-4 animate-spin" aria-hidden="true" />
              Đang tải chi tiết voucher...
            </div>
          ) : isError && !voucher ? (
            <div className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
              Không thể tải chi tiết voucher. Vui lòng thử lại.
            </div>
          ) : voucher ? (
            <div className="space-y-4">
              <div className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4">
                <div>
                  <div className="font-mono text-base font-bold tracking-wide text-slate-900">
                    {voucher.code}
                  </div>
                  <div className="mt-1 text-sm font-medium text-slate-700">{voucher.name}</div>
                </div>
                <SellerVoucherStatusBadge voucher={voucher} />
              </div>

              {voucher.scopeType === 'SHIPPING' ? (
                <div className="rounded-lg border border-sky-200 bg-sky-50 px-3.5 py-2.5 text-xs text-sky-800">
                  Lưu ý: Voucher SHIPPING có thể được tạo và quản lý tại đây, nhưng luồng Checkout hiện tại trên hệ thống vẫn chưa hỗ trợ áp dụng giảm phí vận chuyển.
                </div>
              ) : null}

              <dl className="grid grid-cols-1 gap-3 text-sm sm:grid-cols-2">
                <div className="rounded-lg border border-slate-100 p-3">
                  <dt className="text-xs font-medium text-slate-500">Ưu đãi</dt>
                  <dd className="mt-1 font-semibold text-slate-900">{formatVoucherBenefit(voucher)}</dd>
                </div>
                <div className="rounded-lg border border-slate-100 p-3">
                  <dt className="text-xs font-medium text-slate-500">Điều kiện đơn tối thiểu</dt>
                  <dd className="mt-1 font-medium text-slate-900">{formatVoucherMinOrder(voucher)}</dd>
                </div>
                <div className="rounded-lg border border-slate-100 p-3">
                  <dt className="text-xs font-medium text-slate-500">Lượt sử dụng</dt>
                  <dd className="mt-1 font-medium text-slate-900">
                    {voucher.usageLimit == null
                      ? `${voucher.usedCount ?? 0} / Không giới hạn (còn lại: Không giới hạn)`
                      : `${voucher.usedCount ?? 0} / ${voucher.usageLimit} lượt (còn ${
                          voucher.remainingUsage ??
                          Math.max(0, voucher.usageLimit - (voucher.usedCount ?? 0))
                        })`}
                  </dd>
                </div>
                <div className="rounded-lg border border-slate-100 p-3">
                  <dt className="text-xs font-medium text-slate-500">Giới hạn mỗi khách</dt>
                  <dd className="mt-1 font-medium text-slate-900">{voucher.usageLimitPerUser ?? 1} lượt</dd>
                </div>
                <div className="rounded-lg border border-slate-100 p-3">
                  <dt className="text-xs font-medium text-slate-500">Thời gian bắt đầu</dt>
                  <dd className="mt-1 text-slate-800">{formatVoucherDate(voucher.startAt)}</dd>
                </div>
                <div className="rounded-lg border border-slate-100 p-3">
                  <dt className="text-xs font-medium text-slate-500">Thời gian kết thúc</dt>
                  <dd className="mt-1 text-slate-800">{formatVoucherDate(voucher.endAt)}</dd>
                </div>
              </dl>

              {voucher.description ? (
                <div className="rounded-lg border border-slate-100 p-3 text-sm">
                  <div className="text-xs font-medium text-slate-500">Mô tả</div>
                  <p className="mt-1 whitespace-pre-line text-slate-700">{voucher.description}</p>
                </div>
              ) : null}
            </div>
          ) : null}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 px-6 py-4">
          <div className="flex items-center gap-2">
            {voucher ? (
              <>
                <Button type="button" variant="outline" onClick={() => onEdit?.(voucher)}>
                  <Pencil className="mr-1.5 size-4" aria-hidden="true" />
                  Chỉnh sửa
                </Button>
                <Button
                  type="button"
                  variant={voucher.status === 'ACTIVE' ? 'outline' : 'default'}
                  onClick={() => onToggleStatus?.(voucher)}
                >
                  <Power className="mr-1.5 size-4" aria-hidden="true" />
                  {voucher.status === 'ACTIVE' ? 'Tạm tắt' : 'Kích hoạt'}
                </Button>
              </>
            ) : null}
          </div>
          <Button type="button" variant="ghost" onClick={onClose}>
            Đóng
          </Button>
        </div>
      </div>
    </div>
  )
}
