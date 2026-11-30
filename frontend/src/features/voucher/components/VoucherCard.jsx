import { Check, Clock, Store, Ticket } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import {
  checkVoucherMinOrderEligibility,
  formatVoucherBenefit,
  formatVoucherDate,
  formatVoucherMinOrder,
  formatVoucherShortBenefit,
} from '@/features/voucher/utils/voucherFormatters'

export function VoucherCard({
  voucher,
  eligibleBaseAmount = 0,
  isSelected = false,
  onSelect,
  onRemove,
  disabled = false,
}) {
  const { eligible, missingAmount } = checkVoucherMinOrderEligibility(
    voucher,
    eligibleBaseAmount,
  )
  const isStoreScope = voucher.scopeType === 'STORE'

  return (
    <div
      className={`group relative flex flex-col overflow-hidden rounded-xl border transition-all duration-200 sm:flex-row ${
        isSelected
          ? 'border-primary bg-primary/[0.04] ring-1 ring-primary/35 shadow-xs'
          : eligible
            ? 'border-border/80 bg-card hover:border-primary/45 hover:shadow-xs'
            : 'border-border/60 bg-muted/30 opacity-80'
      }`}
    >
      {/* Left Ticket Stub */}
      <div
        className={`relative flex shrink-0 flex-row items-center justify-between gap-2 px-4 py-3 sm:w-32 sm:flex-col sm:justify-center sm:border-r sm:border-dashed sm:text-center ${
          isSelected
            ? 'border-b border-dashed border-primary/30 bg-primary/10 text-primary sm:border-b-0'
            : isStoreScope
              ? 'border-b border-dashed border-sky-500/25 bg-sky-500/10 text-sky-700 dark:text-sky-300 sm:border-b-0'
              : 'border-b border-dashed border-primary/25 bg-primary/10 text-primary sm:border-b-0'
        }`}
      >
        <div className="flex items-center gap-2 sm:flex-col sm:gap-1">
          <span className="flex size-8 items-center justify-center rounded-lg bg-background/80 shadow-2xs">
            {isStoreScope ? (
              <Store className="size-4" aria-hidden="true" />
            ) : (
              <Ticket className="size-4" aria-hidden="true" />
            )}
          </span>
          <span className="text-[11px] font-semibold tracking-wide uppercase">
            {isStoreScope ? 'Shop' : 'SmartShop'}
          </span>
        </div>

        <span className="text-base font-extrabold tracking-tight tabular-nums sm:text-lg">
          {formatVoucherShortBenefit(voucher)}
        </span>
      </div>

      {/* Right Content */}
      <div className="flex min-w-0 flex-1 flex-col justify-between gap-3 p-3.5 sm:flex-row sm:items-center">
        <div className="min-w-0 space-y-1.5">
          <div className="flex flex-wrap items-center gap-2">
            <h3 className="truncate text-sm font-semibold text-foreground">
              {voucher.name}
            </h3>
            <span className="rounded-md border border-border bg-muted px-2 py-0.5 font-mono text-[11px] font-semibold text-foreground">
              {voucher.code}
            </span>
            {isSelected && (
              <span className="inline-flex items-center gap-1 rounded-full bg-primary px-2 py-0.5 text-[10px] font-semibold text-primary-foreground">
                <Check className="size-3" aria-hidden="true" />
                Đang chọn
              </span>
            )}
          </div>

          <p className="text-xs font-medium text-primary">
            {formatVoucherBenefit(voucher)}
          </p>

          <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-[11px] text-muted-foreground">
            <span>{formatVoucherMinOrder(voucher)}</span>
            <span className="inline-flex items-center gap-1 tabular-nums">
              <Clock className="size-3 shrink-0" aria-hidden="true" />
              HSD: {formatVoucherDate(voucher.endAt)}
            </span>
          </div>

          {!eligible && (
            <p className="text-[11px] font-medium text-amber-700 dark:text-amber-400">
              Mua thêm {formatCurrency(missingAmount)} để đạt điều kiện áp dụng
            </p>
          )}
        </div>

        <div className="flex shrink-0 items-center justify-end">
          {isSelected ? (
            <Button
              type="button"
              size="sm"
              variant="outline"
              disabled={disabled}
              onClick={() => onRemove?.(voucher)}
              className="min-h-[38px] cursor-pointer border-primary/40 text-primary hover:bg-primary/10"
            >
              Bỏ chọn
            </Button>
          ) : (
            <Button
              type="button"
              size="sm"
              disabled={disabled || !eligible}
              onClick={() => onSelect?.(voucher)}
              className="min-h-[38px] cursor-pointer"
            >
              {eligible ? 'Áp dụng' : 'Chưa đủ ĐK'}
            </Button>
          )}
        </div>
      </div>
    </div>
  )
}
