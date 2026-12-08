import { useEffect, useRef, useState } from 'react'
import { AnimatePresence, motion, useReducedMotion } from 'framer-motion'
import { AlertCircle, Loader2, RefreshCw, Store, Ticket, Truck, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { voucherApi } from '@/features/voucher/api/voucherApi'
import { VoucherCard } from '@/features/voucher/components/VoucherCard'
import { usePublicVouchersQuery } from '@/features/voucher/hooks/useVouchers'
import {
  checkVoucherMinOrderEligibility,
  mapVoucherErrorMessage,
} from '@/features/voucher/utils/voucherFormatters'

export function VoucherPickerDialog({
  open,
  scopeType = 'PLATFORM',
  storeId = null,
  storeName = '',
  eligibleBaseAmount = 0,
  selectedCode = null,
  onSelectCode,
  onClearCode,
  onClose,
}) {
  const prefersReducedMotion = useReducedMotion()
  const dialogPanelRef = useRef(null)
  const [manualCode, setManualCode] = useState('')
  const [lookupError, setLookupError] = useState(null)
  const [isLookingUp, setIsLookingUp] = useState(false)

  const vouchersQuery = usePublicVouchersQuery({
    scopeType,
    storeId: scopeType === 'STORE' ? storeId : null,
    enabled: open,
  })

  useEffect(() => {
    if (!open) return

    const previousActiveElement =
      document.activeElement instanceof HTMLElement ? document.activeElement : null

    const focusFrame = requestAnimationFrame(() => {
      dialogPanelRef.current?.focus()
    })

    const getFocusableElements = () => {
      const panel = dialogPanelRef.current
      if (!panel) return []
      return Array.from(
        panel.querySelectorAll(
          'button:not([disabled]), input:not([disabled]), select:not([disabled]), textarea:not([disabled]), a[href], [tabindex]:not([tabindex="-1"])',
        ),
      ).filter((el) => el.offsetParent !== null)
    }

    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        event.preventDefault()
        onClose?.()
        return
      }

      if (event.key === 'Tab') {
        const focusables = getFocusableElements()
        if (focusables.length === 0) {
          event.preventDefault()
          dialogPanelRef.current?.focus()
          return
        }

        const first = focusables[0]
        const last = focusables[focusables.length - 1]
        const active = document.activeElement

        if (event.shiftKey) {
          if (active === first || active === dialogPanelRef.current || !dialogPanelRef.current?.contains(active)) {
            event.preventDefault()
            last.focus()
          }
        } else if (active === last || !dialogPanelRef.current?.contains(active)) {
          event.preventDefault()
          first.focus()
        }
      }
    }

    window.addEventListener('keydown', handleKeyDown)
    return () => {
      cancelAnimationFrame(focusFrame)
      window.removeEventListener('keydown', handleKeyDown)
      if (previousActiveElement && document.contains(previousActiveElement)) {
        requestAnimationFrame(() => previousActiveElement.focus())
      }
    }
  }, [open, onClose])

  const handleApplyManualCode = async (event) => {
    event.preventDefault()
    const trimmed = manualCode.trim().toUpperCase()
    if (!trimmed) {
      setLookupError('Vui lòng nhập mã voucher.')
      return
    }

    setLookupError(null)
    setIsLookingUp(true)
    try {
      const res = await voucherApi.getVoucherByCode(trimmed)
      const voucher = res?.data
      if (!voucher) {
        setLookupError('Mã voucher không hợp lệ hoặc không còn khả dụng.')
        return
      }

      if (scopeType === 'SHIPPING') {
        if (voucher.scopeType !== 'SHIPPING') {
          setLookupError(
            'Mã này không phải Voucher vận chuyển (Freeship). Vui lòng chọn đúng mã Freeship.',
          )
          return
        }
      } else if (scopeType === 'PLATFORM' && voucher.scopeType !== 'PLATFORM') {
        setLookupError(
          voucher.scopeType === 'SHIPPING'
            ? 'Mã này là Freeship Voucher. Vui lòng nhập ở mục Voucher vận chuyển.'
            : 'Mã này là Shop Voucher. Vui lòng nhập ở mục Voucher của cửa hàng tương ứng.',
        )
        return
      } else if (scopeType === 'STORE') {
        if (voucher.scopeType !== 'STORE') {
          setLookupError(
            voucher.scopeType === 'SHIPPING'
              ? 'Mã này là Freeship Voucher. Vui lòng nhập ở mục Voucher vận chuyển.'
              : 'Mã này không phải Shop Voucher. Vui lòng nhập ở mục Platform Voucher.',
          )
          return
        }
        if (Number(voucher.storeId) !== Number(storeId)) {
          setLookupError('Mã voucher này thuộc cửa hàng khác và không áp dụng cho cửa hàng hiện tại.')
          return
        }
      }

      const { eligible, missingAmount } = checkVoucherMinOrderEligibility(
        voucher,
        eligibleBaseAmount,
      )
      if (!eligible) {
        setLookupError(
          `Đơn hàng chưa đạt giá trị tối thiểu (${formatCurrency(voucher.minOrderAmount)}). Cần thêm ${formatCurrency(missingAmount)}.`,
        )
        return
      }

      onSelectCode?.(voucher.code)
      onClose?.()
    } catch (error) {
      setLookupError(mapVoucherErrorMessage(error))
    } finally {
      setIsLookingUp(false)
    }
  }

  const vouchers = vouchersQuery.data || []
  const isStore = scopeType === 'STORE'
  const isShipping = scopeType === 'SHIPPING'

  return (
    <AnimatePresence>
      {open && (
        <div
          className="fixed inset-0 z-50 flex items-end justify-center p-0 sm:items-center sm:p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="voucher-picker-title"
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
            className="relative z-10 flex max-h-[88dvh] w-full max-w-2xl flex-col overflow-hidden rounded-t-2xl border border-border bg-card shadow-xl outline-none sm:rounded-2xl"
          >
            {/* Header */}
            <div className="flex items-start justify-between gap-3 border-b border-border/70 px-4 py-4 sm:px-6">
              <div className="flex min-w-0 items-center gap-2.5">
                <span className="flex size-9 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
                  {isStore ? (
                    <Store className="size-4" aria-hidden="true" />
                  ) : isShipping ? (
                    <Truck className="size-4" aria-hidden="true" />
                  ) : (
                    <Ticket className="size-4" aria-hidden="true" />
                  )}
                </span>
                <div className="min-w-0">
                  <h2
                    id="voucher-picker-title"
                    className="truncate text-base font-bold text-foreground sm:text-lg"
                  >
                    {isStore
                      ? `Voucher của ${storeName}`
                      : isShipping
                        ? 'Chọn Freeship Voucher SmartShop'
                        : 'Chọn Platform Voucher SmartShop'}
                  </h2>
                  <p className="text-xs text-muted-foreground">
                    {isStore
                      ? `Tối đa 1 Shop Voucher • Tạm tính cửa hàng: ${formatCurrency(eligibleBaseAmount)}`
                      : isShipping
                        ? `Tối đa 1 Freeship Voucher • Tổng tiền hàng gốc: ${formatCurrency(eligibleBaseAmount)}`
                        : `Tối đa 1 Platform Voucher • Tổng tiền hàng gốc: ${formatCurrency(eligibleBaseAmount)}`}
                  </p>
                </div>
              </div>

              <button
                type="button"
                onClick={onClose}
                aria-label="Đóng hộp thoại chọn voucher"
                className="flex size-9 shrink-0 cursor-pointer items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-muted hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>

            {/* Manual Code Input */}
            <form
              onSubmit={handleApplyManualCode}
              className="border-b border-border/60 bg-muted/25 px-4 py-3.5 sm:px-6"
            >
              <Label htmlFor="manual-voucher-code" className="text-xs font-semibold text-foreground">
                Nhập mã voucher
              </Label>
              <div className="mt-1.5 flex gap-2">
                <Input
                  id="manual-voucher-code"
                  value={manualCode}
                  onChange={(e) => {
                    setManualCode(e.target.value.toUpperCase())
                    if (lookupError) setLookupError(null)
                  }}
                  placeholder={
                    isStore
                      ? 'Ví dụ: SHOP10...'
                      : isShipping
                        ? 'Ví dụ: FREESHIP30K...'
                        : 'Ví dụ: SMARTSHOP50K...'
                  }
                  disabled={isLookingUp}
                  className="h-10 font-mono text-sm uppercase"
                />
                <Button
                  type="submit"
                  disabled={isLookingUp || !manualCode.trim()}
                  className="h-10 shrink-0 cursor-pointer px-4"
                >
                  {isLookingUp ? (
                    <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  ) : null}
                  Áp dụng mã
                </Button>
              </div>
              {lookupError && (
                <p role="alert" className="mt-2 text-xs font-medium text-destructive">
                  {lookupError}
                </p>
              )}
            </form>

            {/* Voucher List */}
            <div className="flex-1 space-y-3 overflow-y-auto px-4 py-4 sm:px-6">
              {vouchersQuery.isLoading ? (
                <div className="space-y-3" aria-busy="true" aria-label="Đang tải danh sách voucher">
                  <Skeleton className="h-28 w-full rounded-xl" />
                  <Skeleton className="h-28 w-full rounded-xl" />
                  <Skeleton className="h-28 w-full rounded-xl" />
                </div>
              ) : vouchersQuery.isError ? (
                <Alert variant="destructive">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
                    <span>
                      {vouchersQuery.error?.message || 'Không thể tải danh sách voucher khả dụng.'}
                    </span>
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      onClick={() => vouchersQuery.refetch()}
                      className="h-8 cursor-pointer gap-1 bg-white text-xs"
                    >
                      <RefreshCw className="size-3.5" aria-hidden="true" />
                      Thử lại
                    </Button>
                  </AlertDescription>
                </Alert>
              ) : vouchers.length === 0 ? (
                <div className="flex flex-col items-center justify-center gap-2 rounded-xl border border-dashed border-border bg-muted/20 px-4 py-10 text-center">
                  <Ticket className="size-8 text-muted-foreground/60" aria-hidden="true" />
                  <p className="text-sm font-medium text-foreground">
                    Hiện chưa có voucher khả dụng
                  </p>
                  <p className="text-xs text-muted-foreground">
                    Bạn vẫn có thể nhập mã voucher trực tiếp ở ô phía trên nếu có.
                  </p>
                </div>
              ) : (
                vouchers.map((voucher) => (
                  <VoucherCard
                    key={voucher.id}
                    voucher={voucher}
                    eligibleBaseAmount={eligibleBaseAmount}
                    isSelected={
                      Boolean(selectedCode) &&
                      selectedCode.toUpperCase() === voucher.code.toUpperCase()
                    }
                    onSelect={(v) => {
                      onSelectCode?.(v.code)
                      onClose?.()
                    }}
                    onRemove={() => {
                      onClearCode?.()
                      onClose?.()
                    }}
                  />
                ))
              )}
            </div>

            {/* Footer */}
            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/70 bg-card px-4 py-3 sm:px-6">
              {selectedCode ? (
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  onClick={() => {
                    onClearCode?.()
                    onClose?.()
                  }}
                  className="cursor-pointer text-destructive hover:bg-destructive/10 hover:text-destructive"
                >
                  Gỡ voucher đang chọn ({selectedCode})
                </Button>
              ) : (
                <span className="text-xs text-muted-foreground">
                  Chỉ có thể chọn 1 voucher cho mục này
                </span>
              )}

              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={onClose}
                className="cursor-pointer"
              >
                Đóng
              </Button>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}
