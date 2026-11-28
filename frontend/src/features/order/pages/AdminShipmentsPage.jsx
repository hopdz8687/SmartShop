import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  CheckCircle2,
  Loader2,
  PackageCheck,
  Truck,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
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
import { orderApi } from '@/features/order/api/orderApi'
import {
  OrderStatusBadge,
  ShipmentStatusBadge,
} from '@/features/order/components/OrderStatusBadge'
import { adminDeliverSchema } from '@/features/order/schemas/shipmentSchema'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

export function AdminShipmentsPage() {
  const [feedback, setFeedback] = useState(null)
  const [confirmedHistory, setConfirmedHistory] = useState([])

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(adminDeliverSchema),
    defaultValues: { shipmentId: '' },
  })

  const deliverMutation = useMutation({
    mutationFn: (values) =>
      orderApi.confirmShipmentDelivered(Number(values.shipmentId.trim())),
    onMutate: () => setFeedback(null),
    onSuccess: (res) => {
      const shipment = res.data
      setFeedback({
        type: 'success',
        message: `Đã xác nhận giao thành công Shipment #${shipment.id} (Đơn ${shipment.sellerOrderCode}).`,
      })
      setConfirmedHistory((prev) => [
        shipment,
        ...prev.filter((item) => item.id !== shipment.id),
      ])
      reset({ shipmentId: '' })
    },
    onError: (err) => {
      setFeedback({
        type: 'error',
        message: err?.message || 'Không thể xác nhận giao hàng cho Shipment này.',
      })
    },
  })

  return (
    <AppShell>
      <div className="space-y-6">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-foreground">
            Xác nhận giao hàng (Admin)
          </h1>
          <p className="mt-1 text-sm text-muted-foreground">
            Nhập mã Shipment để xác nhận giao hàng thành công, đồng bộ trạng thái Seller
            Order và Order tổng sang DELIVERED.
          </p>
        </div>

        <AnimatePresence>
          {feedback && (
            <motion.div
              initial={{ opacity: 0, y: -6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.18 }}
            >
              <Alert
                variant={feedback.type === 'error' ? 'destructive' : 'default'}
                className={
                  feedback.type === 'success'
                    ? 'border-green-200 bg-green-50 text-green-800'
                    : 'border-red-200 bg-red-50 text-red-800'
                }
              >
                {feedback.type === 'success' ? (
                  <CheckCircle2 className="size-4" aria-hidden="true" />
                ) : (
                  <AlertCircle className="size-4" aria-hidden="true" />
                )}
                <AlertTitle>
                  {feedback.type === 'success' ? 'Xác nhận thành công' : 'Không thể xác nhận'}
                </AlertTitle>
                <AlertDescription className="text-current/90">
                  {feedback.message}
                </AlertDescription>
              </Alert>
            </motion.div>
          )}
        </AnimatePresence>

        <div className="grid gap-6 lg:grid-cols-12">
          <Card className="border-border/80 shadow-sm lg:col-span-5">
            <CardHeader className="border-b border-border/60">
              <div className="flex items-center gap-2">
                <Truck className="size-5 text-primary" aria-hidden="true" />
                <div>
                  <CardTitle className="text-lg">Xác nhận giao thành công</CardTitle>
                  <CardDescription>
                    Áp dụng cho Shipment đang vận chuyển và đơn chưa bị hủy.
                  </CardDescription>
                </div>
              </div>
            </CardHeader>
            <CardContent className="pt-5">
              <form
                onSubmit={handleSubmit((vals) => deliverMutation.mutate(vals))}
                className="space-y-4"
                noValidate
              >
                <div className="space-y-1.5">
                  <Label htmlFor="shipmentId">
                    Shipment ID <span className="text-destructive">*</span>
                  </Label>
                  <Input
                    id="shipmentId"
                    placeholder="Ví dụ: 1"
                    aria-invalid={Boolean(errors.shipmentId)}
                    {...register('shipmentId')}
                  />
                  {errors.shipmentId && (
                    <p className="text-xs font-medium text-destructive">
                      {errors.shipmentId.message}
                    </p>
                  )}
                </div>

                <motion.div whileTap={{ scale: 0.98 }}>
                  <Button
                    type="submit"
                    disabled={deliverMutation.isPending}
                    className="h-10 w-full cursor-pointer font-semibold shadow-xs"
                  >
                    {deliverMutation.isPending ? (
                      <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                    ) : (
                      <PackageCheck className="size-4" aria-hidden="true" />
                    )}
                    Xác nhận đã giao (DELIVERED)
                  </Button>
                </motion.div>
              </form>
            </CardContent>
          </Card>

          <Card className="border-border/80 shadow-sm lg:col-span-7">
            <CardHeader className="border-b border-border/60">
              <CardTitle className="text-lg">Kết quả vừa xác nhận</CardTitle>
              <CardDescription>
                Các Shipment đã được xác nhận giao thành công trong phiên làm việc này.
              </CardDescription>
            </CardHeader>
            <CardContent className="pt-4">
              {confirmedHistory.length === 0 ? (
                <div className="flex flex-col items-center justify-center gap-2 py-10 text-center">
                  <span className="flex size-12 items-center justify-center rounded-full bg-secondary text-primary">
                    <PackageCheck className="size-6" aria-hidden="true" />
                  </span>
                  <p className="text-sm font-medium text-foreground">
                    Chưa có Shipment nào được xác nhận
                  </p>
                  <p className="max-w-xs text-xs text-muted-foreground">
                    Nhập Shipment ID từ chi tiết đơn hàng của Seller để xác nhận giao thành
                    công.
                  </p>
                </div>
              ) : (
                <div className="space-y-3">
                  {confirmedHistory.map((item) => (
                    <motion.div
                      key={item.id}
                      initial={{ opacity: 0, y: 6 }}
                      animate={{ opacity: 1, y: 0 }}
                      className="space-y-2 rounded-lg border border-border/80 bg-muted/20 p-4 text-sm"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <span className="font-mono font-semibold text-primary">
                          Shipment #{item.id} • {item.sellerOrderCode}
                        </span>
                        <div className="flex flex-wrap gap-1.5">
                          <ShipmentStatusBadge status={item.shipmentStatus} />
                          <OrderStatusBadge status={item.sellerOrderStatus} />
                        </div>
                      </div>
                      <div className="grid gap-1 text-xs text-muted-foreground sm:grid-cols-2">
                        <p>
                          Mã vận đơn:{' '}
                          <span className="font-mono text-foreground">
                            {item.trackingCode || 'Không có'}
                          </span>
                        </p>
                        <p>
                          ĐVVC: <span className="text-foreground">{item.providerName || 'Tự giao'}</span>
                        </p>
                        <p>Gửi lúc: {formatDateTime(item.shippedAt)}</p>
                        <p>Giao lúc: {formatDateTime(item.deliveredAt)}</p>
                      </div>
                    </motion.div>
                  ))}
                </div>
              )}
            </CardContent>
          </Card>
        </div>
      </div>
    </AppShell>
  )
}
