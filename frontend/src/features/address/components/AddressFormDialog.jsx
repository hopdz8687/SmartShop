import { useEffect } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { AnimatePresence, motion } from 'framer-motion'
import { AlertCircle, Loader2, MapPin, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { addressSchema } from '@/features/address/schemas/addressSchema'

export function AddressFormDialog({
  open,
  initialAddress = null,
  isFirstAddress = false,
  isPending = false,
  errorMessage = null,
  onClose,
  onSubmit,
}) {
  const isEditing = Boolean(initialAddress)
  const isCurrentlyDefault = Boolean(initialAddress?.isDefault)

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(addressSchema),
    defaultValues: {
      recipientName: '',
      phone: '',
      province: '',
      district: '',
      ward: '',
      addressDetail: '',
      isDefault: false,
    },
  })

  useEffect(() => {
    if (!open) return
    if (initialAddress) {
      reset({
        recipientName: initialAddress.recipientName || '',
        phone: initialAddress.phone || '',
        province: initialAddress.province || '',
        district: initialAddress.district || '',
        ward: initialAddress.ward || '',
        addressDetail: initialAddress.addressDetail || '',
        isDefault: Boolean(initialAddress.isDefault),
      })
    } else {
      reset({
        recipientName: '',
        phone: '',
        province: '',
        district: '',
        ward: '',
        addressDetail: '',
        isDefault: isFirstAddress,
      })
    }
  }, [open, initialAddress, isFirstAddress, reset])

  useEffect(() => {
    if (!open) return undefined
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !isPending) onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [open, isPending, onClose])

  const handleFormSubmit = (values) => {
    if (isPending) return
    const payload = {
      recipientName: values.recipientName.trim(),
      phone: values.phone.trim(),
      province: values.province.trim(),
      district: values.district?.trim() || undefined,
      ward: values.ward.trim(),
      addressDetail: values.addressDetail.trim(),
      isDefault: isCurrentlyDefault ? true : Boolean(values.isDefault),
    }
    onSubmit(payload)
  }

  return (
    <AnimatePresence>
      {open && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="address-dialog-title"
        >
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            onClick={() => !isPending && onClose()}
            className="fixed inset-0 bg-slate-950/50 backdrop-blur-[2px]"
          />

          <motion.div
            initial={{ opacity: 0, scale: 0.96, y: 8 }}
            animate={{ opacity: 1, scale: 1, y: 0 }}
            exit={{ opacity: 0, scale: 0.96, y: 8 }}
            transition={{ duration: 0.18 }}
            className="relative z-10 max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-xl border border-border bg-card p-6 shadow-xl"
          >
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-start gap-3">
                <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-secondary text-primary">
                  <MapPin className="size-5" aria-hidden="true" />
                </span>
                <div>
                  <h2
                    id="address-dialog-title"
                    className="text-lg font-semibold text-foreground"
                  >
                    {isEditing ? 'Chỉnh sửa địa chỉ' : 'Thêm địa chỉ mới'}
                  </h2>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    Nhập thông tin người nhận và địa chỉ giao hàng chính xác.
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => !isPending && onClose()}
                disabled={isPending}
                aria-label="Đóng hộp thoại"
                className="rounded-md p-1 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground disabled:opacity-50"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>

            <form
              onSubmit={handleSubmit(handleFormSubmit)}
              className="mt-5 grid gap-4 sm:grid-cols-2"
              noValidate
            >
              <div className="space-y-1.5">
                <Label htmlFor="addr-recipientName">
                  Họ tên người nhận <span className="text-destructive">*</span>
                </Label>
                <Input
                  id="addr-recipientName"
                  placeholder="Nguyễn Văn A"
                  disabled={isPending}
                  aria-invalid={Boolean(errors.recipientName)}
                  {...register('recipientName')}
                />
                {errors.recipientName && (
                  <p className="text-xs font-medium text-destructive">
                    {errors.recipientName.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="addr-phone">
                  Số điện thoại <span className="text-destructive">*</span>
                </Label>
                <Input
                  id="addr-phone"
                  placeholder="0909123456"
                  disabled={isPending}
                  aria-invalid={Boolean(errors.phone)}
                  {...register('phone')}
                />
                {errors.phone && (
                  <p className="text-xs font-medium text-destructive">
                    {errors.phone.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="addr-province">
                  Tỉnh / Thành phố <span className="text-destructive">*</span>
                </Label>
                <Input
                  id="addr-province"
                  placeholder="TP. Hồ Chí Minh"
                  disabled={isPending}
                  aria-invalid={Boolean(errors.province)}
                  {...register('province')}
                />
                {errors.province && (
                  <p className="text-xs font-medium text-destructive">
                    {errors.province.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5">
                <Label htmlFor="addr-district">Quận / Huyện</Label>
                <Input
                  id="addr-district"
                  placeholder="Quận 1"
                  disabled={isPending}
                  aria-invalid={Boolean(errors.district)}
                  {...register('district')}
                />
                {errors.district && (
                  <p className="text-xs font-medium text-destructive">
                    {errors.district.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5 sm:col-span-2">
                <Label htmlFor="addr-ward">
                  Phường / Xã <span className="text-destructive">*</span>
                </Label>
                <Input
                  id="addr-ward"
                  placeholder="Phường Bến Nghé"
                  disabled={isPending}
                  aria-invalid={Boolean(errors.ward)}
                  {...register('ward')}
                />
                {errors.ward && (
                  <p className="text-xs font-medium text-destructive">
                    {errors.ward.message}
                  </p>
                )}
              </div>

              <div className="space-y-1.5 sm:col-span-2">
                <Label htmlFor="addr-detail">
                  Địa chỉ chi tiết <span className="text-destructive">*</span>
                </Label>
                <Input
                  id="addr-detail"
                  placeholder="Số nhà, tên đường, tòa nhà..."
                  disabled={isPending}
                  aria-invalid={Boolean(errors.addressDetail)}
                  {...register('addressDetail')}
                />
                {errors.addressDetail && (
                  <p className="text-xs font-medium text-destructive">
                    {errors.addressDetail.message}
                  </p>
                )}
              </div>

              <div className="sm:col-span-2">
                <label className="flex items-start gap-2.5 text-sm">
                  <input
                    type="checkbox"
                    disabled={isPending || isCurrentlyDefault || isFirstAddress}
                    className="mt-0.5 size-4 rounded border-input accent-primary disabled:opacity-60"
                    {...register('isDefault')}
                  />
                  <span>
                    <span className="font-medium text-foreground">
                      Đặt làm địa chỉ mặc định
                    </span>
                    {isCurrentlyDefault && (
                      <span className="block text-xs text-muted-foreground">
                        Đây đang là địa chỉ mặc định. Để thay đổi, hãy đặt mặc định cho
                        một địa chỉ khác.
                      </span>
                    )}
                    {!isCurrentlyDefault && isFirstAddress && (
                      <span className="block text-xs text-muted-foreground">
                        Địa chỉ đầu tiên luôn tự động là địa chỉ mặc định.
                      </span>
                    )}
                  </span>
                </label>
              </div>

              {errorMessage && (
                <div className="sm:col-span-2">
                  <Alert
                    variant="destructive"
                    className="border-red-200 bg-red-50 text-red-800"
                  >
                    <AlertCircle className="size-4" aria-hidden="true" />
                    <AlertDescription className="text-xs text-current/90">
                      {errorMessage}
                    </AlertDescription>
                  </Alert>
                </div>
              )}

              <div className="flex flex-wrap justify-end gap-2 pt-2 sm:col-span-2">
                <Button
                  type="button"
                  variant="outline"
                  onClick={onClose}
                  disabled={isPending}
                  className="cursor-pointer"
                >
                  Hủy bỏ
                </Button>
                <Button
                  type="submit"
                  disabled={isPending}
                  className="cursor-pointer font-semibold"
                >
                  {isPending && (
                    <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  )}
                  {isPending
                    ? 'Đang lưu...'
                    : isEditing
                      ? 'Lưu thay đổi'
                      : 'Thêm địa chỉ'}
                </Button>
              </div>
            </form>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}
