import { useEffect, useRef } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AnimatePresence, motion, useReducedMotion } from 'framer-motion'
import { AlertCircle, Loader2, Store, Ticket, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { useSellerVoucherDetailQuery } from '@/features/voucher/hooks/useVouchers'
import { sellerVoucherSchema } from '@/features/voucher/schemas/sellerVoucherSchema'

function toDatetimeLocalValue(isoString) {
  if (!isoString || typeof isoString !== 'string') return ''
  return isoString.slice(0, 16)
}

function getDefaultDates() {
  const now = new Date()
  const start = new Date(now.getTime() + 5 * 60 * 1000)
  const end = new Date(now.getTime() + 7 * 24 * 60 * 60 * 1000)
  const fmt = (d) => {
    const pad = (n) => String(n).padStart(2, '0')
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
  }
  return { startAt: fmt(start), endAt: fmt(end) }
}

export function SellerVoucherFormDialog({
  open,
  voucherId = null,
  isPending = false,
  errorMessage = null,
  onClose,
  onSubmit,
}) {
  const isEditing = Boolean(voucherId)
  const prefersReducedMotion = useReducedMotion()
  const dialogPanelRef = useRef(null)

  const detailQuery = useSellerVoucherDetailQuery(voucherId, open && isEditing)
  const loadedVoucher = detailQuery.data

  const {
    control,
    register,
    handleSubmit,
    reset,
    setValue,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(sellerVoucherSchema),
    defaultValues: {
      code: '',
      name: '',
      description: '',
      discountType: 'FIXED_AMOUNT',
      discountValue: '',
      maxDiscountAmount: '',
      minOrderAmount: 0,
      usageLimit: '',
      usageLimitPerUser: 1,
      ...getDefaultDates(),
      status: 'ACTIVE',
    },
  })

  const discountType = useWatch({ control, name: 'discountType' })

  useEffect(() => {
    if (!open) return
    if (isEditing && loadedVoucher) {
      reset({
        code: loadedVoucher.code || '',
        name: loadedVoucher.name || '',
        description: loadedVoucher.description || '',
        discountType: loadedVoucher.discountType || 'FIXED_AMOUNT',
        discountValue: loadedVoucher.discountValue ?? '',
        maxDiscountAmount: loadedVoucher.maxDiscountAmount ?? '',
        minOrderAmount: loadedVoucher.minOrderAmount ?? 0,
        usageLimit: loadedVoucher.usageLimit ?? '',
        usageLimitPerUser: loadedVoucher.usageLimitPerUser ?? 1,
        startAt: toDatetimeLocalValue(loadedVoucher.startAt),
        endAt: toDatetimeLocalValue(loadedVoucher.endAt),
        status: loadedVoucher.status || 'ACTIVE',
      })
    } else if (!isEditing) {
      reset({
        code: '',
        name: '',
        description: '',
        discountType: 'FIXED_AMOUNT',
        discountValue: '',
        maxDiscountAmount: '',
        minOrderAmount: 0,
        usageLimit: '',
        usageLimitPerUser: 1,
        ...getDefaultDates(),
        status: 'ACTIVE',
      })
    }
  }, [open, isEditing, loadedVoucher, reset])

  useEffect(() => {
    if (!open) return
    const previousActive =
      document.activeElement instanceof HTMLElement ? document.activeElement : null
    const focusFrame = requestAnimationFrame(() => dialogPanelRef.current?.focus())

    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isPending) {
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
  }, [open, isPending, onClose])

  const handleFormSubmit = (values) => {
    const payload = {
      code: values.code.trim().toUpperCase(),
      name: values.name.trim(),
      description: values.description?.trim() || undefined,
      discountType: values.discountType,
      discountValue: Number(values.discountValue),
      maxDiscountAmount:
        values.discountType === 'PERCENTAGE' && values.maxDiscountAmount != null
          ? Number(values.maxDiscountAmount)
          : null,
      minOrderAmount: Number(values.minOrderAmount || 0),
      usageLimit: values.usageLimit != null ? Number(values.usageLimit) : null,
      usageLimitPerUser: Number(values.usageLimitPerUser || 1),
      startAt: values.startAt.length === 16 ? `${values.startAt}:00` : values.startAt,
      endAt: values.endAt.length === 16 ? `${values.endAt}:00` : values.endAt,
      status: values.status,
    }
    onSubmit?.(payload)
  }

  return (
    <AnimatePresence>
      {open && (
        <div
          className="fixed inset-0 z-50 flex items-end justify-center p-0 sm:items-center sm:p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="seller-voucher-form-title"
        >
          <motion.div
            initial={prefersReducedMotion ? false : { opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            onClick={() => !isPending && onClose?.()}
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
            className="relative z-10 flex max-h-[90dvh] w-full max-w-2xl flex-col overflow-hidden rounded-t-2xl border border-border bg-card shadow-xl outline-none sm:rounded-2xl"
          >
            {/* Header */}
            <div className="flex items-start justify-between gap-3 border-b border-border/70 px-4 py-4 sm:px-6">
              <div className="flex min-w-0 items-center gap-2.5">
                <span className="flex size-9 shrink-0 items-center justify-center rounded-xl bg-primary/10 text-primary">
                  <Ticket className="size-4" aria-hidden="true" />
                </span>
                <div className="min-w-0">
                  <div className="flex flex-wrap items-center gap-2">
                    <h2
                      id="seller-voucher-form-title"
                      className="text-base font-bold text-foreground sm:text-lg"
                    >
                      {isEditing ? 'Chỉnh sửa Shop Voucher' : 'Tạo Shop Voucher mới'}
                    </h2>
                    <span className="inline-flex items-center gap-1 rounded-full bg-sky-500/10 px-2 py-0.5 text-[10px] font-semibold text-sky-700">
                      <Store className="size-3" aria-hidden="true" />
                      STORE
                    </span>
                  </div>
                  <p className="text-xs text-muted-foreground">
                    Áp dụng cho sản phẩm thuộc cửa hàng của bạn.
                  </p>
                </div>
              </div>

              <button
                type="button"
                disabled={isPending}
                onClick={onClose}
                aria-label="Đóng biểu mẫu voucher"
                className="flex size-9 shrink-0 cursor-pointer items-center justify-center rounded-lg text-muted-foreground hover:bg-muted hover:text-foreground disabled:opacity-50"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>

            {/* Body */}
            <div className="flex-1 overflow-y-auto px-4 py-4 sm:px-6">
              {isEditing && detailQuery.isLoading ? (
                <div className="space-y-4" aria-busy="true">
                  <Skeleton className="h-10 w-full" />
                  <Skeleton className="h-10 w-full" />
                  <Skeleton className="h-24 w-full" />
                  <Skeleton className="h-10 w-full" />
                </div>
              ) : isEditing && detailQuery.isError ? (
                <Alert variant="destructive">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription>
                    {detailQuery.error?.message || 'Không thể tải thông tin voucher.'}
                  </AlertDescription>
                </Alert>
              ) : (
                <form
                  id="seller-voucher-form"
                  onSubmit={handleSubmit(handleFormSubmit)}
                  className="space-y-5"
                  noValidate
                >
                  {errorMessage && (
                    <Alert variant="destructive" role="alert">
                      <AlertCircle className="size-4" aria-hidden="true" />
                      <AlertDescription>{errorMessage}</AlertDescription>
                    </Alert>
                  )}

                  {/* Group 1: Basic Info */}
                  <div className="space-y-3.5">
                    <h3 className="text-xs font-semibold tracking-wide text-muted-foreground uppercase">
                      1. Thông tin cơ bản
                    </h3>
                    <div className="grid gap-4 sm:grid-cols-2">
                      <div className="space-y-1.5">
                        <Label htmlFor="voucher-code">
                          Mã voucher <span className="text-destructive">*</span>
                        </Label>
                        <Input
                          id="voucher-code"
                          placeholder="SHOP20K"
                          maxLength={40}
                          className="font-mono uppercase"
                          aria-invalid={Boolean(errors.code)}
                          {...register('code')}
                        />
                        {errors.code && (
                          <p className="text-xs font-medium text-destructive">
                            {errors.code.message}
                          </p>
                        )}
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="voucher-status">Trạng thái</Label>
                        <select
                          id="voucher-status"
                          className="flex h-9 w-full rounded-md border border-input bg-background px-3 py-1 text-sm shadow-2xs focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                          {...register('status')}
                        >
                          <option value="ACTIVE">ACTIVE (Đang bật)</option>
                          <option value="INACTIVE">INACTIVE (Tạm tắt)</option>
                        </select>
                      </div>
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="voucher-name">
                        Tên chương trình <span className="text-destructive">*</span>
                      </Label>
                      <Input
                        id="voucher-name"
                        placeholder="Giảm 20.000đ cho đơn từ 150.000đ"
                        maxLength={150}
                        aria-invalid={Boolean(errors.name)}
                        {...register('name')}
                      />
                      {errors.name && (
                        <p className="text-xs font-medium text-destructive">
                          {errors.name.message}
                        </p>
                      )}
                    </div>

                    <div className="space-y-1.5">
                      <Label htmlFor="voucher-description">Mô tả (tùy chọn)</Label>
                      <textarea
                        id="voucher-description"
                        rows={2}
                        maxLength={500}
                        placeholder="Áp dụng cho toàn bộ sản phẩm của cửa hàng..."
                        className="w-full min-w-0 rounded-lg border border-input bg-transparent px-3 py-2 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                        {...register('description')}
                      />
                      {errors.description && (
                        <p className="text-xs font-medium text-destructive">
                          {errors.description.message}
                        </p>
                      )}
                    </div>
                  </div>

                  {/* Group 2: Discount & Conditions */}
                  <div className="space-y-3.5 border-t border-border/60 pt-4">
                    <h3 className="text-xs font-semibold tracking-wide text-muted-foreground uppercase">
                      2. Mức giảm &amp; Điều kiện
                    </h3>
                    <div className="grid gap-4 sm:grid-cols-2">
                      <div className="space-y-1.5">
                        <Label htmlFor="voucher-discount-type">
                          Loại giảm giá <span className="text-destructive">*</span>
                        </Label>
                        <select
                          id="voucher-discount-type"
                          className="flex h-9 w-full rounded-md border border-input bg-background px-3 py-1 text-sm shadow-2xs focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                          {...register('discountType', {
                            onChange: (e) => {
                              if (e.target.value === 'FIXED_AMOUNT') {
                                setValue('maxDiscountAmount', '', { shouldValidate: true })
                              }
                            },
                          })}
                        >
                          <option value="FIXED_AMOUNT">Số tiền cố định (VND)</option>
                          <option value="PERCENTAGE">Theo phần trăm (%)</option>
                        </select>
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="voucher-discount-value">
                          {discountType === 'PERCENTAGE'
                            ? 'Phần trăm giảm (%) *'
                            : 'Số tiền giảm (VND) *'}
                        </Label>
                        <Input
                          id="voucher-discount-value"
                          type="number"
                          step="0.01"
                          min="0.01"
                          max={discountType === 'PERCENTAGE' ? '100' : undefined}
                          placeholder={discountType === 'PERCENTAGE' ? '10' : '20000'}
                          aria-invalid={Boolean(errors.discountValue)}
                          {...register('discountValue')}
                        />
                        {errors.discountValue && (
                          <p className="text-xs font-medium text-destructive">
                            {errors.discountValue.message}
                          </p>
                        )}
                      </div>

                      {discountType === 'PERCENTAGE' && (
                        <div className="space-y-1.5">
                          <Label htmlFor="voucher-max-discount">
                            Mức giảm tối đa (VND, tùy chọn)
                          </Label>
                          <Input
                            id="voucher-max-discount"
                            type="number"
                            step="1000"
                            min="1"
                            placeholder="50000"
                            aria-invalid={Boolean(errors.maxDiscountAmount)}
                            {...register('maxDiscountAmount')}
                          />
                          {errors.maxDiscountAmount && (
                            <p className="text-xs font-medium text-destructive">
                              {errors.maxDiscountAmount.message}
                            </p>
                          )}
                        </div>
                      )}

                      <div className="space-y-1.5">
                        <Label htmlFor="voucher-min-order">
                          Giá trị đơn tối thiểu (VND)
                        </Label>
                        <Input
                          id="voucher-min-order"
                          type="number"
                          step="1000"
                          min="0"
                          placeholder="0"
                          aria-invalid={Boolean(errors.minOrderAmount)}
                          {...register('minOrderAmount')}
                        />
                        {errors.minOrderAmount && (
                          <p className="text-xs font-medium text-destructive">
                            {errors.minOrderAmount.message}
                          </p>
                        )}
                      </div>
                    </div>
                  </div>

                  {/* Group 3: Quota & Schedule */}
                  <div className="space-y-3.5 border-t border-border/60 pt-4">
                    <h3 className="text-xs font-semibold tracking-wide text-muted-foreground uppercase">
                      3. Lượt sử dụng &amp; Thời gian hiệu lực
                    </h3>
                    <div className="grid gap-4 sm:grid-cols-2">
                      <div className="space-y-1.5">
                        <Label htmlFor="voucher-usage-limit">
                          Tổng lượt sử dụng (bỏ trống = không giới hạn)
                        </Label>
                        <Input
                          id="voucher-usage-limit"
                          type="number"
                          min={isEditing && loadedVoucher?.usedCount ? loadedVoucher.usedCount : 1}
                          step="1"
                          placeholder="100"
                          aria-invalid={Boolean(errors.usageLimit)}
                          {...register('usageLimit')}
                        />
                        {errors.usageLimit && (
                          <p className="text-xs font-medium text-destructive">
                            {errors.usageLimit.message}
                          </p>
                        )}
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="voucher-per-user">
                          Lượt dùng tối đa / khách hàng <span className="text-destructive">*</span>
                        </Label>
                        <Input
                          id="voucher-per-user"
                          type="number"
                          min="1"
                          step="1"
                          aria-invalid={Boolean(errors.usageLimitPerUser)}
                          {...register('usageLimitPerUser')}
                        />
                        {errors.usageLimitPerUser && (
                          <p className="text-xs font-medium text-destructive">
                            {errors.usageLimitPerUser.message}
                          </p>
                        )}
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="voucher-start-at">
                          Thời gian bắt đầu <span className="text-destructive">*</span>
                        </Label>
                        <Input
                          id="voucher-start-at"
                          type="datetime-local"
                          aria-invalid={Boolean(errors.startAt)}
                          {...register('startAt')}
                        />
                        {errors.startAt && (
                          <p className="text-xs font-medium text-destructive">
                            {errors.startAt.message}
                          </p>
                        )}
                      </div>

                      <div className="space-y-1.5">
                        <Label htmlFor="voucher-end-at">
                          Thời gian kết thúc <span className="text-destructive">*</span>
                        </Label>
                        <Input
                          id="voucher-end-at"
                          type="datetime-local"
                          aria-invalid={Boolean(errors.endAt)}
                          {...register('endAt')}
                        />
                        {errors.endAt && (
                          <p className="text-xs font-medium text-destructive">
                            {errors.endAt.message}
                          </p>
                        )}
                      </div>
                    </div>
                  </div>
                </form>
              )}
            </div>

            {/* Footer */}
            <div className="flex items-center justify-end gap-2 border-t border-border/70 bg-card px-4 py-3 sm:px-6">
              <Button
                type="button"
                variant="outline"
                disabled={isPending}
                onClick={onClose}
                className="cursor-pointer"
              >
                Hủy
              </Button>
              <Button
                type="submit"
                form="seller-voucher-form"
                disabled={isPending || (isEditing && (detailQuery.isLoading || detailQuery.isError))}
                className="cursor-pointer gap-1.5"
              >
                {isPending && <Loader2 className="size-4 animate-spin" aria-hidden="true" />}
                {isEditing ? 'Lưu thay đổi' : 'Tạo Voucher'}
              </Button>
            </div>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}
