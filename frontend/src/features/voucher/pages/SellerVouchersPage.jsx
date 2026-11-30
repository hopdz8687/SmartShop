import { useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import {
  AlertCircle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Edit3,
  Eye,
  Plus,
  Power,
  RefreshCw,
  Search,
  Ticket,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'
import { formatDateTime } from '@/features/store/components/StoreStatusBadge'
import { SellerVoucherDetailDialog } from '@/features/voucher/components/SellerVoucherDetailDialog'
import { SellerVoucherFormDialog } from '@/features/voucher/components/SellerVoucherFormDialog'
import { SellerVoucherStatusBadge } from '@/features/voucher/components/SellerVoucherStatusBadge'
import { SellerVoucherStatusDialog } from '@/features/voucher/components/SellerVoucherStatusDialog'
import {
  useCreateSellerVoucherMutation,
  useSellerVouchersQuery,
  useUpdateSellerVoucherMutation,
  useUpdateSellerVoucherStatusMutation,
} from '@/features/voucher/hooks/useVouchers'
import {
  formatVoucherBenefit,
  mapVoucherErrorMessage,
} from '@/features/voucher/utils/voucherFormatters'

const STATUS_FILTERS = [
  { value: '', label: 'Tất cả' },
  { value: 'ACTIVE', label: 'ACTIVE' },
  { value: 'INACTIVE', label: 'INACTIVE' },
]

export function SellerVouchersPage() {
  const [statusFilter, setStatusFilter] = useState('')
  const [searchInput, setSearchInput] = useState('')
  const [appliedKeyword, setAppliedKeyword] = useState('')
  const [page, setPage] = useState(0)
  const [feedback, setFeedback] = useState(null)

  // Dialog states
  const [formState, setFormState] = useState({ open: false, voucherId: null, error: null })
  const [detailVoucherId, setDetailVoucherId] = useState(null)
  const [statusTarget, setStatusTarget] = useState(null)
  const [statusError, setStatusError] = useState(null)

  const vouchersQuery = useSellerVouchersQuery({
    status: statusFilter,
    keyword: appliedKeyword,
    page,
    size: 10,
  })

  const createMutation = useCreateSellerVoucherMutation()
  const updateMutation = useUpdateSellerVoucherMutation()
  const toggleStatusMutation = useUpdateSellerVoucherStatusMutation()

  const pageData = vouchersQuery.data
  const vouchers = pageData?.content || []
  const totalPages = pageData?.totalPages || 0
  const totalElements = pageData?.totalElements || 0

  const handleSearchSubmit = (event) => {
    event.preventDefault()
    setAppliedKeyword(searchInput.trim())
    setPage(0)
  }

  const handleClearSearch = () => {
    setSearchInput('')
    setAppliedKeyword('')
    setPage(0)
  }

  const handleOpenCreate = () => {
    setFeedback(null)
    setFormState({ open: true, voucherId: null, error: null })
  }

  const handleOpenEdit = (voucher) => {
    setFeedback(null)
    setDetailVoucherId(null)
    setFormState({ open: true, voucherId: voucher.id, error: null })
  }

  const handleOpenStatusToggle = (voucher) => {
    setFeedback(null)
    setDetailVoucherId(null)
    setStatusError(null)
    setStatusTarget(voucher)
  }

  const handleFormSubmit = (payload) => {
    setFormState((prev) => ({ ...prev, error: null }))
    if (formState.voucherId) {
      updateMutation.mutate(
        { id: formState.voucherId, payload },
        {
          onSuccess: (res) => {
            setFormState({ open: false, voucherId: null, error: null })
            setFeedback({
              type: 'success',
              message: `Đã cập nhật voucher ${res?.data?.code || ''}.`,
            })
          },
          onError: (err) => {
            setFormState((prev) => ({
              ...prev,
              error: mapVoucherErrorMessage(err, 'Không thể cập nhật voucher.'),
            }))
          },
        },
      )
    } else {
      createMutation.mutate(payload, {
        onSuccess: (res) => {
          setFormState({ open: false, voucherId: null, error: null })
          setFeedback({
            type: 'success',
            message: `Đã tạo Shop Voucher ${res?.data?.code || ''} thành công.`,
          })
          setPage(0)
        },
        onError: (err) => {
          setFormState((prev) => ({
            ...prev,
            error: mapVoucherErrorMessage(err, 'Không thể tạo voucher mới.'),
          }))
        },
      })
    }
  }

  const handleConfirmToggleStatus = (id, nextStatus) => {
    if (toggleStatusMutation.isPending) return
    setStatusError(null)
    toggleStatusMutation.mutate(
      { id, status: nextStatus },
      {
        onSuccess: (res) => {
          setStatusTarget(null)
          setFeedback({
            type: 'success',
            message: `Voucher ${res?.data?.code || ''} đã chuyển sang trạng thái ${nextStatus}.`,
          })
        },
        onError: (err) => {
          setStatusError(mapVoucherErrorMessage(err, 'Không thể cập nhật trạng thái voucher.'))
        },
      },
    )
  }

  const isMutatingForm = createMutation.isPending || updateMutation.isPending

  return (
    <AppShell>
      <div className="space-y-6">
        {/* Header */}
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-foreground">
              Quản lý Voucher cửa hàng
            </h1>
            <p className="mt-1 text-sm text-muted-foreground">
              Tạo và quản lý mã giảm giá riêng cho cửa hàng của bạn (Shop Voucher).
            </p>
          </div>
          <Button type="button" onClick={handleOpenCreate} className="cursor-pointer gap-1.5 self-start sm:self-auto">
            <Plus className="size-4" aria-hidden="true" />
            Tạo Voucher mới
          </Button>
        </div>

        {/* Feedback Banner */}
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
                    ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                    : undefined
                }
              >
                {feedback.type === 'success' ? (
                  <CheckCircle2 className="size-4" aria-hidden="true" />
                ) : (
                  <AlertCircle className="size-4" aria-hidden="true" />
                )}
                <AlertTitle>
                  {feedback.type === 'success' ? 'Thành công' : 'Có lỗi xảy ra'}
                </AlertTitle>
                <AlertDescription>{feedback.message}</AlertDescription>
              </Alert>
            </motion.div>
          )}
        </AnimatePresence>

        {/* Filters */}
        <Card className="border-border/80 shadow-xs">
          <CardContent className="flex flex-col gap-3 pt-5 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Lọc trạng thái voucher">
              {STATUS_FILTERS.map((item) => {
                const active = statusFilter === item.value
                return (
                  <button
                    key={item.value || 'ALL'}
                    type="button"
                    onClick={() => {
                      setStatusFilter(item.value)
                      setPage(0)
                    }}
                    className={`min-h-[36px] cursor-pointer rounded-lg px-3 py-1.5 text-xs font-semibold transition-colors ${
                      active
                        ? 'bg-primary text-primary-foreground shadow-2xs'
                        : 'bg-muted/60 text-muted-foreground hover:bg-muted hover:text-foreground'
                    }`}
                  >
                    {item.label}
                  </button>
                )
              })}
            </div>

            <form onSubmit={handleSearchSubmit} className="flex w-full items-center gap-2 sm:w-auto">
              <div className="relative flex-1 sm:w-64">
                <Search
                  className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
                  aria-hidden="true"
                />
                <Input
                  value={searchInput}
                  onChange={(e) => setSearchInput(e.target.value)}
                  placeholder="Tìm theo mã hoặc tên..."
                  aria-label="Tìm theo mã hoặc tên voucher"
                  className="h-9 pl-9 pr-8 text-sm"
                />
                {searchInput && (
                  <button
                    type="button"
                    onClick={handleClearSearch}
                    aria-label="Xóa từ khóa tìm kiếm"
                    className="absolute top-1/2 right-2 -translate-y-1/2 cursor-pointer rounded p-0.5 text-muted-foreground hover:text-foreground"
                  >
                    <X className="size-3.5" aria-hidden="true" />
                  </button>
                )}
              </div>
              <Button type="submit" size="sm" variant="outline" className="h-9 cursor-pointer">
                Tìm
              </Button>
            </form>
          </CardContent>
        </Card>

        {/* Content */}
        {vouchersQuery.isLoading ? (
          <div className="space-y-3" aria-busy="true" aria-label="Đang tải danh sách voucher">
            <Skeleton className="h-16 w-full rounded-xl" />
            <Skeleton className="h-16 w-full rounded-xl" />
            <Skeleton className="h-16 w-full rounded-xl" />
          </div>
        ) : vouchersQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải danh sách voucher</AlertTitle>
            <AlertDescription className="mt-1 flex flex-wrap items-center justify-between gap-2">
              <span>{vouchersQuery.error?.message || 'Vui lòng thử lại sau.'}</span>
              <Button
                type="button"
                size="sm"
                variant="outline"
                onClick={() => vouchersQuery.refetch()}
                className="cursor-pointer gap-1.5 bg-white text-xs text-destructive"
              >
                <RefreshCw className="size-3.5" aria-hidden="true" />
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : vouchers.length === 0 ? (
          <Card className="border-border/80 shadow-xs">
            <CardContent className="flex flex-col items-center justify-center gap-3 py-14 text-center">
              <span className="flex size-12 items-center justify-center rounded-full bg-secondary text-primary">
                <Ticket className="size-6" aria-hidden="true" />
              </span>
              <div>
                <h2 className="font-semibold text-foreground">
                  {appliedKeyword || statusFilter
                    ? 'Không tìm thấy voucher phù hợp'
                    : 'Cửa hàng chưa có Shop Voucher nào'}
                </h2>
                <p className="mt-1 text-sm text-muted-foreground">
                  {appliedKeyword || statusFilter
                    ? 'Thử thay đổi bộ lọc trạng thái hoặc từ khóa tìm kiếm.'
                    : 'Tạo mã giảm giá đầu tiên để thu hút khách hàng mua sắm tại cửa hàng.'}
                </p>
              </div>
              {appliedKeyword || statusFilter ? (
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  onClick={() => {
                    setStatusFilter('')
                    handleClearSearch()
                  }}
                  className="cursor-pointer"
                >
                  Đặt lại bộ lọc
                </Button>
              ) : (
                <Button type="button" size="sm" onClick={handleOpenCreate} className="cursor-pointer gap-1.5">
                  <Plus className="size-4" aria-hidden="true" />
                  Tạo Voucher đầu tiên
                </Button>
              )}
            </CardContent>
          </Card>
        ) : (
          <div className="space-y-4">
            {/* Desktop Table */}
            <Card className="hidden overflow-hidden border-border/80 shadow-xs lg:block">
              <CardHeader className="border-b border-border/60 py-3.5">
                <CardTitle className="text-sm font-semibold text-muted-foreground">
                  Tổng cộng {totalElements} voucher
                </CardTitle>
              </CardHeader>
              <div className="overflow-x-auto">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-border/60 bg-muted/30 text-xs font-semibold text-muted-foreground uppercase">
                    <tr>
                      <th className="px-4 py-3">Mã / Tên</th>
                      <th className="px-4 py-3">Giảm giá</th>
                      <th className="px-4 py-3">Đơn tối thiểu</th>
                      <th className="px-4 py-3">Lượt dùng</th>
                      <th className="px-4 py-3">Thời gian hiệu lực</th>
                      <th className="px-4 py-3">Trạng thái</th>
                      <th className="px-4 py-3 text-right">Thao tác</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-border/50">
                    {vouchers.map((voucher) => (
                      <tr key={voucher.id} className="transition-colors hover:bg-muted/20">
                        <td className="px-4 py-3.5">
                          <div className="space-y-0.5">
                            <span className="inline-block rounded border border-border bg-muted px-2 py-0.5 font-mono text-xs font-bold text-foreground">
                              {voucher.code}
                            </span>
                            <p className="max-w-[220px] truncate font-medium text-foreground">
                              {voucher.name}
                            </p>
                          </div>
                        </td>
                        <td className="px-4 py-3.5">
                          <p className="font-semibold text-primary">
                            {formatVoucherBenefit(voucher)}
                          </p>
                          <p className="text-[11px] text-muted-foreground">
                            {voucher.discountType === 'PERCENTAGE' ? 'Phần trăm' : 'Cố định'}
                          </p>
                        </td>
                        <td className="px-4 py-3.5 font-medium text-foreground tabular-nums">
                          {formatCurrency(voucher.minOrderAmount)}
                        </td>
                        <td className="px-4 py-3.5 tabular-nums">
                          <span className="font-semibold text-foreground">
                            {voucher.usedCount ?? 0}
                          </span>
                          <span className="text-muted-foreground">
                            {' / '}
                            {voucher.usageLimit != null ? voucher.usageLimit : '∞'}
                          </span>
                        </td>
                        <td className="px-4 py-3.5 text-xs text-muted-foreground tabular-nums">
                          <div>Từ: {formatDateTime(voucher.startAt)}</div>
                          <div>Đến: {formatDateTime(voucher.endAt)}</div>
                        </td>
                        <td className="px-4 py-3.5">
                          <SellerVoucherStatusBadge voucher={voucher} />
                        </td>
                        <td className="px-4 py-3.5 text-right">
                          <div className="inline-flex items-center justify-end gap-1.5">
                            <Button
                              type="button"
                              size="sm"
                              variant="ghost"
                              onClick={() => setDetailVoucherId(voucher.id)}
                              aria-label={`Xem chi tiết ${voucher.code}`}
                              className="h-8 cursor-pointer px-2 text-xs"
                            >
                              <Eye className="size-3.5" aria-hidden="true" />
                              Chi tiết
                            </Button>
                            <Button
                              type="button"
                              size="sm"
                              variant="outline"
                              onClick={() => handleOpenEdit(voucher)}
                              aria-label={`Chỉnh sửa ${voucher.code}`}
                              className="h-8 cursor-pointer px-2.5 text-xs"
                            >
                              <Edit3 className="size-3.5" aria-hidden="true" />
                              Sửa
                            </Button>
                            <Button
                              type="button"
                              size="sm"
                              variant="outline"
                              disabled={toggleStatusMutation.isPending}
                              onClick={() => handleOpenStatusToggle(voucher)}
                              aria-label={`${voucher.status === 'ACTIVE' ? 'Tắt' : 'Bật'} ${voucher.code}`}
                              className="h-8 cursor-pointer px-2.5 text-xs"
                            >
                              <Power className="size-3.5" aria-hidden="true" />
                              {voucher.status === 'ACTIVE' ? 'Tắt' : 'Bật'}
                            </Button>
                          </div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </Card>

            {/* Mobile / Tablet Cards */}
            <div className="space-y-3 lg:hidden">
              {vouchers.map((voucher) => (
                <Card key={voucher.id} className="border-border/80 shadow-xs">
                  <CardContent className="space-y-3 pt-4">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div className="min-w-0 space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <span className="rounded border border-border bg-muted px-2 py-0.5 font-mono text-xs font-bold text-foreground">
                            {voucher.code}
                          </span>
                          <SellerVoucherStatusBadge voucher={voucher} />
                        </div>
                        <p className="font-semibold text-foreground">{voucher.name}</p>
                      </div>
                      <span className="text-sm font-bold text-primary">
                        {formatVoucherBenefit(voucher)}
                      </span>
                    </div>

                    <div className="grid grid-cols-2 gap-2 text-xs text-muted-foreground">
                      <div>
                        Đơn tối thiểu:{' '}
                        <strong className="text-foreground tabular-nums">
                          {formatCurrency(voucher.minOrderAmount)}
                        </strong>
                      </div>
                      <div>
                        Lượt dùng:{' '}
                        <strong className="text-foreground tabular-nums">
                          {voucher.usedCount ?? 0} /{' '}
                          {voucher.usageLimit != null ? voucher.usageLimit : '∞'}
                        </strong>
                      </div>
                      <div className="col-span-2 tabular-nums">
                        Hiệu lực: {formatDateTime(voucher.startAt)} → {formatDateTime(voucher.endAt)}
                      </div>
                    </div>

                    <div className="flex flex-wrap items-center justify-end gap-2 border-t border-border/50 pt-3">
                      <Button
                        type="button"
                        size="sm"
                        variant="ghost"
                        onClick={() => setDetailVoucherId(voucher.id)}
                        className="h-9 cursor-pointer gap-1 text-xs"
                      >
                        <Eye className="size-3.5" aria-hidden="true" />
                        Chi tiết
                      </Button>
                      <Button
                        type="button"
                        size="sm"
                        variant="outline"
                        onClick={() => handleOpenEdit(voucher)}
                        className="h-9 cursor-pointer gap-1 text-xs"
                      >
                        <Edit3 className="size-3.5" aria-hidden="true" />
                        Sửa
                      </Button>
                      <Button
                        type="button"
                        size="sm"
                        variant="outline"
                        disabled={toggleStatusMutation.isPending}
                        onClick={() => handleOpenStatusToggle(voucher)}
                        className="h-9 cursor-pointer gap-1 text-xs"
                      >
                        <Power className="size-3.5" aria-hidden="true" />
                        {voucher.status === 'ACTIVE' ? 'Tắt' : 'Bật'}
                      </Button>
                    </div>
                  </CardContent>
                </Card>
              ))}
            </div>

            {/* Pagination */}
            {totalPages > 1 && (
              <div className="flex flex-wrap items-center justify-between gap-3 pt-1 text-sm">
                <p className="text-xs text-muted-foreground tabular-nums">
                  Trang {page + 1} / {totalPages} ({totalElements} voucher)
                </p>
                <div className="flex items-center gap-2">
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    disabled={page <= 0}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    className="cursor-pointer gap-1"
                  >
                    <ChevronLeft className="size-4" aria-hidden="true" />
                    Trước
                  </Button>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    disabled={page + 1 >= totalPages}
                    onClick={() => setPage((p) => p + 1)}
                    className="cursor-pointer gap-1"
                  >
                    Sau
                    <ChevronRight className="size-4" aria-hidden="true" />
                  </Button>
                </div>
              </div>
            )}
          </div>
        )}
      </div>

      <SellerVoucherFormDialog
        open={formState.open}
        voucherId={formState.voucherId}
        isPending={isMutatingForm}
        errorMessage={formState.error}
        onClose={() =>
          !isMutatingForm && setFormState({ open: false, voucherId: null, error: null })
        }
        onSubmit={handleFormSubmit}
      />

      <SellerVoucherDetailDialog
        open={Boolean(detailVoucherId)}
        voucherId={detailVoucherId}
        onClose={() => setDetailVoucherId(null)}
        onEdit={handleOpenEdit}
        onToggleStatus={handleOpenStatusToggle}
      />

      <SellerVoucherStatusDialog
        open={Boolean(statusTarget)}
        voucher={statusTarget}
        isPending={toggleStatusMutation.isPending}
        errorMessage={statusError}
        onClose={() => !toggleStatusMutation.isPending && setStatusTarget(null)}
        onConfirm={handleConfirmToggleStatus}
      />
    </AppShell>
  )
}
