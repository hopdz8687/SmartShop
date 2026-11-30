import { useEffect, useMemo, useRef } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { X, Loader2, ShieldCheck, Truck } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { createAdminVoucherSchema } from '@/features/voucher/schemas/adminVoucherSchema'
import { useAdminVoucherDetailQuery } from '@/features/voucher/hooks/useVouchers'
import { mapVoucherErrorMessage } from '@/features/voucher/utils/voucherFormatters'

function toDateTimeLocalInput(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return typeof value === 'string' ? value.slice(0, 16) : ''
  }
  const pad = (n) => String(n).padStart(2, '0')
  const year = date.getFullYear()
  const month = pad(date.getMonth() + 1)
  const day = pad(date.getDate())
  const hours = pad(date.getHours())
  const minutes = pad(date.getMinutes())
  return `${year}-${month}-${day}T${hours}:${minutes}`
}

function toBackendDateTime(value) {
  if (!value) return null
  return value.length === 16 ? `${value}:00` : value
}

function getDefaultDateRange() {
  const now = new Date()
  const start = new Date(now.getTime() + 5 * 60 * 1000)
  const end = new Date(now.getTime() + 7 * 24 * 60 * 60 * 1000)
  return {
    startAt: toDateTimeLocalInput(start.toISOString()),
    endAt: toDateTimeLocalInput(end.toISOString()),
  }
}

function buildInitialValues(voucher) {
  if (!voucher) {
    const { startAt, endAt } = getDefaultDateRange()
    return {
      scopeType: 'PLATFORM',
      code: '',
      name: '',
      description: '',
      discountType: 'FIXED_AMOUNT',
      discountValue: '',
      maxDiscountAmount: '',
      minOrderAmount: 0,
      usageLimit: null,
      usageLimitPerUser: 1,
      startAt,
      endAt,
      status: 'ACTIVE',
    }
  }

  return {
    scopeType: voucher.scopeType === 'SHIPPING' ? 'SHIPPING' : 'PLATFORM',
    code: voucher.code || '',
    name: voucher.name || '',
    description: voucher.description || '',
    discountType: voucher.discountType || 'FIXED_AMOUNT',
    discountValue: voucher.discountValue ?? '',
    maxDiscountAmount: voucher.maxDiscountAmount ?? '',
    minOrderAmount: voucher.minOrderAmount ?? 0,
    usageLimit: voucher.usageLimit ?? null,
    usageLimitPerUser: voucher.usageLimitPerUser ?? 1,
    startAt: toDateTimeLocalInput(voucher.startAt),
    endAt: toDateTimeLocalInput(voucher.endAt),
    status: voucher.status === 'INACTIVE' ? 'INACTIVE' : 'ACTIVE',
  }
}

const FOCUSABLE_SELECTOR =
  'a[href], button:not([disabled]), textarea:not([disabled]), input:not([disabled]), select:not([disabled]), [tabindex]:not([tabindex="-1"])'

export function AdminVoucherFormDialog({
  open,
  voucherId = null,
  initialVoucher = null,
  isSubmitting = false,
  submitError = null,
  onClose,
  onSubmit,
}) {
  const isEdit = Boolean(voucherId)
  const dialogRef = useRef(null)
  const previousFocusRef = useRef(null)

  const { data: detailData, isLoading: isLoadingDetail } = useAdminVoucherDetailQuery(
    voucherId,
    open && isEdit
  )

  const loadedVoucher = detailData || initialVoucher
  const currentUsedCount = loadedVoucher?.usedCount || 0

  const schema = useMemo(
    () => createAdminVoucherSchema(isEdit ? currentUsedCount : 0),
    [isEdit, currentUsedCount]
  )

  const {
    register,
    handleSubmit,
    reset,
    control,
    setValue,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(schema),
    defaultValues: buildInitialValues(null),
  })

  const discountType = useWatch({ control, name: 'discountType' })
  const scopeType = useWatch({ control, name: 'scopeType' })

  useEffect(() => {
    if (!open) return
    if (isEdit) {
      if (loadedVoucher) {
        reset(buildInitialValues(loadedVoucher))
      }
    } else {
      reset(buildInitialValues(null))
    }
  }, [open, isEdit, loadedVoucher, reset])

  useEffect(() => {
    if (discountType === 'FIXED_AMOUNT') {
      setValue('maxDiscountAmount', '')
    }
  }, [discountType, setValue])

  useEffect(() => {
    if (!open) return undefined
    previousFocusRef.current = document.activeElement
    const dialogEl = dialogRef.current
    const focusTimer = window.setTimeout(() => {
      if (!dialogEl) return
      const firstInput = dialogEl.querySelector(FOCUSABLE_SELECTOR)
      if (firstInput) {
        firstInput.focus()
      } else {
        dialogEl.focus()
      }
    }, 0)

    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !isSubmitting) {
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
  }, [open, isSubmitting, onClose])

  if (!open) return null

  const handleFormSubmit = (values) => {
    const payload = {
      scopeType: values.scopeType,
      code: values.code.trim().toUpperCase(),
      name: values.name.trim(),
      description: values.description?.trim() || null,
      discountType: values.discountType,
      discountValue: Number(values.discountValue),
      maxDiscountAmount:
        values.discountType === 'PERCENTAGE' && values.maxDiscountAmount !== '' && values.maxDiscountAmount != null
          ? Number(values.maxDiscountAmount)
          : null,
      minOrderAmount: Number(values.minOrderAmount || 0),
      usageLimit:
        values.usageLimit === '' || values.usageLimit == null || Number.isNaN(Number(values.usageLimit))
          ? null
          : Number(values.usageLimit),
      usageLimitPerUser: Number(values.usageLimitPerUser || 1),
      startAt: toBackendDateTime(values.startAt),
      endAt: toBackendDateTime(values.endAt),
      status: values.status,
    }
    onSubmit?.(payload)
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-[2px]"
      role="presentation"
      onClick={(e) => {
        if (e.target === e.currentTarget && !isSubmitting) {
          onClose?.()
        }
      }}
    >
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="admin-voucher-form-title"
        tabIndex={-1}
        className="flex max-h-[90vh] w-full max-w-2xl flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-2xl outline-none"
      >
        <div className="flex items-center justify-between border-b border-slate-200 px-6 py-4">
          <div>
            <h2 id="admin-voucher-form-title" className="text-lg font-semibold text-slate-900">
              {isEdit ? 'Cập nhật Voucher hệ thống' : 'Tạo Voucher hệ thống mới'}
            </h2>
            <p className="text-sm text-slate-500">
              Quản lý voucher toàn sàn (PLATFORM) và voucher vận chuyển (SHIPPING).
            </p>
          </div>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            onClick={onClose}
            disabled={isSubmitting}
            aria-label="Đóng hộp thoại"
          >
            <X className="size-4" aria-hidden="true" />
          </Button>
        </div>

        <form onSubmit={handleSubmit(handleFormSubmit)} className="flex-1 overflow-y-auto px-6 py-5">
          {isEdit && isLoadingDetail && !loadedVoucher ? (
            <div className="flex items-center justify-center py-12 text-sm text-slate-500">
              <Loader2 className="mr-2 size-4 animate-spin" aria-hidden="true" />
              Đang tải thông tin voucher...
            </div>
          ) : (
            <div className="space-y-5">
              {submitError ? (
                <div
                  role="alert"
                  className="rounded-lg border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700"
                >
                  {mapVoucherErrorMessage(submitError, 'Không thể lưu voucher. Vui lòng kiểm tra lại thông tin.')}
                </div>
              ) : null}

              <div className="space-y-2">
                <Label htmlFor="admin-voucher-scope">Loại Voucher (Phạm vi áp dụng)</Label>
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                  <label
                    className={`flex cursor-pointer items-start gap-3 rounded-xl border p-3.5 transition-colors ${
                      scopeType === 'PLATFORM'
                        ? 'border-indigo-500 bg-indigo-50/70'
                        : 'border-slate-200 bg-white hover:border-slate-300'
                    }`}
                  >
                    <input
                      type="radio"
                      value="PLATFORM"
                      {...register('scopeType')}
                      className="mt-0.5 accent-indigo-600"
                    />
                    <div className="space-y-0.5">
                      <div className="flex items-center gap-1.5 text-sm font-semibold text-slate-900">
                        <ShieldCheck className="size-4 text-indigo-600" aria-hidden="true" />
                        PLATFORM (Toàn sàn)
                      </div>
                      <p className="text-xs text-slate-500">
                        Giảm trực tiếp vào tiền hàng trên toàn bộ đơn hàng.
                      </p>
                    </div>
                  </label>

                  <label
                    className={`flex cursor-pointer items-start gap-3 rounded-xl border p-3.5 transition-colors ${
                      scopeType === 'SHIPPING'
                        ? 'border-sky-500 bg-sky-50/70'
                        : 'border-slate-200 bg-white hover:border-slate-300'
                    }`}
                  >
                    <input
                      type="radio"
                      value="SHIPPING"
                      {...register('scopeType')}
                      className="mt-0.5 accent-sky-600"
                    />
                    <div className="space-y-0.5">
                      <div className="flex items-center gap-1.5 text-sm font-semibold text-slate-900">
                        <Truck className="size-4 text-sky-600" aria-hidden="true" />
                        SHIPPING (Vận chuyển)
                      </div>
                      <p className="text-xs text-slate-500">
                        Giảm phí vận chuyển (lưu ý: Checkout hiện chưa hỗ trợ áp dụng).
                      </p>
                    </div>
                  </label>
                </div>
                {errors.scopeType ? (
                  <p className="text-xs text-rose-600">{errors.scopeType.message}</p>
                ) : null}
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="space-y-1.5">
                  <Label htmlFor="admin-voucher-code">Mã Voucher *</Label>
                  <Input
                    id="admin-voucher-code"
                    placeholder="VD: SMARTSHOP50K"
                    disabled={isEdit || isSubmitting}
                    {...register('code')}
                    className="uppercase"
                  />
                  {errors.code ? <p className="text-xs text-rose-600">{errors.code.message}</p> : null}
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="admin-voucher-status">Trạng thái</Label>
                  <select
                    id="admin-voucher-status"
                    disabled={isSubmitting}
                    {...register('status')}
                    className="flex h-10 w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 focus:border-slate-400 focus:outline-none"
                  >
                    <option value="ACTIVE">ACTIVE (Đang bật)</option>
                    <option value="INACTIVE">INACTIVE (Tạm tắt)</option>
                  </select>
                </div>
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="admin-voucher-name">Tên hiển thị *</Label>
                <Input
                  id="admin-voucher-name"
                  placeholder="VD: Giảm 50K đơn toàn sàn từ 300K"
                  disabled={isSubmitting}
                  {...register('name')}
                />
                {errors.name ? <p className="text-xs text-rose-600">{errors.name.message}</p> : null}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="admin-voucher-desc">Mô tả</Label>
                <textarea
                  id="admin-voucher-desc"
                  rows={2}
                  disabled={isSubmitting}
                  placeholder="Điều kiện và ghi chú cho khách hàng..."
                  {...register('description')}
                  className="flex w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 placeholder:text-slate-400 focus:border-slate-400 focus:outline-none"
                />
                {errors.description ? (
                  <p className="text-xs text-rose-600">{errors.description.message}</p>
                ) : null}
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                <div className="space-y-1.5">
                  <Label htmlFor="admin-voucher-discount-type">Kiểu giảm giá *</Label>
                  <select
                    id="admin-voucher-discount-type"
                    disabled={isSubmitting}
                    {...register('discountType')}
                    className="flex h-10 w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 focus:border-slate-400 focus:outline-none"
                  >
                    <option value="FIXED_AMOUNT">Số tiền cố định (VNĐ)</option>
                    <option value="PERCENTAGE">Phần trăm (%)</option>
                  </select>
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="admin-voucher-discount-value">
                    {discountType === 'PERCENTAGE' ? 'Mức giảm (%) *' : 'Số tiền giảm (VNĐ) *'}
                  </Label>
                  <Input
                    id="admin-voucher-discount-value"
                    type="number"
                    step="0.01"
                    min="0"
                    disabled={isSubmitting}
                    placeholder={discountType === 'PERCENTAGE' ? '15' : '50000'}
                    {...register('discountValue', { valueAsNumber: true })}
                  />
                  {errors.discountValue ? (
                    <p className="text-xs text-rose-600">{errors.discountValue.message}</p>
                  ) : null}
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="admin-voucher-max-discount">Giảm tối đa (VNĐ)</Label>
                  <Input
                    id="admin-voucher-max-discount"
                    type="number"
                    step="1000"
                    min="0"
                    disabled={isSubmitting || discountType !== 'PERCENTAGE'}
                    placeholder={discountType === 'PERCENTAGE' ? '100000' : 'Không áp dụng'}
                    {...register('maxDiscountAmount', {
                      setValueAs: (val) => (val === '' || val == null ? undefined : Number(val)),
                    })}
                  />
                  {errors.maxDiscountAmount ? (
                    <p className="text-xs text-rose-600">{errors.maxDiscountAmount.message}</p>
                  ) : null}
                </div>
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                <div className="space-y-1.5">
                  <Label htmlFor="admin-voucher-min-order">Đơn tối thiểu (VNĐ)</Label>
                  <Input
                    id="admin-voucher-min-order"
                    type="number"
                    step="1000"
                    min="0"
                    disabled={isSubmitting}
                    {...register('minOrderAmount', { valueAsNumber: true })}
                  />
                  {errors.minOrderAmount ? (
                    <p className="text-xs text-rose-600">{errors.minOrderAmount.message}</p>
                  ) : null}
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="admin-voucher-usage-limit">Tổng lượt dùng</Label>
                  <Input
                    id="admin-voucher-usage-limit"
                    type="number"
                    min={isEdit && currentUsedCount > 0 ? currentUsedCount : 1}
                    disabled={isSubmitting}
                    placeholder="Để trống nếu không giới hạn"
                    {...register('usageLimit', {
                      setValueAs: (val) => {
                        if (val === '' || val === null || val === undefined) return null
                        const num = Number(val)
                        return Number.isNaN(num) ? null : num
                      },
                    })}
                  />
                  {isEdit ? (
                    <p className="text-xs text-slate-500">Đã sử dụng: {currentUsedCount} lượt</p>
                  ) : (
                    <p className="text-xs text-slate-500">Để trống để không giới hạn lượt dùng.</p>
                  )}
                  {errors.usageLimit ? (
                    <p className="text-xs text-rose-600">{errors.usageLimit.message}</p>
                  ) : null}
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="admin-voucher-user-limit">Lượt / mỗi khách *</Label>
                  <Input
                    id="admin-voucher-user-limit"
                    type="number"
                    min="1"
                    disabled={isSubmitting}
                    {...register('usageLimitPerUser', { valueAsNumber: true })}
                  />
                  {errors.usageLimitPerUser ? (
                    <p className="text-xs text-rose-600">{errors.usageLimitPerUser.message}</p>
                  ) : null}
                </div>
              </div>

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                <div className="space-y-1.5">
                  <Label htmlFor="admin-voucher-start">Thời gian bắt đầu *</Label>
                  <Input
                    id="admin-voucher-start"
                    type="datetime-local"
                    disabled={isSubmitting}
                    {...register('startAt')}
                  />
                  {errors.startAt ? (
                    <p className="text-xs text-rose-600">{errors.startAt.message}</p>
                  ) : null}
                </div>

                <div className="space-y-1.5">
                  <Label htmlFor="admin-voucher-end">Thời gian kết thúc *</Label>
                  <Input
                    id="admin-voucher-end"
                    type="datetime-local"
                    disabled={isSubmitting}
                    {...register('endAt')}
                  />
                  {errors.endAt ? (
                    <p className="text-xs text-rose-600">{errors.endAt.message}</p>
                  ) : null}
                </div>
              </div>
            </div>
          )}

          <div className="mt-6 flex items-center justify-end gap-3 border-t border-slate-200 pt-4">
            <Button type="button" variant="outline" onClick={onClose} disabled={isSubmitting}>
              Hủy
            </Button>
            <Button type="submit" disabled={isSubmitting || (isEdit && isLoadingDetail && !loadedVoucher)}>
              {isSubmitting ? (
                <>
                  <Loader2 className="mr-2 size-4 animate-spin" aria-hidden="true" />
                  Đang lưu...
                </>
              ) : isEdit ? (
                'Lưu thay đổi'
              ) : (
                'Tạo Voucher'
              )}
            </Button>
          </div>
        </form>
      </div>
    </div>
  )
}
