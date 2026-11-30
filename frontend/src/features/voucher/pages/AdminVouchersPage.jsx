import { useEffect, useState } from 'react'
import {
  Eye,
  Info,
  Pencil,
  Plus,
  Power,
  RefreshCw,
  Search,
  ShieldCheck,
  Ticket,
  Truck,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminVoucherDetailDialog } from '@/features/voucher/components/AdminVoucherDetailDialog'
import { AdminVoucherFormDialog } from '@/features/voucher/components/AdminVoucherFormDialog'
import { SellerVoucherStatusBadge } from '@/features/voucher/components/SellerVoucherStatusBadge'
import { SellerVoucherStatusDialog } from '@/features/voucher/components/SellerVoucherStatusDialog'
import {
  useAdminVouchersQuery,
  useCreateAdminVoucherMutation,
  useUpdateAdminVoucherMutation,
  useUpdateAdminVoucherStatusMutation,
} from '@/features/voucher/hooks/useVouchers'
import {
  formatVoucherBenefit,
  formatVoucherDate,
  formatVoucherMinOrder,
  mapVoucherErrorMessage,
} from '@/features/voucher/utils/voucherFormatters'

const SCOPE_OPTIONS = [
  { value: '', label: 'Tất cả loại' },
  { value: 'PLATFORM', label: 'PLATFORM (Toàn sàn)' },
  { value: 'SHIPPING', label: 'SHIPPING (Vận chuyển)' },
]

const STATUS_OPTIONS = [
  { value: '', label: 'Tất cả trạng thái' },
  { value: 'ACTIVE', label: 'ACTIVE (Đang bật)' },
  { value: 'INACTIVE', label: 'INACTIVE (Tạm tắt)' },
]

function ScopeTypeBadge({ scopeType }) {
  if (scopeType === 'SHIPPING') {
    return (
      <span className="inline-flex items-center gap-1 rounded-full bg-sky-100 px-2.5 py-0.5 text-xs font-semibold text-sky-700">
        <Truck className="size-3.5" aria-hidden="true" />
        SHIPPING
      </span>
    )
  }
  return (
    <span className="inline-flex items-center gap-1 rounded-full bg-indigo-100 px-2.5 py-0.5 text-xs font-semibold text-indigo-700">
      <ShieldCheck className="size-3.5" aria-hidden="true" />
      PLATFORM
    </span>
  )
}

export function AdminVouchersPage() {
  const [scopeFilter, setScopeFilter] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [searchInput, setSearchInput] = useState('')
  const [debouncedKeyword, setDebouncedKeyword] = useState('')
  const [page, setPage] = useState(0)
  const size = 10

  const [formOpen, setFormOpen] = useState(false)
  const [editingVoucher, setEditingVoucher] = useState(null)
  const [detailVoucher, setDetailVoucher] = useState(null)
  const [statusDialogVoucher, setStatusDialogVoucher] = useState(null)
  const [feedbackMessage, setFeedbackMessage] = useState('')
  const [statusError, setStatusError] = useState('')

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedKeyword(searchInput.trim())
      setPage(0)
    }, 300)
    return () => window.clearTimeout(timer)
  }, [searchInput])

  const {
    data: pageData,
    isLoading,
    isError,
    error,
    refetch,
    isFetching,
  } = useAdminVouchersQuery({
    scopeType: scopeFilter,
    status: statusFilter,
    keyword: debouncedKeyword,
    page,
    size,
  })

  const createMutation = useCreateAdminVoucherMutation()
  const updateMutation = useUpdateAdminVoucherMutation()
  const statusMutation = useUpdateAdminVoucherStatusMutation()

  const vouchers = pageData?.content ?? []
  const totalPages = pageData?.totalPages ?? 0
  const totalElements = pageData?.totalElements ?? 0

  const handleOpenCreate = () => {
    createMutation.reset()
    updateMutation.reset()
    setEditingVoucher(null)
    setFormOpen(true)
  }

  const handleOpenEdit = (voucher) => {
    createMutation.reset()
    updateMutation.reset()
    setDetailVoucher(null)
    setEditingVoucher(voucher)
    setFormOpen(true)
  }

  const handleFormSubmit = async (payload) => {
    try {
      if (editingVoucher?.id) {
        await updateMutation.mutateAsync({ id: editingVoucher.id, payload })
        setFeedbackMessage(`Đã cập nhật voucher ${payload.code}.`)
      } else {
        await createMutation.mutateAsync(payload)
        setFeedbackMessage(`Đã tạo voucher ${payload.code} thành công.`)
      }
      setFormOpen(false)
      setEditingVoucher(null)
    } catch {
      // Lỗi hiển thị trực tiếp trong AdminVoucherFormDialog
    }
  }

  const handleOpenStatusDialog = (voucher) => {
    setStatusError('')
    setDetailVoucher(null)
    setStatusDialogVoucher(voucher)
  }

  const handleConfirmStatus = async (voucherId, targetStatus) => {
    setStatusError('')
    try {
      await statusMutation.mutateAsync({ id: voucherId, status: targetStatus })
      setFeedbackMessage(
        targetStatus === 'ACTIVE'
          ? 'Đã kích hoạt lại voucher.'
          : 'Đã tạm tắt voucher.'
      )
      setStatusDialogVoucher(null)
    } catch (err) {
      setStatusError(mapVoucherErrorMessage(err, 'Không thể cập nhật trạng thái voucher.'))
    }
  }

  const isMutatingForm = createMutation.isPending || updateMutation.isPending
  const formSubmitError = editingVoucher ? updateMutation.error : createMutation.error

  return (
    <AppShell>
      <div className="space-y-6">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <div className="flex items-center gap-2">
            <Ticket className="size-6 text-indigo-600" aria-hidden="true" />
            <h1 className="text-2xl font-bold tracking-tight text-slate-900">
              Quản lý Voucher hệ thống
            </h1>
          </div>
          <p className="mt-1 text-sm text-slate-600">
            Tạo và quản lý voucher toàn sàn (PLATFORM) và voucher vận chuyển (SHIPPING).
          </p>
        </div>

        <Button onClick={handleOpenCreate} className="shrink-0">
          <Plus className="mr-1.5 size-4" aria-hidden="true" />
          Tạo Voucher
        </Button>
      </div>

      <div className="flex items-start gap-3 rounded-xl border border-sky-200 bg-sky-50/80 px-4 py-3 text-sm text-sky-900">
        <Info className="mt-0.5 size-4 shrink-0 text-sky-600" aria-hidden="true" />
        <p>
          Admin có thể tạo và quản lý cả <strong>PLATFORM</strong> và <strong>SHIPPING</strong> voucher tại đây. Lưu ý: luồng Checkout hiện tại mới hỗ trợ áp dụng <strong>PLATFORM</strong> và <strong>STORE</strong> voucher; <strong>SHIPPING</strong> voucher sẽ được tích hợp thanh toán ở giai đoạn tiếp theo.
        </p>
      </div>

      {feedbackMessage ? (
        <div
          role="status"
          className="flex items-center justify-between rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800"
        >
          <span>{feedbackMessage}</span>
          <button
            type="button"
            onClick={() => setFeedbackMessage('')}
            className="ml-4 text-xs font-medium text-emerald-700 underline hover:text-emerald-900"
          >
            Đóng
          </button>
        </div>
      ) : null}

      <Card>
        <CardContent className="p-4">
          <div className="grid grid-cols-1 gap-3 md:grid-cols-12">
            <div className="relative md:col-span-5">
              <Search
                className="pointer-events-none absolute left-3 top-1/2 size-4 -translate-y-1/2 text-slate-400"
                aria-hidden="true"
              />
              <Input
                value={searchInput}
                onChange={(e) => setSearchInput(e.target.value)}
                placeholder="Tìm theo mã hoặc tên voucher..."
                className="pl-9"
                aria-label="Tìm kiếm voucher theo mã hoặc tên"
              />
            </div>

            <div className="md:col-span-3">
              <select
                value={scopeFilter}
                onChange={(e) => {
                  setScopeFilter(e.target.value)
                  setPage(0)
                }}
                aria-label="Lọc theo loại voucher"
                className="flex h-10 w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 focus:border-slate-400 focus:outline-none"
              >
                {SCOPE_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL_SCOPE'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div className="md:col-span-3">
              <select
                value={statusFilter}
                onChange={(e) => {
                  setStatusFilter(e.target.value)
                  setPage(0)
                }}
                aria-label="Lọc theo trạng thái voucher"
                className="flex h-10 w-full rounded-md border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 focus:border-slate-400 focus:outline-none"
              >
                {STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL_STATUS'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div className="flex justify-end md:col-span-1">
              <Button
                type="button"
                variant="outline"
                size="icon"
                onClick={() => refetch()}
                disabled={isFetching}
                aria-label="Tải lại danh sách voucher"
                title="Tải lại"
              >
                <RefreshCw className={`size-4 ${isFetching ? 'animate-spin' : ''}`} aria-hidden="true" />
              </Button>
            </div>
          </div>
        </CardContent>
      </Card>

      {isLoading ? (
        <Card>
          <CardContent className="space-y-3 p-6">
            {Array.from({ length: 5 }).map((_, idx) => (
              <Skeleton key={idx} className="h-14 w-full rounded-lg" />
            ))}
          </CardContent>
        </Card>
      ) : isError ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center gap-3 py-12 text-center">
            <p className="text-sm font-medium text-rose-600">
              {mapVoucherErrorMessage(error, 'Không thể tải danh sách voucher.')}
            </p>
            <Button type="button" variant="outline" onClick={() => refetch()}>
              Thử lại
            </Button>
          </CardContent>
        </Card>
      ) : vouchers.length === 0 ? (
        <Card>
          <CardContent className="flex flex-col items-center justify-center gap-3 py-14 text-center">
            <Ticket className="size-10 text-slate-300" aria-hidden="true" />
            <div className="space-y-1">
              <p className="text-base font-semibold text-slate-800">Chưa có voucher phù hợp</p>
              <p className="text-sm text-slate-500">
                Thử thay đổi bộ lọc tìm kiếm hoặc tạo mới một voucher hệ thống.
              </p>
            </div>
            {(scopeFilter || statusFilter || debouncedKeyword) ? (
              <Button
                type="button"
                variant="outline"
                onClick={() => {
                  setScopeFilter('')
                  setStatusFilter('')
                  setSearchInput('')
                  setDebouncedKeyword('')
                  setPage(0)
                }}
              >
                Xóa bộ lọc
              </Button>
            ) : (
              <Button type="button" onClick={handleOpenCreate}>
                <Plus className="mr-1.5 size-4" aria-hidden="true" />
                Tạo Voucher đầu tiên
              </Button>
            )}
          </CardContent>
        </Card>
      ) : (
        <>
          <div className="hidden overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm lg:block">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="px-4 py-3">Mã / Tên</th>
                  <th className="px-4 py-3">Loại</th>
                  <th className="px-4 py-3">Ưu đãi</th>
                  <th className="px-4 py-3">Lượt dùng</th>
                  <th className="px-4 py-3">Hiệu lực</th>
                  <th className="px-4 py-3">Trạng thái</th>
                  <th className="px-4 py-3 text-right">Thao tác</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-200 bg-white">
                {vouchers.map((voucher) => (
                  <tr key={voucher.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-3.5">
                      <div className="font-mono font-bold text-slate-900">{voucher.code}</div>
                      <div className="max-w-xs truncate text-xs text-slate-600" title={voucher.name}>
                        {voucher.name}
                      </div>
                    </td>
                    <td className="px-4 py-3.5">
                      <ScopeTypeBadge scopeType={voucher.scopeType} />
                    </td>
                    <td className="px-4 py-3.5">
                      <div className="font-medium text-slate-900">{formatVoucherBenefit(voucher)}</div>
                      <div className="text-xs text-slate-500">{formatVoucherMinOrder(voucher)}</div>
                    </td>
                    <td className="px-4 py-3.5 text-slate-700">
                      <span className="font-semibold text-slate-900">{voucher.usedCount ?? 0}</span> /{' '}
                      {voucher.usageLimit == null ? 'Không giới hạn' : voucher.usageLimit}
                    </td>
                    <td className="px-4 py-3.5 text-xs text-slate-600">
                      <div>Từ: {formatVoucherDate(voucher.startAt)}</div>
                      <div>Đến: {formatVoucherDate(voucher.endAt)}</div>
                    </td>
                    <td className="px-4 py-3.5">
                      <SellerVoucherStatusBadge voucher={voucher} />
                    </td>
                    <td className="px-4 py-3.5">
                      <div className="flex items-center justify-end gap-1">
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon"
                          onClick={() => setDetailVoucher(voucher)}
                          aria-label={`Xem chi tiết ${voucher.code}`}
                          title="Xem chi tiết"
                        >
                          <Eye className="size-4" aria-hidden="true" />
                        </Button>
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon"
                          onClick={() => handleOpenEdit(voucher)}
                          aria-label={`Chỉnh sửa ${voucher.code}`}
                          title="Chỉnh sửa"
                        >
                          <Pencil className="size-4" aria-hidden="true" />
                        </Button>
                        <Button
                          type="button"
                          variant="ghost"
                          size="icon"
                          onClick={() => handleOpenStatusDialog(voucher)}
                          aria-label={
                            voucher.status === 'ACTIVE'
                              ? `Tạm tắt ${voucher.code}`
                              : `Kích hoạt ${voucher.code}`
                          }
                          title={voucher.status === 'ACTIVE' ? 'Tạm tắt' : 'Kích hoạt'}
                        >
                          <Power
                            className={`size-4 ${
                              voucher.status === 'ACTIVE' ? 'text-amber-600' : 'text-emerald-600'
                            }`}
                            aria-hidden="true"
                          />
                        </Button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="space-y-3 lg:hidden">
            {vouchers.map((voucher) => (
              <Card key={voucher.id}>
                <CardContent className="space-y-3 p-4">
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono text-sm font-bold text-slate-900">
                          {voucher.code}
                        </span>
                        <ScopeTypeBadge scopeType={voucher.scopeType} />
                      </div>
                      <p className="mt-1 text-sm font-medium text-slate-700">{voucher.name}</p>
                    </div>
                    <SellerVoucherStatusBadge voucher={voucher} />
                  </div>

                  <div className="grid grid-cols-2 gap-2 rounded-lg bg-slate-50 p-3 text-xs text-slate-600">
                    <div>
                      <span className="text-slate-400">Ưu đãi: </span>
                      <span className="font-semibold text-slate-800">
                        {formatVoucherBenefit(voucher)}
                      </span>
                    </div>
                    <div>
                      <span className="text-slate-400">Đã dùng: </span>
                      <span className="font-semibold text-slate-800">
                        {voucher.usedCount ?? 0} /{' '}
                        {voucher.usageLimit == null ? 'Không giới hạn' : voucher.usageLimit}
                      </span>
                    </div>
                    <div className="col-span-2">{formatVoucherMinOrder(voucher)}</div>
                    <div className="col-span-2">
                      {formatVoucherDate(voucher.startAt)} — {formatVoucherDate(voucher.endAt)}
                    </div>
                  </div>

                  <div className="flex items-center justify-end gap-2">
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => setDetailVoucher(voucher)}
                    >
                      <Eye className="mr-1 size-3.5" aria-hidden="true" />
                      Chi tiết
                    </Button>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => handleOpenEdit(voucher)}
                    >
                      <Pencil className="mr-1 size-3.5" aria-hidden="true" />
                      Sửa
                    </Button>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => handleOpenStatusDialog(voucher)}
                    >
                      <Power className="mr-1 size-3.5" aria-hidden="true" />
                      {voucher.status === 'ACTIVE' ? 'Tắt' : 'Bật'}
                    </Button>
                  </div>
                </CardContent>
              </Card>
            ))}
          </div>

          <div className="flex flex-col items-center justify-between gap-3 sm:flex-row">
            <p className="text-sm text-slate-500">
              Hiển thị trang <span className="font-semibold text-slate-900">{page + 1}</span> /{' '}
              <span className="font-semibold text-slate-900">{Math.max(1, totalPages)}</span> (Tổng{' '}
              {totalElements} voucher)
            </p>
            <div className="flex items-center gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={page <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
              >
                Trang trước
              </Button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={totalPages === 0 || page >= totalPages - 1}
                onClick={() => setPage((p) => p + 1)}
              >
                Trang sau
              </Button>
            </div>
          </div>
        </>
      )}

      <AdminVoucherFormDialog
        open={formOpen}
        voucherId={editingVoucher?.id ?? null}
        initialVoucher={editingVoucher}
        isSubmitting={isMutatingForm}
        submitError={formSubmitError}
        onClose={() => {
          setFormOpen(false)
          setEditingVoucher(null)
        }}
        onSubmit={handleFormSubmit}
      />

      <AdminVoucherDetailDialog
        open={Boolean(detailVoucher)}
        voucherId={detailVoucher?.id ?? null}
        fallbackVoucher={detailVoucher}
        onClose={() => setDetailVoucher(null)}
        onEdit={handleOpenEdit}
        onToggleStatus={handleOpenStatusDialog}
      />

      <SellerVoucherStatusDialog
        open={Boolean(statusDialogVoucher)}
        voucher={statusDialogVoucher}
        isPending={statusMutation.isPending}
        errorMessage={statusError}
        onClose={() => {
          setStatusDialogVoucher(null)
          setStatusError('')
        }}
        onConfirm={handleConfirmStatus}
      />
      </div>
    </AppShell>
  )
}
