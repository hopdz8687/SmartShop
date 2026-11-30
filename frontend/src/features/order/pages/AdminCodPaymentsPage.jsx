import { useEffect, useState } from 'react'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  Banknote,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock,
  Loader2,
  RefreshCw,
  Search,
  Store,
  X,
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
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { orderApi } from '@/features/order/api/orderApi'
import { PaymentStatusBadge } from '@/features/order/components/OrderStatusBadge'
import { adminMarkCodNoteSchema } from '@/features/order/schemas/paymentSchema'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'

function ConfirmCodDialog({ payment, isPending, errorMessage, onClose, onConfirm }) {
  const {
    register,
    handleSubmit,
    control,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(adminMarkCodNoteSchema),
    defaultValues: { note: '' },
  })

  const noteValue = useWatch({ control, name: 'note' }) || ''

  useEffect(() => {
    reset({ note: '' })
  }, [payment, reset])

  useEffect(() => {
    if (!payment) return undefined
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !isPending) onClose()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [payment, isPending, onClose])

  return (
    <AnimatePresence>
      {payment && (
        <div
          className="fixed inset-0 z-50 flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="confirm-cod-title"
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
            className="relative z-10 w-full max-w-md rounded-xl border border-border bg-card p-6 shadow-xl"
          >
            <div className="flex items-start justify-between gap-3">
              <div className="flex items-start gap-3">
                <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-secondary text-primary">
                  <Banknote className="size-5" aria-hidden="true" />
                </span>
                <div>
                  <h2
                    id="confirm-cod-title"
                    className="text-lg font-semibold text-foreground"
                  >
                    Xác nhận đã thu COD
                  </h2>
                  <p className="mt-0.5 text-xs text-muted-foreground">
                    Đơn{' '}
                    <span className="font-mono font-semibold text-foreground">
                      {payment.sellerOrderCode}
                    </span>{' '}
                    sẽ được đánh dấu đã thanh toán (PAID).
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

            <div className="mt-4 space-y-2 rounded-lg border border-border/80 bg-muted/30 p-3.5 text-xs">
              <div className="flex justify-between gap-2">
                <span className="text-muted-foreground">Cửa hàng:</span>
                <span className="font-medium text-foreground">{payment.storeName}</span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-muted-foreground">Khách hàng:</span>
                <span className="font-medium text-foreground">
                  {payment.recipientName} • {payment.recipientPhone}
                </span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-muted-foreground">Số tiền thu:</span>
                <span className="font-semibold text-primary tabular-nums">
                  {formatCurrency(payment.amount)}
                </span>
              </div>
              <div className="flex justify-between gap-2">
                <span className="text-muted-foreground">Thời gian giao:</span>
                <span className="text-foreground tabular-nums">
                  {formatDateTime(payment.deliveredAt)}
                </span>
              </div>
            </div>

            <form
              onSubmit={handleSubmit((vals) => {
                if (isPending) return
                onConfirm(payment, vals.note)
              })}
              className="mt-4 space-y-4"
              noValidate
            >
              <div className="space-y-1.5">
                <div className="flex items-center justify-between gap-2">
                  <Label htmlFor="cod-dialog-note">Ghi chú thu tiền (tùy chọn)</Label>
                  <span className="text-xs text-muted-foreground tabular-nums">
                    {noteValue.length}/1000
                  </span>
                </div>
                <textarea
                  id="cod-dialog-note"
                  rows={3}
                  maxLength={1000}
                  placeholder="Ví dụ: Đã thu đủ tiền mặt từ đơn vị vận chuyển"
                  disabled={isPending}
                  aria-invalid={Boolean(errors.note)}
                  aria-describedby={errors.note ? 'cod-dialog-note-error' : undefined}
                  className="flex w-full rounded-md border border-input bg-transparent px-3 py-2 text-sm shadow-xs transition-[color,box-shadow] placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-50 aria-invalid:border-destructive aria-invalid:ring-destructive/20"
                  {...register('note')}
                />
                {errors.note && (
                  <p
                    id="cod-dialog-note-error"
                    className="text-xs font-medium text-destructive"
                  >
                    {errors.note.message}
                  </p>
                )}
              </div>

              {errorMessage && (
                <Alert
                  variant="destructive"
                  className="border-red-200 bg-red-50 text-red-800"
                >
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription className="text-xs text-current/90">
                    {errorMessage}
                  </AlertDescription>
                </Alert>
              )}

              <div className="flex flex-wrap justify-end gap-2">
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
                  {isPending ? (
                    <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  ) : (
                    <CheckCircle2 className="size-4" aria-hidden="true" />
                  )}
                  {isPending ? 'Đang xác nhận...' : 'Xác nhận đã thu COD'}
                </Button>
              </div>
            </form>
          </motion.div>
        </div>
      )}
    </AnimatePresence>
  )
}

export function AdminCodPaymentsPage() {
  const queryClient = useQueryClient()
  const [page, setPage] = useState(0)
  const [searchInput, setSearchInput] = useState('')
  const [keyword, setKeyword] = useState('')
  const [selectedPayment, setSelectedPayment] = useState(null)
  const [dialogError, setDialogError] = useState(null)
  const [feedback, setFeedback] = useState(null)

  const paymentsQuery = useQuery({
    queryKey: ['admin-pending-payments', { page, size: 10, keyword }],
    queryFn: () => orderApi.getAdminPendingCodPayments({ page, size: 10, keyword }),
  })

  const markPaidMutation = useMutation({
    mutationFn: ({ payment, note }) => {
      const trimmedNote = note?.trim()
      const payload = trimmedNote ? { note: trimmedNote } : {}
      return orderApi.markPaymentPaid(payment.id, payload)
    },
    onMutate: () => {
      setDialogError(null)
      setFeedback(null)
    },
    onSuccess: (res, variables) => {
      const updated = res.data
      setSelectedPayment(null)
      setFeedback({
        type: 'success',
        message: `Đã xác nhận thu ${formatCurrency(updated.amount)} COD cho đơn ${variables.payment.sellerOrderCode} (Người xác nhận: ${updated.collectedBy || 'Admin'}).`,
      })
      queryClient.invalidateQueries({ queryKey: ['admin-pending-payments'] })
    },
    onError: (err) => {
      setDialogError(
        err?.message || 'Không thể xác nhận đã thu tiền COD cho giao dịch này.',
      )
    },
  })

  const pageData = paymentsQuery.data?.data
  const items = pageData?.content || []
  const totalPages = pageData?.totalPages ?? 0
  const totalElements = pageData?.totalElements ?? 0

  const handleSearchSubmit = (e) => {
    e.preventDefault()
    setPage(0)
    setKeyword(searchInput.trim())
  }

  const handleClearSearch = () => {
    setSearchInput('')
    setKeyword('')
    setPage(0)
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div className="flex items-start gap-3">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-secondary text-primary">
              <Banknote className="size-5" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-2xl font-bold tracking-tight text-foreground">
                Quản lý thu tiền COD (Admin)
              </h1>
              <p className="mt-0.5 text-sm text-muted-foreground">
                Danh sách các khoản thanh toán COD chờ thu tiền từ đơn hàng đã giao thành
                công (DELIVERED).
              </p>
            </div>
          </div>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => paymentsQuery.refetch()}
            disabled={paymentsQuery.isFetching}
            className="cursor-pointer gap-1.5"
          >
            <RefreshCw
              className={`size-4 ${paymentsQuery.isFetching ? 'animate-spin' : ''}`}
              aria-hidden="true"
            />
            Làm mới
          </Button>
        </div>

        <AnimatePresence>
          {feedback && (
            <motion.div
              initial={{ opacity: 0, y: -6 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.18 }}
            >
              <Alert className="border-green-200 bg-green-50 text-green-800">
                <CheckCircle2 className="size-4" aria-hidden="true" />
                <AlertTitle>Xác nhận thu COD thành công</AlertTitle>
                <AlertDescription className="text-current/90">
                  {feedback.message}
                </AlertDescription>
              </Alert>
            </motion.div>
          )}
        </AnimatePresence>

        <Card className="border-border/80 shadow-sm">
          <CardHeader className="border-b border-border/60">
            <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex items-center gap-2.5">
                <span className="flex size-9 shrink-0 items-center justify-center rounded-lg bg-secondary text-primary">
                  <Banknote className="size-5" aria-hidden="true" />
                </span>
                <div>
                  <CardTitle className="text-lg">COD chờ thu tiền</CardTitle>
                  <CardDescription>
                    {paymentsQuery.isLoading
                      ? 'Đang tải danh sách...'
                      : `${totalElements} khoản thanh toán chờ xác nhận`}
                  </CardDescription>
                </div>
              </div>

              <form
                onSubmit={handleSearchSubmit}
                className="flex w-full items-center gap-2 sm:w-auto"
              >
                <div className="relative flex-1 sm:w-64">
                  <Search
                    className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
                    aria-hidden="true"
                  />
                  <Input
                    value={searchInput}
                    onChange={(e) => setSearchInput(e.target.value)}
                    placeholder="Tìm theo mã đơn..."
                    aria-label="Tìm theo mã đơn"
                    className="pl-9 pr-8"
                  />
                  {searchInput && (
                    <button
                      type="button"
                      onClick={handleClearSearch}
                      aria-label="Xóa từ khóa tìm kiếm"
                      className="absolute top-1/2 right-2.5 -translate-y-1/2 text-muted-foreground hover:text-foreground"
                    >
                      <X className="size-3.5" aria-hidden="true" />
                    </button>
                  )}
                </div>
                <Button type="submit" variant="secondary" className="cursor-pointer">
                  Tìm
                </Button>
              </form>
            </div>
          </CardHeader>

          <CardContent className="pt-4">
            {paymentsQuery.isLoading ? (
              <div className="space-y-3">
                {[1, 2, 3].map((i) => (
                  <div
                    key={i}
                    className="space-y-2 rounded-xl border border-border/70 p-4"
                  >
                    <div className="flex items-center justify-between">
                      <Skeleton className="h-5 w-44" />
                      <Skeleton className="h-8 w-40" />
                    </div>
                    <Skeleton className="h-4 w-3/4" />
                    <Skeleton className="h-4 w-1/2" />
                  </div>
                ))}
              </div>
            ) : paymentsQuery.isError ? (
              <Alert
                variant="destructive"
                className="border-red-200 bg-red-50 text-red-800"
              >
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertTitle>Không thể tải danh sách COD chờ thu</AlertTitle>
                <AlertDescription className="mt-1 flex flex-wrap items-center justify-between gap-3 text-current/90">
                  <span>
                    {paymentsQuery.error?.message ||
                      'Đã xảy ra lỗi khi tải danh sách thanh toán COD.'}
                  </span>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => paymentsQuery.refetch()}
                    className="cursor-pointer bg-white"
                  >
                    Thử lại
                  </Button>
                </AlertDescription>
              </Alert>
            ) : items.length === 0 ? (
              <div className="flex flex-col items-center justify-center gap-2 py-12 text-center">
                <span className="flex size-12 items-center justify-center rounded-full bg-secondary text-primary">
                  <Banknote className="size-6" aria-hidden="true" />
                </span>
                <p className="text-sm font-medium text-foreground">
                  {keyword
                    ? `Không tìm thấy khoản COD chờ thu khớp với "${keyword}"`
                    : 'Không có khoản thanh toán COD nào đang chờ thu'}
                </p>
                <p className="max-w-sm text-xs text-muted-foreground">
                  {keyword
                    ? 'Thử xóa bộ lọc tìm kiếm hoặc kiểm tra lại mã Seller Order.'
                    : 'Các đơn hàng COD sau khi xác nhận đã giao (DELIVERED) sẽ xuất hiện tại đây.'}
                </p>
              </div>
            ) : (
              <div className="space-y-3">
                {items.map((item) => (
                  <div
                    key={item.id}
                    className="flex flex-col justify-between gap-4 rounded-xl border border-border/80 bg-card p-4 transition-colors hover:border-primary/30 sm:flex-row sm:items-center"
                  >
                    <div className="min-w-0 flex-1 space-y-2">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono text-sm font-semibold text-primary">
                          {item.sellerOrderCode}
                        </span>
                        <PaymentStatusBadge status={item.paymentStatus} />
                      </div>

                      <div className="grid gap-1.5 text-xs text-muted-foreground sm:grid-cols-2">
                        <p className="flex items-center gap-1.5">
                          <Store className="size-3.5 shrink-0 text-primary" aria-hidden="true" />
                          <span className="truncate font-medium text-foreground">
                            {item.storeName}
                          </span>
                        </p>
                        <p>
                          Khách hàng:{' '}
                          <span className="font-medium text-foreground">
                            {item.recipientName}
                          </span>{' '}
                          • {item.recipientPhone}
                        </p>
                        <p>
                          Số tiền cần thu:{' '}
                          <span className="font-semibold text-primary tabular-nums">
                            {formatCurrency(item.amount)}
                          </span>
                        </p>
                        <p className="flex items-center gap-1.5 tabular-nums">
                          <Clock className="size-3.5 shrink-0" aria-hidden="true" />
                          Giao lúc: {formatDateTime(item.deliveredAt)}
                        </p>
                      </div>
                    </div>

                    <div className="flex shrink-0 items-center justify-end">
                      <Button
                        type="button"
                        onClick={() => {
                          setDialogError(null)
                          setSelectedPayment(item)
                        }}
                        className="w-full cursor-pointer font-semibold sm:w-auto"
                      >
                        <CheckCircle2 className="size-4" aria-hidden="true" />
                        Xác nhận đã thu COD
                      </Button>
                    </div>
                  </div>
                ))}
              </div>
            )}

            {totalPages > 1 && (
              <div className="mt-5 flex flex-wrap items-center justify-between gap-3 border-t border-border/60 pt-4 text-xs text-muted-foreground">
                <span className="tabular-nums">
                  Trang {page + 1} / {totalPages} ({totalElements} giao dịch)
                </span>
                <div className="flex items-center gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={page === 0 || paymentsQuery.isFetching}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    className="cursor-pointer"
                  >
                    <ChevronLeft className="size-4" aria-hidden="true" />
                    Trước
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={page + 1 >= totalPages || paymentsQuery.isFetching}
                    onClick={() => setPage((p) => p + 1)}
                    className="cursor-pointer"
                  >
                    Sau
                    <ChevronRight className="size-4" aria-hidden="true" />
                  </Button>
                </div>
              </div>
            )}
          </CardContent>
        </Card>
      </div>

      <ConfirmCodDialog
        payment={selectedPayment}
        isPending={markPaidMutation.isPending}
        errorMessage={dialogError}
        onClose={() => {
          setDialogError(null)
          setSelectedPayment(null)
        }}
        onConfirm={(payment, note) => markPaidMutation.mutate({ payment, note })}
      />
    </AppShell>
  )
}
