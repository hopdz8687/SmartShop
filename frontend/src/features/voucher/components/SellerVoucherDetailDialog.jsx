import { useEffect, useRef } from 'react'
import { AnimatePresence, motion, useReducedMotion } from 'framer-motion'
import { AlertCircle, Edit3, Power, Ticket, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'
import { SellerVoucherStatusBadge } from '@/features/voucher/components/SellerVoucherStatusBadge'
import { useSellerVoucherDetailQuery } from '@/features/voucher/hooks/useVouchers'
import { formatVoucherBenefit } from '@/features/voucher/utils/voucherFormatters'

export function SellerVoucherDetailDialog({
  open,
  voucherId = null,
  onClose,
  onEdit,
  onToggleStatus,
}) {
  const prefersReducedMotion = useReducedMotion()
  const dialogPanelRef = useRef(null)
  const detailQuery = useSellerVoucherDetailQuery(voucherId, open)
  const voucher = detailQuery.data

  useEffect(() => {
    if (!open) return
    const previousActive =
      document.activeElement instanceof HTMLElement ? document.activeElement : null
    const focusFrame = requestAnimationFrame(() => dialogPanelRef.current?.focus())

    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        event.preventDefault()
        onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => {
      cancelAnimationFrame(focusFrame)
      window.removeEventListener('keydown', handleKeyDown)
      if (previousActive && document.contains(previousActive)) {
        requestAnimationFrame(() => previousActive.focus())
      }
    }
  }, [open, onClose])

  return (
    <AnimatePresence>
      {open && (
        <div
          className="fixed inset-0 z-50 flex items-end justify-center p-0 sm:items-center sm:p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="seller-voucher-detail-title"
        >
          <motion.div
            initial={prefersReducedMotion ? false : { opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            onClick={onClose}
            className="fixed inset-0 bg-slate-950/50 backdrop-blur-[2px]"
            aria-hidden="true"
          />

          <motion.div
            ref={dialogPanelRef}
            tabIndex={-1}
            initial={prefersReducedMotion ? false : { opacity: 0, y: 16, scale: 0.98 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={prefersReducedMotion ? { opacity: 0 } : { opacity: 0, y: 12, scale: 0.98 }}
            transition={{ duration: 0.2, ease: 'easeOut' }}
            className="relative z-10 flex max-h-[88dvh] w-full max-w-xl flex-col overflow-hidden rounded-t-2xl border border-border bg-card shadow-xl outline-none sm:rounded-2xl"
          >
            <div className="flex items-start justify-between gap-3 border-b border-border/70 px-4 py-4 sm:px-6">
              <div className="flex items-center gap-2.5">
                <span className="flex size-9 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
                  <Ticket className="size-4" aria-hidden="true" />
                </span>
                <div>
                  <h2
                    id="seller-voucher-detail-title"
                    className="text-base font-bold text-foreground sm:text-lg"
                  >
                    Chi tiết Shop Voucher
                  </h2>
                  <p className="text-xs text-muted-foreground">
                    Thông tin cấu hình và lượt sử dụng thực tế
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={onClose}
                aria-label="Đóng chi tiết voucher"
                className="flex size-9 shrink-0 cursor-pointer items-center justify-center rounded-lg text-muted-foreground hover:bg-muted hover:text-foreground"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>

            <div className="flex-1 overflow-y-auto px-4 py-4 sm:px-6">
              {detailQuery.isLoading ? (
                <div className="space-y-3" aria-busy="true">
                  <Skeleton className="h-16 w-full rounded-xl" />
                  <Skeleton className="h-32 w-full rounded-xl" />
                </div>
              ) : detailQuery.isError ? (
                <Alert variant="destructive">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription>
                    {detailQuery.error?.message || 'Không thể tải chi tiết voucher.'}
                  </AlertDescription>
                </Alert>
              ) : voucher ? (
                <div className="space-y-4 text-sm">
                  <div className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-border/70 bg-muted/20 p-4">
                    <div className="space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="rounded-md border border-border bg-background px-2.5 py-0.5 font-mono text-xs font-bold text-foreground">
                          {voucher.code}
                        </span>
                        <SellerVoucherStatusBadge voucher={voucher} />
                      </div>
                      <h3 className="text-base font-bold text-foreground">{voucher.name}</h3>
                      {voucher.description && (
                        <p className="text-xs text-muted-foreground">{voucher.description}</p>
                      )}
                    </div>
                  </div>

                  <div className="grid gap-3 rounded-xl border border-border/70 p-4 sm:grid-cols-2">
                    <div>
                      <p className="text-xs text-muted-foreground">Mức giảm giá</p>
                      <p className="font-semibold text-primary">
                        {formatVoucherBenefit(voucher)}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Loại giảm giá</p>
                      <p className="font-medium text-foreground">
                        {voucher.discountType === 'PERCENTAGE'
                          ? 'Phần trăm (%)'
                          : 'Số tiền cố định (VND)'}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Đơn tối thiểu</p>
                      <p className="font-medium text-foreground tabular-nums">
                        {formatCurrency(voucher.minOrderAmount)}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Giảm tối đa</p>
                      <p className="font-medium text-foreground tabular-nums">
                        {voucher.maxDiscountAmount != null
                          ? formatCurrency(voucher.maxDiscountAmount)
                          : 'Không áp dụng'}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Lượt đã dùng / Tổng giới hạn</p>
                      <p className="font-semibold text-foreground tabular-nums">
                        {voucher.usedCount ?? 0} /{' '}
                        {voucher.usageLimit != null ? voucher.usageLimit : 'Không giới hạn'}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Giới hạn mỗi khách hàng</p>
                      <p className="font-medium text-foreground tabular-nums">
                        {voucher.usageLimitPerUser} lượt
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Bắt đầu</p>
                      <p className="font-medium text-foreground tabular-nums">
                        {formatDateTime(voucher.startAt)}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Kết thúc</p>
                      <p className="font-medium text-foreground tabular-nums">
                        {formatDateTime(voucher.endAt)}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Ngày tạo</p>
                      <p className="text-xs text-foreground tabular-nums">
                        {formatDateTime(voucher.createdAt)}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Cập nhật gần nhất</p>
                      <p className="text-xs text-foreground tabular-nums">
                        {formatDateTime(voucher.updatedAt)}
                      </p>
                    </div>
                  </div>
                </div>
              ) : null}
            </div>

            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/70 bg-card px-4 py-3 sm:px-6">
              {voucher ? (
                <div className="flex flex-wrap gap-2">
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => onEdit?.(voucher)}
                    className="cursor-pointer gap-1.5"
                  >
                    <Edit3 className="size-3.5" aria-hidden="true" />
                    Chỉnh sửa
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => onToggleStatus?.(voucher)}
                    className="cursor-pointer gap-1.5"
                  >
                    <Power className="size-3.5" aria-hidden="true" />
                    {voucher.status === 'ACTIVE' ? 'Tạm tắt' : 'Kích hoạt'}
                  </Button>
                </div>
              ) : (
                <span />
              )}

              <Button type="button" size="sm" onClick={onClose} className="cursor-pointer">
                Đóng
              </Button>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}
