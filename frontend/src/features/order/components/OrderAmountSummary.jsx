import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'

export function OrderAmountSummary({
  subtotal,
  shippingFee,
  discountAmount,
  totalAmount,
  totalLabel = 'Tổng đơn cửa hàng',
  compact = false,
}) {
  const discount = Number(discountAmount || 0)

  return (
    <div className={compact ? 'space-y-1.5 text-xs' : 'space-y-2 text-sm'}>
      <div className="flex items-center justify-between gap-4 text-muted-foreground">
        <span>Tạm tính</span>
        <span className="font-medium text-foreground tabular-nums">
          {formatCurrency(subtotal)}
        </span>
      </div>

      <div className="flex items-center justify-between gap-4 text-muted-foreground">
        <span>Phí vận chuyển</span>
        <span className="font-medium text-foreground tabular-nums">
          {formatCurrency(shippingFee)}
        </span>
      </div>

      {discount > 0 ? (
        <div className="flex items-center justify-between gap-4 text-muted-foreground">
          <span>Giảm giá</span>
          <span className="font-medium text-emerald-700 tabular-nums">
            -{formatCurrency(discount)}
          </span>
        </div>
      ) : null}

      <div
        className={`flex items-baseline justify-between gap-4 border-t border-border/60 ${
          compact ? 'pt-2 text-sm font-bold' : 'pt-3 text-base font-bold'
        }`}
      >
        <span className="text-foreground">{totalLabel}</span>
        <span className={`text-primary tabular-nums ${compact ? 'text-sm' : 'text-xl'}`}>
          {formatCurrency(totalAmount)}
        </span>
      </div>
    </div>
  )
}
