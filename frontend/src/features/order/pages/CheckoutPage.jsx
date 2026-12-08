import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { motion } from 'framer-motion'
import {
  AlertCircle,
  ArrowLeft,
  Banknote,
  CheckCircle2,
  ChevronRight,
  CreditCard,
  Loader2,
  MapPin,
  Package,
  Plus,
  RefreshCw,
  ShieldCheck,
  ShoppingBag,
  Star,
  Store,
  Ticket,
  Truck,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { AddressFormDialog } from '@/features/address/components/AddressFormDialog'
import {
  useAddressesQuery,
  useCreateAddressMutation,
} from '@/features/address/hooks/useAddresses'
import { CART_QUERY_KEY, useCartQuery } from '@/features/cart/hooks/useCart'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { orderApi } from '@/features/order/api/orderApi'
import {
  useCreateVnPayPaymentMutation,
} from '@/features/payment/hooks/useVnPay'
import { mapVnPayErrorMessage } from '@/features/payment/utils/vnpayFormatters'
import { checkoutSchema } from '@/features/order/schemas/checkoutSchema'
import { VoucherPickerDialog } from '@/features/voucher/components/VoucherPickerDialog'
import { mapVoucherErrorMessage } from '@/features/voucher/utils/voucherFormatters'
import { useAuth } from '@/hooks/useAuth'

const CHECKOUT_SELECTION_KEY = 'smartshop_checkout_cart_item_ids'
const EMPTY_CART_ITEMS = []

function focusErrorSummary() {
  setTimeout(() => {
    document.getElementById('checkout-error-summary')?.focus()
  }, 0)
}

function readStoredSelection() {
  try {
    const raw = sessionStorage.getItem(CHECKOUT_SELECTION_KEY)
    const parsed = raw ? JSON.parse(raw) : []
    return Array.isArray(parsed) ? parsed : []
  } catch {
    return []
  }
}

export function CheckoutPage() {
  const location = useLocation()
  const queryClient = useQueryClient()
  const { user } = useAuth()
  const cartQuery = useCartQuery()
  const addressesQuery = useAddressesQuery()
  const createAddressMutation = useCreateAddressMutation()
  const [placedOrder, setPlacedOrder] = useState(null)
  const [apiError, setApiError] = useState(null)
  const [selectedAddressId, setSelectedAddressId] = useState(null)
  const [isAddAddressOpen, setIsAddAddressOpen] = useState(false)
  const [addAddressError, setAddAddressError] = useState(null)
  const [platformVoucherCode, setPlatformVoucherCode] = useState(null)
  const [shippingVoucherCode, setShippingVoucherCode] = useState(null)
  const [storeVoucherMap, setStoreVoucherMap] = useState({})
  const [voucherDialog, setVoucherDialog] = useState(null)
  const [paymentMethod, setPaymentMethod] = useState('COD')
  const [vnpayInitError, setVnpayInitError] = useState(null)
  const hasInitializedAddressRef = useRef(false)
  const createVnPayMutation = useCreateVnPayPaymentMutation()

  const selectedIds = useMemo(() => {
    const fromState = location.state?.selectedCartItemIds
    if (Array.isArray(fromState) && fromState.length > 0) {
      return fromState
    }
    return readStoredSelection()
  }, [location.state])

  const selectedSet = useMemo(() => new Set(selectedIds), [selectedIds])
  const cartItems = cartQuery.data?.items ?? EMPTY_CART_ITEMS
  const selectedItems = useMemo(
    () => cartItems.filter((item) => selectedSet.has(item.id)),
    [cartItems, selectedSet],
  )

  const storeGroups = useMemo(() => {
    const map = new Map()
    for (const item of selectedItems) {
      if (!map.has(item.storeId)) {
        map.set(item.storeId, {
          storeId: item.storeId,
          storeName: item.storeName,
          subtotal: 0,
          items: [],
        })
      }
      const grp = map.get(item.storeId)
      grp.items.push(item)
      grp.subtotal += Number(item.subtotal || 0)
    }
    return Array.from(map.values())
  }, [selectedItems])

  const selectedCartItemIds = useMemo(
    () => selectedItems.map((item) => item.id),
    [selectedItems],
  )

  const rawCartSubtotal = useMemo(
    () => selectedItems.reduce((sum, item) => sum + Number(item.subtotal || 0), 0),
    [selectedItems],
  )

  const storeVouchersPayload = useMemo(() => {
    const activeStoreIds = new Set(storeGroups.map((g) => g.storeId))
    return Object.entries(storeVoucherMap)
      .filter(([storeId, code]) => activeStoreIds.has(Number(storeId)) && Boolean(code))
      .map(([storeId, voucherCode]) => ({
        storeId: Number(storeId),
        voucherCode,
      }))
      .sort((a, b) => a.storeId - b.storeId)
  }, [storeGroups, storeVoucherMap])

  const hasAnySelectedVoucher =
    Boolean(platformVoucherCode) ||
    Boolean(shippingVoucherCode) ||
    storeVouchersPayload.length > 0

  const {
    control,
    register,
    handleSubmit,
    setValue,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(checkoutSchema),
    defaultValues: {
      recipientName: '',
      recipientPhone: '',
      shippingProvince: '',
      shippingDistrict: '',
      shippingWard: '',
      shippingAddress: '',
      customerNote: '',
    },
  })

  const [
    watchedProvince = '',
    watchedDistrict = '',
    watchedWard = '',
    watchedAddress = '',
  ] = useWatch({
    control,
    name: [
      'shippingProvince',
      'shippingDistrict',
      'shippingWard',
      'shippingAddress',
    ],
  })

  const [debouncedAddress, setDebouncedAddress] = useState({
    province: '',
    district: '',
    ward: '',
    address: '',
  })

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedAddress({
        province: watchedProvince.trim(),
        district: watchedDistrict.trim(),
        ward: watchedWard.trim(),
        address: watchedAddress.trim(),
      })
    }, 250)
    return () => clearTimeout(timer)
  }, [watchedProvince, watchedDistrict, watchedWard, watchedAddress])

  const isAddressSyncing =
    watchedProvince.trim() !== debouncedAddress.province ||
    watchedDistrict.trim() !== debouncedAddress.district ||
    watchedWard.trim() !== debouncedAddress.ward ||
    watchedAddress.trim() !== debouncedAddress.address

  const previewQuery = useQuery({
    queryKey: [
      'orders',
      'checkout-preview',
      selectedCartItemIds,
      debouncedAddress.province,
      debouncedAddress.district,
      debouncedAddress.ward,
      debouncedAddress.address,
      platformVoucherCode || null,
      shippingVoucherCode || null,
      storeVouchersPayload,
    ],
    queryFn: async () => {
      const res = await orderApi.previewCheckout({
        cartItemIds: selectedCartItemIds,
        shippingProvince: debouncedAddress.province || undefined,
        shippingDistrict: debouncedAddress.district || undefined,
        shippingWard: debouncedAddress.ward || undefined,
        shippingAddress: debouncedAddress.address || undefined,
        platformVoucherCode: platformVoucherCode || undefined,
        shippingVoucherCode: shippingVoucherCode || undefined,
        storeVouchers: storeVouchersPayload.length > 0 ? storeVouchersPayload : undefined,
      })
      return res.data
    },
    enabled: selectedCartItemIds.length > 0 && !placedOrder,
    retry: 1,
  })

  const preview = previewQuery.data || null
  const previewImageByCartItemId = useMemo(() => {
    const map = new Map()
    for (const store of preview?.stores || []) {
      for (const pItem of store.items || []) {
        if (pItem.cartItemId != null && pItem.productImage) {
          map.set(pItem.cartItemId, pItem.productImage)
        }
      }
    }
    return map
  }, [preview])
  const isPreviewReady =
    Boolean(preview) &&
    !isAddressSyncing &&
    !previewQuery.isLoading &&
    !previewQuery.isFetching &&
    !previewQuery.isError

  const previewStoreMap = useMemo(() => {
    const map = new Map()
    for (const store of preview?.stores || []) {
      map.set(store.storeId, store)
    }
    return map
  }, [preview])

  const totalStoreDiscountFromPreview = useMemo(
    () =>
      (preview?.stores || []).reduce(
        (sum, store) => sum + Number(store.storeDiscountAmount || 0),
        0,
      ),
    [preview],
  )

  const platformDiscountFromPreview = Number(
    preview?.appliedPlatformVoucher?.discountAmount || 0,
  )

  const shippingDiscountFromPreview = Number(
    preview?.shippingDiscountAmount ?? preview?.appliedShippingVoucher?.discountAmount ?? 0,
  )

  const savedAddresses = useMemo(() => addressesQuery.data || [], [addressesQuery.data])
  const preferredAddress = useMemo(
    () => savedAddresses.find((a) => a.isDefault) || savedAddresses[0] || null,
    [savedAddresses],
  )
  const effectiveSelectedAddressId = selectedAddressId ?? preferredAddress?.id ?? null

  const applyAddressToForm = useCallback(
    (addr) => {
      setValue('recipientName', addr.recipientName || '', { shouldValidate: true })
      setValue('recipientPhone', addr.phone || '', { shouldValidate: true })
      setValue('shippingProvince', addr.province || '', { shouldValidate: true })
      setValue('shippingDistrict', addr.district || '', { shouldValidate: true })
      setValue('shippingWard', addr.ward || '', { shouldValidate: true })
      setValue('shippingAddress', addr.addressDetail || '', { shouldValidate: true })
    },
    [setValue],
  )

  useEffect(() => {
    if (hasInitializedAddressRef.current || !addressesQuery.isSuccess) return
    hasInitializedAddressRef.current = true
    if (preferredAddress) {
      applyAddressToForm(preferredAddress)
    } else if (user) {
      setValue('recipientName', user.fullName || '')
      setValue('recipientPhone', user.phone || '')
    }
  }, [addressesQuery.isSuccess, preferredAddress, user, setValue, applyAddressToForm])

  const handleCreateAddressAtCheckout = (payload) => {
    setAddAddressError(null)
    createAddressMutation.mutate(payload, {
      onSuccess: (res) => {
        const created = res.data
        setIsAddAddressOpen(false)
        setSelectedAddressId(created.id)
        applyAddressToForm(created)
      },
      onError: (err) => {
        setAddAddressError(err?.message || 'Không thể thêm địa chỉ mới.')
      },
    })
  }

  const checkoutMutation = useMutation({
    mutationFn: (values) =>
      orderApi.checkout({
        cartItemIds: selectedItems.map((i) => i.id),
        recipientName: values.recipientName.trim(),
        recipientPhone: values.recipientPhone.trim(),
        shippingProvince: values.shippingProvince.trim(),
        shippingDistrict: values.shippingDistrict?.trim() || undefined,
        shippingWard: values.shippingWard.trim(),
        shippingAddress: values.shippingAddress.trim(),
        customerNote: values.customerNote?.trim() || undefined,
        platformVoucherCode: platformVoucherCode || undefined,
        shippingVoucherCode: shippingVoucherCode || undefined,
        storeVouchers: storeVouchersPayload.length > 0 ? storeVouchersPayload : undefined,
        paymentMethod,
      }),
    onMutate: () => {
      setApiError(null)
      setVnpayInitError(null)
    },
    onSuccess: (res) => {
      sessionStorage.removeItem(CHECKOUT_SELECTION_KEY)
      const createdOrder = res.data
      queryClient.invalidateQueries({ queryKey: CART_QUERY_KEY })
      queryClient.invalidateQueries({ queryKey: ['public', 'products'] })
      queryClient.invalidateQueries({ queryKey: ['vouchers', 'public'] })

      if (paymentMethod === 'VNPAY' && createdOrder?.id) {
        createVnPayMutation.mutate(createdOrder.id, {
          onSuccess: (vnpayRes) => {
            if (vnpayRes?.paymentUrl) {
              window.location.assign(vnpayRes.paymentUrl)
              return
            }
            setVnpayInitError('Không nhận được liên kết thanh toán VNPay từ máy chủ.')
            setPlacedOrder(createdOrder)
          },
          onError: (err) => {
            setVnpayInitError(mapVnPayErrorMessage(err))
            setPlacedOrder(createdOrder)
          },
        })
        return
      }

      setPlacedOrder(createdOrder)
    },
    onError: (err) => {
      setApiError(
        mapVoucherErrorMessage(
          err,
          err?.message || 'Đặt hàng thất bại. Vui lòng kiểm tra lại tồn kho.',
        ),
      )
      queryClient.invalidateQueries({ queryKey: CART_QUERY_KEY })
      focusErrorSummary()
    },
  })

  const validationErrorEntries = Object.entries(errors)

  // ── Success Confirmation Screen ─────────────────────────────────────────────
  if (placedOrder) {
    return (
      <AppShell>
        <motion.div
          initial={{ opacity: 0, scale: 0.98 }}
          animate={{ opacity: 1, scale: 1 }}
          transition={{ duration: 0.25 }}
          className="mx-auto max-w-3xl space-y-6"
        >
          <Card className="border-green-200 bg-green-50/50 shadow-sm">
            <CardContent className="flex flex-col items-center gap-3 py-8 text-center">
              <motion.span
                initial={{ scale: 0.5, opacity: 0 }}
                animate={{ scale: 1, opacity: 1 }}
                transition={{ type: 'spring', stiffness: 260, damping: 20 }}
                className="flex size-16 items-center justify-center rounded-full bg-green-100 text-green-700"
              >
                <CheckCircle2 className="size-9" aria-hidden="true" />
              </motion.span>
              <div>
                <h1 className="text-2xl font-bold text-foreground">
                  Đặt hàng thành công!
                </h1>
                <p className="mt-1 text-sm text-muted-foreground">
                  Mã đơn hàng tổng:{' '}
                  <strong className="font-mono text-foreground">
                    {placedOrder.orderCode}
                  </strong>
                </p>
              </div>
              <div className="mt-2 flex flex-wrap justify-center gap-3">
                {vnpayInitError && (
                  <Button
                    type="button"
                    disabled={createVnPayMutation.isPending}
                    onClick={() => {
                      setVnpayInitError(null)
                      createVnPayMutation.mutate(placedOrder.id, {
                        onSuccess: (vnpayRes) => {
                          if (vnpayRes?.paymentUrl) {
                            window.location.assign(vnpayRes.paymentUrl)
                          }
                        },
                        onError: (err) => setVnpayInitError(mapVnPayErrorMessage(err)),
                      })
                    }}
                    className="cursor-pointer"
                  >
                    {createVnPayMutation.isPending ? (
                      <Loader2 className="mr-2 size-4 animate-spin" aria-hidden="true" />
                    ) : (
                      <CreditCard className="mr-2 size-4" aria-hidden="true" />
                    )}
                    Thanh toán VNPay ngay
                  </Button>
                )}
                <Button asChild>
                  <Link to={`/orders/${placedOrder.id}`}>
                    Xem chi tiết đơn hàng
                  </Link>
                </Button>
                <Button asChild variant="outline">
                  <Link to="/orders">Đơn mua của tôi</Link>
                </Button>
                <Button asChild variant="ghost">
                  <Link to="/products">
                    <ShoppingBag className="size-4" aria-hidden="true" />
                    Tiếp tục mua sắm
                  </Link>
                </Button>
              </div>
              {vnpayInitError && (
                <div className="mt-3 w-full max-w-xl rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-left text-xs text-amber-900">
                  <p className="font-semibold">
                    Đơn hàng đã được tạo nhưng chưa chuyển hướng sang VNPay:
                  </p>
                  <p className="mt-0.5">{vnpayInitError}</p>
                </div>
              )}
            </CardContent>
          </Card>

          <Card className="border-border/80 shadow-sm">
            <CardHeader className="border-b border-border/60">
              <CardTitle className="text-base">Thông tin nhận hàng (Snapshot)</CardTitle>
            </CardHeader>
            <CardContent className="grid gap-3 pt-4 text-sm sm:grid-cols-2">
              <div>
                <p className="text-xs text-muted-foreground">Người nhận</p>
                <p className="font-semibold text-foreground">
                  {placedOrder.recipientName} • {placedOrder.recipientPhone}
                </p>
              </div>
              <div>
                <p className="text-xs text-muted-foreground">Địa chỉ giao hàng</p>
                <p className="font-medium text-foreground">
                  {[
                    placedOrder.shippingAddress,
                    placedOrder.shippingWard,
                    placedOrder.shippingDistrict,
                    placedOrder.shippingProvince,
                  ]
                    .filter(Boolean)
                    .join(', ')}
                </p>
              </div>
              {placedOrder.customerNote && (
                <div className="sm:col-span-2">
                  <p className="text-xs text-muted-foreground">Ghi chú</p>
                  <p className="text-foreground">{placedOrder.customerNote}</p>
                </div>
              )}
            </CardContent>
          </Card>

          <div className="space-y-3">
            <h2 className="text-base font-semibold text-foreground">
              Chi tiết đơn hàng theo từng cửa hàng ({placedOrder.sellerOrders?.length || 0})
            </h2>
            {(placedOrder.sellerOrders || []).map((so) => (
              <Card key={so.id} className="border-border/80 shadow-sm">
                <CardHeader className="flex flex-row items-center justify-between border-b border-border/60 bg-muted/20 py-3">
                  <div className="flex items-center gap-2 text-sm font-semibold">
                    <Store className="size-4 text-primary" aria-hidden="true" />
                    <span>{so.storeName}</span>
                    <span className="font-mono text-xs text-muted-foreground">
                      ({so.sellerOrderCode})
                    </span>
                  </div>
                  <span className="rounded-full border border-amber-200 bg-amber-50 px-2.5 py-0.5 text-xs font-semibold text-amber-700">
                    COD • {so.payment?.paymentStatus || 'PENDING'}
                  </span>
                </CardHeader>
                <CardContent className="divide-y divide-border/50 pt-2">
                  {(so.items || []).map((item) => (
                    <div
                      key={item.id}
                      className="flex items-center justify-between gap-3 py-3 text-sm"
                    >
                      <div className="min-w-0">
                        <p className="font-medium text-foreground">{item.productName}</p>
                        <p className="text-xs text-muted-foreground">
                          {item.variantDescription || item.sku} × {item.quantity}
                        </p>
                      </div>
                      <span className="font-semibold text-foreground tabular-nums">
                        {formatCurrency(item.subtotal)}
                      </span>
                    </div>
                  ))}
                  <div className="space-y-1.5 pt-3 text-xs text-muted-foreground">
                    <div className="flex items-center justify-between">
                      <span>Tạm tính</span>
                      <span className="font-medium text-foreground tabular-nums">
                        {formatCurrency(so.subtotal)}
                      </span>
                    </div>
                    <div className="flex items-center justify-between">
                      <span>Phí vận chuyển (Tiêu chuẩn)</span>
                      <span className="font-medium text-foreground tabular-nums">
                        {formatCurrency(so.shippingFee)}
                      </span>
                    </div>
                    {Number(so.discountAmount || 0) > 0 && (
                      <div className="flex items-center justify-between">
                        <span>Giảm giá</span>
                        <span className="font-medium text-emerald-700 tabular-nums">
                          -{formatCurrency(so.discountAmount)}
                        </span>
                      </div>
                    )}
                    <div className="flex items-center justify-between pt-1 text-sm font-bold text-foreground">
                      <span>Tổng đơn cửa hàng</span>
                      <span className="text-primary tabular-nums">
                        {formatCurrency(so.totalAmount)}
                      </span>
                    </div>
                  </div>
                </CardContent>
              </Card>
            ))}
          </div>

          <Card className="border-border/80 shadow-sm">
            <CardContent className="space-y-2 pt-5 text-sm">
              <div className="flex justify-between text-muted-foreground">
                <span>Tổng tiền hàng</span>
                <span className="font-medium text-foreground tabular-nums">
                  {formatCurrency(placedOrder.subtotal)}
                </span>
              </div>
              <div className="flex justify-between text-muted-foreground">
                <span>Tổng phí vận chuyển</span>
                <span className="font-medium text-foreground tabular-nums">
                  {formatCurrency(placedOrder.shippingFee)}
                </span>
              </div>
              {Number(placedOrder.discountAmount || 0) > 0 && (
                <div className="flex justify-between text-muted-foreground">
                  <span>Tổng giảm giá voucher</span>
                  <span className="font-medium text-emerald-700 tabular-nums">
                    -{formatCurrency(placedOrder.discountAmount)}
                  </span>
                </div>
              )}
              {Array.isArray(placedOrder.appliedVouchers) &&
                placedOrder.appliedVouchers.length > 0 && (
                  <div className="flex flex-wrap gap-1.5 pt-1">
                    {placedOrder.appliedVouchers.map((voucher) => (
                      <span
                        key={`${voucher.scopeType}-${voucher.storeId || 'ALL'}-${voucher.voucherCode}`}
                        className="inline-flex items-center gap-1 rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-0.5 text-[11px] font-medium text-emerald-800"
                      >
                        <Ticket className="size-3" aria-hidden="true" />
                        <span className="font-mono font-semibold">{voucher.voucherCode}</span>
                        <span>(-{formatCurrency(voucher.discountAmount)})</span>
                      </span>
                    ))}
                  </div>
                )}
              <div className="flex items-baseline justify-between border-t border-border/60 pt-3">
                <span className="font-semibold text-foreground">
                  Tổng thanh toán (COD)
                </span>
                <span className="text-xl font-bold text-primary tabular-nums">
                  {formatCurrency(placedOrder.totalAmount)}
                </span>
              </div>
            </CardContent>
          </Card>
        </motion.div>
      </AppShell>
    )
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <Button asChild variant="ghost" size="sm" className="-ml-2 text-muted-foreground">
            <Link to="/cart">
              <ArrowLeft className="size-4" aria-hidden="true" />
              Quay lại giỏ hàng
            </Link>
          </Button>

          <div className="flex items-center gap-2 text-xs font-medium text-muted-foreground">
            <span>1. Giỏ hàng</span>
            <span>/</span>
            <span className="font-semibold text-primary">2. Xác nhận & Đặt hàng</span>
            <span>/</span>
            <span>3. Hoàn tất</span>
          </div>
        </div>

        <div>
          <h1 className="text-2xl font-bold tracking-tight text-foreground">
            Thanh toán đơn hàng (COD)
          </h1>
          <p className="mt-1 text-sm text-muted-foreground">
            Nhập thông tin giao hàng và kiểm tra các đơn hàng được tách theo từng cửa hàng.
          </p>
        </div>

        {cartQuery.isLoading ? (
          <div className="grid gap-6 lg:grid-cols-12" aria-busy="true">
            <div className="space-y-4 lg:col-span-7">
              <Skeleton className="h-72 w-full rounded-xl" />
              <Skeleton className="h-44 w-full rounded-xl" />
            </div>
            <div className="lg:col-span-5">
              <Skeleton className="h-64 w-full rounded-xl" />
            </div>
          </div>
        ) : selectedItems.length === 0 ? (
          <Card className="border-border/80 shadow-sm">
            <CardContent className="flex flex-col items-center justify-center gap-3 py-14 text-center">
              <span className="flex size-12 items-center justify-center rounded-full bg-secondary text-primary">
                <Package className="size-6" aria-hidden="true" />
              </span>
              <div>
                <h2 className="font-semibold text-foreground">
                  Chưa có sản phẩm nào được chọn để thanh toán
                </h2>
                <p className="mt-1 text-sm text-muted-foreground">
                  Vui lòng quay lại giỏ hàng và chọn ít nhất một sản phẩm khả dụng.
                </p>
              </div>
              <Button asChild size="sm">
                <Link to="/cart">Về giỏ hàng</Link>
              </Button>
            </CardContent>
          </Card>
        ) : (
          <form
            onSubmit={handleSubmit(
              (vals) => {
                if (!isPreviewReady) return
                checkoutMutation.mutate(vals)
              },
              focusErrorSummary,
            )}
            className="grid gap-6 lg:grid-cols-12"
            noValidate
          >
            {/* Left Column: Address + COD + Store Groups */}
            <div className="space-y-5 lg:col-span-7">
              {(apiError || validationErrorEntries.length > 0) && (
                <div
                  id="checkout-error-summary"
                  tabIndex={-1}
                  role="alert"
                  aria-labelledby="checkout-error-title"
                  className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800 outline-none focus-visible:ring-2 focus-visible:ring-red-400"
                >
                  <div className="flex items-center gap-2 font-semibold" id="checkout-error-title">
                    <AlertCircle className="size-4 shrink-0" aria-hidden="true" />
                    Vui lòng kiểm tra lại thông tin đặt hàng
                  </div>
                  {apiError && <p className="mt-1.5">{apiError}</p>}
                  {validationErrorEntries.length > 0 && (
                    <ul className="mt-2 list-disc space-y-1 pl-5 text-xs">
                      {validationErrorEntries.map(([field, err]) => (
                        <li key={field}>
                          <a
                            href={`#${field}`}
                            className="underline underline-offset-2 hover:opacity-80"
                          >
                            {err?.message}
                          </a>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>
              )}

              <Card className="border-border/80 shadow-sm">
                <CardHeader className="border-b border-border/60">
                  <div className="flex flex-wrap items-center justify-between gap-3">
                    <div className="flex items-center gap-2">
                      <MapPin className="size-5 text-primary" aria-hidden="true" />
                      <div>
                        <CardTitle className="text-lg">Địa chỉ nhận hàng</CardTitle>
                        <CardDescription>
                          Thông tin người nhận được lưu cố định trên đơn hàng.
                        </CardDescription>
                      </div>
                    </div>
                    <div className="flex flex-wrap items-center gap-2">
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={() => {
                          setAddAddressError(null)
                          setIsAddAddressOpen(true)
                        }}
                        className="cursor-pointer"
                      >
                        <Plus className="size-3.5" aria-hidden="true" />
                        Thêm địa chỉ mới
                      </Button>
                      <Button asChild variant="ghost" size="sm">
                        <Link to="/addresses">Quản lý sổ địa chỉ</Link>
                      </Button>
                    </div>
                  </div>
                </CardHeader>
                <CardContent className="space-y-5 pt-5">
                  <div className="space-y-2.5">
                    <p className="text-xs font-semibold tracking-wide text-muted-foreground uppercase">
                      Sổ địa chỉ đã lưu
                    </p>
                    {addressesQuery.isLoading ? (
                      <div className="grid gap-2.5 sm:grid-cols-2">
                        <Skeleton className="h-20 w-full rounded-lg" />
                        <Skeleton className="h-20 w-full rounded-lg" />
                      </div>
                    ) : addressesQuery.isError ? (
                      <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-800">
                        <span>
                          {addressesQuery.error?.message ||
                            'Không thể tải sổ địa chỉ đã lưu.'}
                        </span>
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => addressesQuery.refetch()}
                          className="h-7 cursor-pointer bg-white text-xs"
                        >
                          Thử lại
                        </Button>
                      </div>
                    ) : savedAddresses.length === 0 ? (
                      <div className="rounded-lg border border-dashed border-border bg-muted/20 px-3.5 py-3 text-xs text-muted-foreground">
                        Bạn chưa có địa chỉ nào trong sổ địa chỉ. Nhấn{' '}
                        <button
                          type="button"
                          onClick={() => {
                            setAddAddressError(null)
                            setIsAddAddressOpen(true)
                          }}
                          className="font-semibold text-primary underline underline-offset-2"
                        >
                          Thêm địa chỉ mới
                        </button>{' '}
                        hoặc nhập trực tiếp thông tin giao hàng bên dưới.
                      </div>
                    ) : (
                      <div className="grid gap-2.5 sm:grid-cols-2">
                        {savedAddresses.map((addr) => {
                          const isSelected = effectiveSelectedAddressId === addr.id
                          return (
                            <button
                              key={addr.id}
                              type="button"
                              onClick={() => {
                                setSelectedAddressId(addr.id)
                                applyAddressToForm(addr)
                              }}
                              className={`flex flex-col items-start gap-1 rounded-lg border p-3 text-left text-xs transition-all cursor-pointer ${
                                isSelected
                                  ? 'border-primary bg-secondary/40 ring-1 ring-primary/30'
                                  : 'border-border/80 bg-card hover:border-primary/40 hover:bg-muted/20'
                              }`}
                            >
                              <div className="flex w-full items-center justify-between gap-2">
                                <span className="font-semibold text-foreground">
                                  {addr.recipientName} • {addr.phone}
                                </span>
                                {addr.isDefault && (
                                  <span className="inline-flex shrink-0 items-center gap-0.5 rounded-full bg-primary/10 px-2 py-0.5 text-[10px] font-semibold text-primary">
                                    <Star
                                      className="size-2.5 fill-current"
                                      aria-hidden="true"
                                    />
                                    Mặc định
                                  </span>
                                )}
                              </div>
                              <p className="line-clamp-2 text-muted-foreground">
                                {[
                                  addr.addressDetail,
                                  addr.ward,
                                  addr.district,
                                  addr.province,
                                ]
                                  .filter(Boolean)
                                  .join(', ')}
                              </p>
                            </button>
                          )
                        })}
                      </div>
                    )}
                    {savedAddresses.length > 0 && (
                      <p className="text-[11px] text-muted-foreground">
                        Chỉnh sửa các ô bên dưới chỉ áp dụng cho đơn hàng này và không làm
                        thay đổi địa chỉ đã lưu.
                      </p>
                    )}
                  </div>

                  <div className="grid gap-4 border-t border-border/60 pt-4 sm:grid-cols-2">
                  <div className="space-y-1.5">
                    <Label htmlFor="recipientName">
                      Họ tên người nhận <span className="text-destructive">*</span>
                    </Label>
                    <Input
                      id="recipientName"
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
                    <Label htmlFor="recipientPhone">
                      Số điện thoại <span className="text-destructive">*</span>
                    </Label>
                    <Input
                      id="recipientPhone"
                      placeholder="0909123456"
                      aria-invalid={Boolean(errors.recipientPhone)}
                      {...register('recipientPhone')}
                    />
                    {errors.recipientPhone && (
                      <p className="text-xs font-medium text-destructive">
                        {errors.recipientPhone.message}
                      </p>
                    )}
                  </div>

                  <div className="space-y-1.5">
                    <Label htmlFor="shippingProvince">
                      Tỉnh / Thành phố <span className="text-destructive">*</span>
                    </Label>
                    <Input
                      id="shippingProvince"
                      placeholder="TP. Hồ Chí Minh"
                      aria-invalid={Boolean(errors.shippingProvince)}
                      {...register('shippingProvince')}
                    />
                    {errors.shippingProvince && (
                      <p className="text-xs font-medium text-destructive">
                        {errors.shippingProvince.message}
                      </p>
                    )}
                  </div>

                  <div className="space-y-1.5">
                    <Label htmlFor="shippingDistrict">Quận / Huyện</Label>
                    <Input
                      id="shippingDistrict"
                      placeholder="Quận 1"
                      aria-invalid={Boolean(errors.shippingDistrict)}
                      {...register('shippingDistrict')}
                    />
                  </div>

                  <div className="space-y-1.5 sm:col-span-2">
                    <Label htmlFor="shippingWard">
                      Phường / Xã <span className="text-destructive">*</span>
                    </Label>
                    <Input
                      id="shippingWard"
                      placeholder="Phường Bến Nghé"
                      aria-invalid={Boolean(errors.shippingWard)}
                      {...register('shippingWard')}
                    />
                    {errors.shippingWard && (
                      <p className="text-xs font-medium text-destructive">
                        {errors.shippingWard.message}
                      </p>
                    )}
                  </div>

                  <div className="space-y-1.5 sm:col-span-2">
                    <Label htmlFor="shippingAddress">
                      Địa chỉ chi tiết <span className="text-destructive">*</span>
                    </Label>
                    <Input
                      id="shippingAddress"
                      placeholder="Số nhà, tên đường..."
                      aria-invalid={Boolean(errors.shippingAddress)}
                      {...register('shippingAddress')}
                    />
                    {errors.shippingAddress && (
                      <p className="text-xs font-medium text-destructive">
                        {errors.shippingAddress.message}
                      </p>
                    )}
                  </div>

                  <div className="space-y-1.5 sm:col-span-2">
                    <Label htmlFor="customerNote">Ghi chú cho đơn hàng</Label>
                    <textarea
                      id="customerNote"
                      rows={2}
                      placeholder="Ví dụ: Giao hàng giờ hành chính..."
                      className="w-full min-w-0 rounded-lg border border-input bg-transparent px-3 py-2 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                      {...register('customerNote')}
                    />
                  </div>
                  </div>
                </CardContent>
              </Card>

              {/* Selected Items Split by Store */}
              <div className="space-y-3">
                <h2 className="text-sm font-semibold text-foreground">
                  Sản phẩm đặt mua ({storeGroups.length} đơn theo cửa hàng)
                </h2>
                {storeGroups.map((group) => {
                  const storePreview = previewStoreMap.get(group.storeId)
                  const storeSubtotal = storePreview?.subtotal ?? group.subtotal
                  const storeShippingFee = storePreview?.shippingFee
                  const storeDiscountAmount = Number(storePreview?.storeDiscountAmount || 0)
                  const storePlatformDiscount = Number(storePreview?.platformDiscountAmount || 0)
                  const storeTotal = storePreview?.totalAmount
                  const selectedStoreVoucherCode = storeVoucherMap[group.storeId] || null
                  const appliedStoreVoucher = storePreview?.appliedStoreVoucher

                  return (
                    <Card key={group.storeId} className="border-border/80 shadow-sm">
                      <CardHeader className="flex flex-row items-center justify-between border-b border-border/60 bg-muted/20 py-3">
                        <div className="flex items-center gap-2 text-sm font-semibold">
                          <Store className="size-4 text-primary" aria-hidden="true" />
                          <span>{group.storeName}</span>
                        </div>
                        <span className="text-sm font-bold text-primary tabular-nums">
                          {storeTotal != null
                            ? formatCurrency(storeTotal)
                            : formatCurrency(storeSubtotal)}
                        </span>
                      </CardHeader>
                      <CardContent className="divide-y divide-border/50 py-1">
                        {group.items.map((item) => {
                          const itemImageUrl =
                            previewImageByCartItemId.get(item.id) || item.primaryImageUrl
                          return (
                            <div
                              key={item.id}
                              className="flex items-center justify-between gap-3 py-3 text-sm"
                            >
                              <div className="flex min-w-0 items-center gap-3">
                                <div className="size-12 shrink-0 overflow-hidden rounded-md border border-border bg-muted/30">
                                  {itemImageUrl ? (
                                    <img
                                      src={itemImageUrl}
                                      alt={item.productName}
                                      className="h-full w-full object-cover"
                                    />
                                  ) : (
                                    <div className="flex h-full w-full items-center justify-center text-muted-foreground/50">
                                      <Package className="size-4" aria-hidden="true" />
                                    </div>
                                  )}
                                </div>
                                <div className="min-w-0">
                                  <p className="truncate font-medium text-foreground">
                                    {item.productName}
                                  </p>
                                  <p className="text-xs text-muted-foreground">
                                    {item.variantName || item.sku} × {item.quantity}
                                  </p>
                                </div>
                              </div>
                              <span className="shrink-0 font-semibold text-foreground tabular-nums">
                                {formatCurrency(item.subtotal)}
                              </span>
                            </div>
                          )
                        })}

                        {/* Shop Voucher Bar */}
                        <div className="flex flex-wrap items-center justify-between gap-2 py-3">
                          <div className="flex min-w-0 items-center gap-2 text-xs">
                            <Ticket className="size-4 shrink-0 text-primary" aria-hidden="true" />
                            <span className="font-medium text-foreground">Voucher của Shop:</span>
                            {selectedStoreVoucherCode ? (
                              <span className="inline-flex items-center gap-1 rounded-md border border-primary/30 bg-primary/10 px-2 py-0.5 font-mono text-[11px] font-semibold text-primary">
                                {selectedStoreVoucherCode}
                                {appliedStoreVoucher && (
                                  <span className="font-sans font-medium">
                                    (-{formatCurrency(appliedStoreVoucher.discountAmount)})
                                  </span>
                                )}
                              </span>
                            ) : (
                              <span className="text-muted-foreground">Chưa chọn</span>
                            )}
                          </div>

                          <div className="flex items-center gap-1.5">
                            {selectedStoreVoucherCode && (
                              <Button
                                type="button"
                                variant="ghost"
                                size="sm"
                                onClick={() =>
                                  setStoreVoucherMap((prev) => {
                                    const next = { ...prev }
                                    delete next[group.storeId]
                                    return next
                                  })
                                }
                                aria-label={`Gỡ voucher của ${group.storeName}`}
                                className="h-8 cursor-pointer px-2 text-xs text-muted-foreground hover:text-destructive"
                              >
                                <X className="size-3.5" aria-hidden="true" />
                                Gỡ
                              </Button>
                            )}
                            <Button
                              type="button"
                              variant="outline"
                              size="sm"
                              onClick={() =>
                                setVoucherDialog({
                                  scopeType: 'STORE',
                                  storeId: group.storeId,
                                  storeName: group.storeName,
                                  subtotal: Number(storeSubtotal || 0),
                                })
                              }
                              className="h-8 cursor-pointer gap-1 px-2.5 text-xs"
                            >
                              <span>{selectedStoreVoucherCode ? 'Thay đổi' : 'Chọn Voucher'}</span>
                              <ChevronRight className="size-3.5" aria-hidden="true" />
                            </Button>
                          </div>
                        </div>

                        <div className="space-y-1.5 py-3 text-xs text-muted-foreground">
                          <div className="flex items-center justify-between">
                            <span>Tạm tính tiền hàng</span>
                            <span className="font-medium text-foreground tabular-nums">
                              {formatCurrency(storeSubtotal)}
                            </span>
                          </div>
                          {storeDiscountAmount > 0 && (
                            <div className="flex items-center justify-between">
                              <span>Giảm giá Shop Voucher</span>
                              <span className="font-medium text-emerald-700 tabular-nums">
                                -{formatCurrency(storeDiscountAmount)}
                              </span>
                            </div>
                          )}
                          {storePlatformDiscount > 0 && (
                            <div className="flex items-center justify-between">
                              <span>Phân bổ Platform Voucher</span>
                              <span className="font-medium text-emerald-700 tabular-nums">
                                -{formatCurrency(storePlatformDiscount)}
                              </span>
                            </div>
                          )}
                          <div className="flex items-center justify-between">
                            <span>Phí vận chuyển (Tiêu chuẩn)</span>
                            {previewQuery.isLoading ? (
                              <Skeleton className="h-3.5 w-16" />
                            ) : storeShippingFee != null ? (
                              <span className="font-medium text-foreground tabular-nums">
                                {formatCurrency(storeShippingFee)}
                              </span>
                            ) : (
                              <span>—</span>
                            )}
                          </div>
                          <div className="flex items-center justify-between pt-1 text-sm font-semibold text-foreground">
                            <span>Tổng đơn cửa hàng</span>
                            {previewQuery.isLoading ? (
                              <Skeleton className="h-4 w-20" />
                            ) : storeTotal != null ? (
                              <span className="text-primary tabular-nums">
                                {formatCurrency(storeTotal)}
                              </span>
                            ) : (
                              <span>—</span>
                            )}
                          </div>
                        </div>
                      </CardContent>
                    </Card>
                  )
                })}
              </div>
            </div>

            {/* Right Sticky Summary */}
            <div className="lg:col-span-5">
              <Card className="border-border/80 shadow-sm lg:sticky lg:top-24">
                <CardHeader className="border-b border-border/60 pb-4">
                  <CardTitle className="text-lg">Xác nhận thanh toán</CardTitle>
                  <CardDescription>
                    Tổng thanh toán được tính từ giá bán hiện tại trên máy chủ.
                  </CardDescription>
                </CardHeader>
                <CardContent className="space-y-4 pt-5">
                  {/* Platform Voucher Selector */}
                  <div className="rounded-xl border border-border/80 bg-muted/25 p-3">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex min-w-0 items-center gap-2 text-xs">
                        <Ticket className="size-4 shrink-0 text-primary" aria-hidden="true" />
                        <div className="min-w-0">
                          <p className="font-semibold text-foreground">Platform Voucher</p>
                          <p className="truncate text-[11px] text-muted-foreground">
                            {platformVoucherCode
                              ? preview?.appliedPlatformVoucher
                                ? `${platformVoucherCode} • Giảm ${formatCurrency(preview.appliedPlatformVoucher.discountAmount)}`
                                : `Đã chọn: ${platformVoucherCode}`
                              : 'Áp dụng cho toàn bộ đơn hàng'}
                          </p>
                        </div>
                      </div>

                      <div className="flex shrink-0 items-center gap-1">
                        {platformVoucherCode && (
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            onClick={() => setPlatformVoucherCode(null)}
                            aria-label="Gỡ Platform Voucher"
                            className="h-8 cursor-pointer px-2 text-xs text-muted-foreground hover:text-destructive"
                          >
                            <X className="size-3.5" aria-hidden="true" />
                            Gỡ
                          </Button>
                        )}
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() =>
                            setVoucherDialog({
                              scopeType: 'PLATFORM',
                              subtotal: Number(preview?.subtotal ?? rawCartSubtotal),
                            })
                          }
                          className="h-8 cursor-pointer gap-1 bg-background px-2.5 text-xs"
                        >
                          <span>{platformVoucherCode ? 'Thay đổi' : 'Chọn mã'}</span>
                          <ChevronRight className="size-3.5" aria-hidden="true" />
                        </Button>
                      </div>
                    </div>
                  </div>

                  {/* Shipping / Freeship Voucher Selector */}
                  <div className="rounded-xl border border-border/80 bg-muted/25 p-3">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex min-w-0 items-center gap-2 text-xs">
                        <Truck className="size-4 shrink-0 text-primary" aria-hidden="true" />
                        <div className="min-w-0">
                          <p className="font-semibold text-foreground">Voucher vận chuyển</p>
                          <p className="truncate text-[11px] text-muted-foreground">
                            {shippingVoucherCode
                              ? preview?.appliedShippingVoucher
                                ? `${shippingVoucherCode} • Giảm ${formatCurrency(preview.appliedShippingVoucher.discountAmount)}`
                                : `Đã chọn: ${shippingVoucherCode}`
                              : 'Giảm phí vận chuyển toàn đơn'}
                          </p>
                        </div>
                      </div>

                      <div className="flex shrink-0 items-center gap-1">
                        {shippingVoucherCode && (
                          <Button
                            type="button"
                            variant="ghost"
                            size="sm"
                            onClick={() => setShippingVoucherCode(null)}
                            aria-label="Gỡ Voucher vận chuyển"
                            className="h-8 cursor-pointer px-2 text-xs text-muted-foreground hover:text-destructive"
                          >
                            <X className="size-3.5" aria-hidden="true" />
                            Gỡ
                          </Button>
                        )}
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() =>
                            setVoucherDialog({
                              scopeType: 'SHIPPING',
                              subtotal: Number(preview?.subtotal ?? rawCartSubtotal),
                            })
                          }
                          className="h-8 cursor-pointer gap-1 bg-background px-2.5 text-xs"
                        >
                          <span>{shippingVoucherCode ? 'Thay đổi' : 'Chọn mã'}</span>
                          <ChevronRight className="size-3.5" aria-hidden="true" />
                        </Button>
                      </div>
                    </div>
                  </div>

                  {previewQuery.isError && (
                    <div
                      role="alert"
                      className="flex flex-col gap-2 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-800"
                    >
                      <div className="flex items-start gap-2 font-medium">
                        <AlertCircle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
                        <span>
                          {mapVoucherErrorMessage(
                            previewQuery.error,
                            'Không thể tính tạm tính đơn hàng. Vui lòng thử lại.',
                          )}
                        </span>
                      </div>
                      <div className="flex flex-wrap gap-2">
                        <Button
                          type="button"
                          size="sm"
                          variant="outline"
                          onClick={() => previewQuery.refetch()}
                          className="h-7 cursor-pointer gap-1 bg-white text-xs text-red-700 hover:bg-red-100"
                        >
                          <RefreshCw className="size-3" aria-hidden="true" />
                          Tải lại tạm tính
                        </Button>
                        {hasAnySelectedVoucher && (
                          <Button
                            type="button"
                            size="sm"
                            variant="outline"
                            onClick={() => {
                              setPlatformVoucherCode(null)
                              setShippingVoucherCode(null)
                              setStoreVoucherMap({})
                            }}
                            className="h-7 cursor-pointer gap-1 bg-white text-xs text-red-700 hover:bg-red-100"
                          >
                            <X className="size-3" aria-hidden="true" />
                            Gỡ tất cả voucher
                          </Button>
                        )}
                      </div>
                    </div>
                  )}

                  <div className="space-y-2.5 text-sm">
                    <div className="flex justify-between text-muted-foreground">
                      <span>Số dòng sản phẩm</span>
                      <span className="font-medium text-foreground tabular-nums">
                        {preview?.totalItems ?? selectedItems.length}
                      </span>
                    </div>
                    <div className="flex justify-between text-muted-foreground">
                      <span>Số đơn cửa hàng</span>
                      <span className="font-medium text-foreground tabular-nums">
                        {preview?.storeCount ?? storeGroups.length}
                      </span>
                    </div>
                    <div className="flex justify-between text-muted-foreground">
                      <span>Tổng tiền hàng</span>
                      {previewQuery.isLoading ? (
                        <Skeleton className="h-4 w-24" />
                      ) : preview ? (
                        <span className="font-semibold text-foreground tabular-nums">
                          {formatCurrency(preview.subtotal)}
                        </span>
                      ) : (
                        <span className="font-medium text-muted-foreground">—</span>
                      )}
                    </div>
                    <div className="flex justify-between text-muted-foreground">
                      <span>Giảm giá Shop Voucher</span>
                      {previewQuery.isLoading ? (
                        <Skeleton className="h-4 w-16" />
                      ) : preview ? (
                        <span
                          className={`font-medium tabular-nums ${
                            totalStoreDiscountFromPreview > 0
                              ? 'text-emerald-700'
                              : 'text-foreground'
                          }`}
                        >
                          {totalStoreDiscountFromPreview > 0
                            ? `-${formatCurrency(totalStoreDiscountFromPreview)}`
                            : formatCurrency(0)}
                        </span>
                      ) : (
                        <span className="font-medium text-muted-foreground">—</span>
                      )}
                    </div>
                    <div className="flex justify-between text-muted-foreground">
                      <span>Giảm giá Platform Voucher</span>
                      {previewQuery.isLoading ? (
                        <Skeleton className="h-4 w-16" />
                      ) : preview ? (
                        <span
                          className={`font-medium tabular-nums ${
                            platformDiscountFromPreview > 0
                              ? 'text-emerald-700'
                              : 'text-foreground'
                          }`}
                        >
                          {platformDiscountFromPreview > 0
                            ? `-${formatCurrency(platformDiscountFromPreview)}`
                            : formatCurrency(0)}
                        </span>
                      ) : (
                        <span className="font-medium text-muted-foreground">—</span>
                      )}
                    </div>
                    <div className="flex justify-between text-muted-foreground">
                      <span>Phí vận chuyển gốc</span>
                      {previewQuery.isLoading ? (
                        <Skeleton className="h-4 w-20" />
                      ) : preview ? (
                        <span className="font-medium text-foreground tabular-nums">
                          {formatCurrency(preview.shippingFee)}
                        </span>
                      ) : (
                        <span className="font-medium text-muted-foreground">—</span>
                      )}
                    </div>
                    <div className="flex justify-between text-muted-foreground">
                      <span>Giảm giá Freeship</span>
                      {previewQuery.isLoading ? (
                        <Skeleton className="h-4 w-16" />
                      ) : preview ? (
                        <span
                          className={`font-medium tabular-nums ${
                            shippingDiscountFromPreview > 0
                              ? 'text-emerald-700'
                              : 'text-foreground'
                          }`}
                        >
                          {shippingDiscountFromPreview > 0
                            ? `-${formatCurrency(shippingDiscountFromPreview)}`
                            : formatCurrency(0)}
                        </span>
                      ) : (
                        <span className="font-medium text-muted-foreground">—</span>
                      )}
                    </div>
                    <div className="flex justify-between border-t border-dashed border-border/70 pt-2 text-muted-foreground">
                      <span className="font-medium text-foreground">Tổng số tiền được giảm</span>
                      {previewQuery.isLoading ? (
                        <Skeleton className="h-4 w-16" />
                      ) : preview ? (
                        <span
                          className={`font-semibold tabular-nums ${
                            Number(preview.discountAmount || 0) > 0
                              ? 'text-emerald-700'
                              : 'text-foreground'
                          }`}
                        >
                          {Number(preview.discountAmount || 0) > 0
                            ? `-${formatCurrency(preview.discountAmount)}`
                            : formatCurrency(0)}
                        </span>
                      ) : (
                        <span className="font-medium text-muted-foreground">—</span>
                      )}
                    </div>
                  </div>

                  {/* Payment Method Selection */}
                  <div className="space-y-2 border-t border-border/60 pt-4">
                    <p className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
                      Phương thức thanh toán
                    </p>
                    <div className="space-y-2" role="radiogroup" aria-label="Phương thức thanh toán">
                      <button
                        type="button"
                        role="radio"
                        aria-checked={paymentMethod === 'COD'}
                        onClick={() => setPaymentMethod('COD')}
                        className={`flex w-full cursor-pointer items-start gap-3 rounded-lg border p-3 text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring ${
                          paymentMethod === 'COD'
                            ? 'border-primary bg-secondary/50 ring-1 ring-primary'
                            : 'border-border bg-background hover:bg-muted/50'
                        }`}
                      >
                        <Banknote
                          className={`mt-0.5 size-4 shrink-0 ${
                            paymentMethod === 'COD' ? 'text-primary' : 'text-muted-foreground'
                          }`}
                          aria-hidden="true"
                        />
                        <div>
                          <p className="text-sm font-semibold text-foreground">
                            Thanh toán khi nhận hàng (COD)
                          </p>
                          <p className="mt-0.5 text-xs text-muted-foreground">
                            Trả tiền mặt trực tiếp khi đơn vị vận chuyển giao hàng.
                          </p>
                        </div>
                      </button>

                      <button
                        type="button"
                        role="radio"
                        aria-checked={paymentMethod === 'VNPAY'}
                        onClick={() => setPaymentMethod('VNPAY')}
                        className={`flex w-full cursor-pointer items-start gap-3 rounded-lg border p-3 text-left transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring ${
                          paymentMethod === 'VNPAY'
                            ? 'border-primary bg-secondary/50 ring-1 ring-primary'
                            : 'border-border bg-background hover:bg-muted/50'
                        }`}
                      >
                        <CreditCard
                          className={`mt-0.5 size-4 shrink-0 ${
                            paymentMethod === 'VNPAY' ? 'text-primary' : 'text-muted-foreground'
                          }`}
                          aria-hidden="true"
                        />
                        <div>
                          <p className="text-sm font-semibold text-foreground">
                            Thanh toán trực tuyến VNPay
                          </p>
                          <p className="mt-0.5 text-xs text-muted-foreground">
                            Chuyển hướng sang cổng VNPay (QR / ATM / Thẻ). Thanh toán trong 30 phút.
                          </p>
                        </div>
                      </button>
                    </div>
                  </div>

                  <div className="flex items-baseline justify-between border-t border-border/60 pt-4">
                    <span className="text-sm font-semibold text-foreground">
                      Tổng thanh toán ({paymentMethod === 'VNPAY' ? 'VNPay' : 'COD'})
                    </span>
                    {previewQuery.isLoading ? (
                      <Skeleton className="h-7 w-28" />
                    ) : preview ? (
                      <span className="text-2xl font-bold text-primary tabular-nums">
                        {formatCurrency(preview.totalAmount)}
                      </span>
                    ) : (
                      <span className="text-lg font-semibold text-muted-foreground">
                        —
                      </span>
                    )}
                  </div>

                  <motion.div whileTap={{ scale: 0.98 }}>
                    <Button
                      type="submit"
                      disabled={
                        checkoutMutation.isPending ||
                        createVnPayMutation.isPending ||
                        !isPreviewReady
                      }
                      className="h-11 w-full cursor-pointer text-sm font-semibold shadow-xs"
                    >
                      {checkoutMutation.isPending ||
                      createVnPayMutation.isPending ||
                      isAddressSyncing ||
                      previewQuery.isFetching ? (
                        <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                      ) : paymentMethod === 'VNPAY' ? (
                        <CreditCard className="size-4" aria-hidden="true" />
                      ) : (
                        <CheckCircle2 className="size-4" aria-hidden="true" />
                      )}
                      {checkoutMutation.isPending
                        ? 'Đang tạo đơn hàng...'
                        : createVnPayMutation.isPending
                          ? 'Đang chuyển hướng sang VNPay...'
                          : isAddressSyncing || previewQuery.isFetching
                            ? 'Đang cập nhật tạm tính...'
                            : paymentMethod === 'VNPAY'
                              ? 'Đặt hàng & Thanh toán VNPay'
                              : 'Đặt hàng ngay (COD)'}
                    </Button>
                  </motion.div>

                  <div className="flex items-start gap-2 rounded-lg bg-secondary/50 p-3 text-xs text-secondary-foreground">
                    <ShieldCheck
                      className="mt-0.5 size-4 shrink-0 text-primary"
                      aria-hidden="true"
                    />
                    <span>
                      Tồn kho được giữ nguyên tử trong một giao dịch. Nếu có sản phẩm hết
                      hàng, toàn bộ đơn sẽ được hủy an toàn.
                    </span>
                  </div>
                </CardContent>
              </Card>
            </div>
          </form>
        )}
      </div>

      <AddressFormDialog
        open={isAddAddressOpen}
        isFirstAddress={savedAddresses.length === 0}
        isPending={createAddressMutation.isPending}
        errorMessage={addAddressError}
        onClose={() => {
          setIsAddAddressOpen(false)
          setAddAddressError(null)
        }}
        onSubmit={handleCreateAddressAtCheckout}
      />

      <VoucherPickerDialog
        key={`${voucherDialog?.scopeType || 'NONE'}-${voucherDialog?.storeId ?? 'ALL'}-${Boolean(voucherDialog)}`}
        open={Boolean(voucherDialog)}
        scopeType={voucherDialog?.scopeType || 'PLATFORM'}
        storeId={voucherDialog?.storeId ?? null}
        storeName={voucherDialog?.storeName || ''}
        eligibleBaseAmount={voucherDialog?.subtotal ?? 0}
        selectedCode={
          voucherDialog?.scopeType === 'STORE'
            ? storeVoucherMap[voucherDialog.storeId] || null
            : voucherDialog?.scopeType === 'SHIPPING'
              ? shippingVoucherCode
              : platformVoucherCode
        }
        onSelectCode={(code) => {
          if (voucherDialog?.scopeType === 'STORE' && voucherDialog.storeId != null) {
            setStoreVoucherMap((prev) => ({
              ...prev,
              [voucherDialog.storeId]: code,
            }))
          } else if (voucherDialog?.scopeType === 'SHIPPING') {
            setShippingVoucherCode(code)
          } else {
            setPlatformVoucherCode(code)
          }
        }}
        onClearCode={() => {
          if (voucherDialog?.scopeType === 'STORE' && voucherDialog.storeId != null) {
            setStoreVoucherMap((prev) => {
              const next = { ...prev }
              delete next[voucherDialog.storeId]
              return next
            })
          } else if (voucherDialog?.scopeType === 'SHIPPING') {
            setShippingVoucherCode(null)
          } else {
            setPlatformVoucherCode(null)
          }
        }}
        onClose={() => setVoucherDialog(null)}
      />
    </AppShell>
  )
}
