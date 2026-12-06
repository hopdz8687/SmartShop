import { useEffect, useState } from 'react'
import {
  AlertCircle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Eye,
  KeyRound,
  Lock,
  Pencil,
  RefreshCw,
  Search,
  Trash2,
  Unlock,
  Users,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import {
  formatAdminDateTime,
  UserRoleBadges,
  UserStatusBadge,
} from '@/features/admin/components/AdminUserBadges'
import { AdminUserConfirmActionDialog } from '@/features/admin/components/AdminUserConfirmActionDialog'
import { AdminUserDetailDialog } from '@/features/admin/components/AdminUserDetailDialog'
import { AdminUserEditDialog } from '@/features/admin/components/AdminUserEditDialog'
import { AdminUserPasswordDialog } from '@/features/admin/components/AdminUserPasswordDialog'
import {
  useAdminUsersQuery,
  useLockAdminUserMutation,
  useResetAdminUserPasswordMutation,
  useSoftDeleteAdminUserMutation,
  useUnlockAdminUserMutation,
  useUpdateAdminUserMutation,
} from '@/features/admin/hooks/useAdminUsers'
import { useAuth } from '@/hooks/useAuth'

const ROLE_OPTIONS = [
  { value: '', label: 'Tất cả vai trò' },
  { value: 'CUSTOMER', label: 'Customer' },
  { value: 'SELLER', label: 'Seller' },
  { value: 'ADMIN', label: 'Admin' },
]

const STATUS_OPTIONS = [
  { value: '', label: 'Tất cả trạng thái' },
  { value: 'ACTIVE', label: 'Hoạt động' },
  { value: 'LOCKED', label: 'Đã khóa' },
  { value: 'INACTIVE', label: 'Ngừng hoạt động' },
  { value: 'PENDING', label: 'Chờ xử lý' },
]

export function AdminUsersPage() {
  const { user: currentUser } = useAuth()
  const [searchInput, setSearchInput] = useState('')
  const [debouncedKeyword, setDebouncedKeyword] = useState('')
  const [roleFilter, setRoleFilter] = useState('')
  const [statusFilter, setStatusFilter] = useState('')
  const [includeDeleted, setIncludeDeleted] = useState(false)
  const [page, setPage] = useState(0)

  const [feedback, setFeedback] = useState(null)
  const [detailTarget, setDetailTarget] = useState(null)
  const [editTarget, setEditTarget] = useState(null)
  const [passwordTarget, setPasswordTarget] = useState(null)
  const [confirmState, setConfirmState] = useState(null)
  const [dialogError, setDialogError] = useState(null)

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedKeyword(searchInput.trim())
      setPage(0)
    }, 300)
    return () => clearTimeout(timer)
  }, [searchInput])

  const usersQuery = useAdminUsersQuery({
    keyword: debouncedKeyword || undefined,
    role: roleFilter || undefined,
    status: statusFilter || undefined,
    includeDeleted,
    page,
    size: 10,
  })

  const updateMutation = useUpdateAdminUserMutation()
  const resetPasswordMutation = useResetAdminUserPasswordMutation()
  const lockMutation = useLockAdminUserMutation()
  const unlockMutation = useUnlockAdminUserMutation()
  const softDeleteMutation = useSoftDeleteAdminUserMutation()

  const pageData = usersQuery.data
  const users = pageData?.content || []
  const totalPages = pageData?.totalPages ?? 0
  const totalElements = pageData?.totalElements ?? 0

  const hasActiveFilters = Boolean(
    debouncedKeyword || roleFilter || statusFilter || includeDeleted,
  )

  const clearFilters = () => {
    setSearchInput('')
    setDebouncedKeyword('')
    setRoleFilter('')
    setStatusFilter('')
    setIncludeDeleted(false)
    setPage(0)
  }

  const handleEditSubmit = async ({ userId, payload }) => {
    setDialogError(null)
    try {
      await updateMutation.mutateAsync({ userId, payload })
      setEditTarget(null)
      setFeedback({
        type: 'success',
        message: `Đã cập nhật thông tin tài khoản #${userId}.`,
      })
    } catch (err) {
      setDialogError(err?.message || 'Không thể cập nhật tài khoản.')
    }
  }

  const handlePasswordSubmit = async ({ userId, payload }) => {
    setDialogError(null)
    try {
      await resetPasswordMutation.mutateAsync({ userId, payload })
      setPasswordTarget(null)
      setFeedback({
        type: 'success',
        message: `Đã đặt lại mật khẩu cho tài khoản #${userId}. Phiên đăng nhập cũ đã bị vô hiệu hóa.`,
      })
    } catch (err) {
      setDialogError(err?.message || 'Không thể đặt lại mật khẩu.')
    }
  }

  const handleConfirmAction = async (userId) => {
    if (!confirmState) return
    setDialogError(null)
    const { type } = confirmState
    try {
      if (type === 'lock') {
        await lockMutation.mutateAsync(userId)
        setFeedback({ type: 'success', message: `Đã khóa tài khoản #${userId}.` })
      } else if (type === 'unlock') {
        await unlockMutation.mutateAsync(userId)
        setFeedback({ type: 'success', message: `Đã mở khóa tài khoản #${userId}.` })
      } else if (type === 'delete') {
        await softDeleteMutation.mutateAsync(userId)
        setFeedback({
          type: 'success',
          message: `Đã xóa mềm tài khoản #${userId} và ẩn danh email.`,
        })
      }
      setConfirmState(null)
    } catch (err) {
      setDialogError(err?.message || 'Thao tác không thành công.')
    }
  }

  const isConfirmBusy =
    lockMutation.isPending || unlockMutation.isPending || softDeleteMutation.isPending

  const renderActions = (item) => {
    const isSelf = currentUser?.id === item.id
    return (
      <div className="flex flex-wrap items-center gap-1.5">
        <Button
          type="button"
          variant="outline"
          size="sm"
          className="h-8 gap-1 px-2.5 text-xs"
          onClick={() => {
            setDialogError(null)
            setDetailTarget(item)
          }}
        >
          <Eye className="size-3.5" aria-hidden="true" />
          Xem
        </Button>

        {!item.deleted && (
          <>
            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-8 gap-1 px-2.5 text-xs"
              onClick={() => {
                setDialogError(null)
                setEditTarget(item)
              }}
            >
              <Pencil className="size-3.5" aria-hidden="true" />
              Sửa
            </Button>

            <Button
              type="button"
              variant="outline"
              size="sm"
              className="h-8 gap-1 px-2.5 text-xs"
              onClick={() => {
                setDialogError(null)
                setPasswordTarget(item)
              }}
            >
              <KeyRound className="size-3.5" aria-hidden="true" />
              Mật khẩu
            </Button>

            {item.status === 'ACTIVE' && !isSelf && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="h-8 gap-1 border-destructive/40 px-2.5 text-xs text-destructive hover:bg-destructive/10"
                onClick={() => {
                  setDialogError(null)
                  setConfirmState({ type: 'lock', user: item })
                }}
              >
                <Lock className="size-3.5" aria-hidden="true" />
                Khóa
              </Button>
            )}

            {item.status === 'LOCKED' && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                className="h-8 gap-1 px-2.5 text-xs"
                onClick={() => {
                  setDialogError(null)
                  setConfirmState({ type: 'unlock', user: item })
                }}
              >
                <Unlock className="size-3.5" aria-hidden="true" />
                Mở khóa
              </Button>
            )}

            {!isSelf && (
              <Button
                type="button"
                variant="destructive"
                size="sm"
                className="h-8 gap-1 px-2.5 text-xs"
                onClick={() => {
                  setDialogError(null)
                  setConfirmState({ type: 'delete', user: item })
                }}
              >
                <Trash2 className="size-3.5" aria-hidden="true" />
                Xóa
              </Button>
            )}
          </>
        )}
      </div>
    )
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-foreground">
              Quản lý tài khoản
            </h1>
            <p className="mt-1 text-sm text-muted-foreground">
              Tìm kiếm, cập nhật thông tin, đặt lại mật khẩu, khóa/mở khóa và xóa mềm tài
              khoản người dùng.
            </p>
          </div>
          <Button
            type="button"
            variant="outline"
            className="min-h-10 gap-2"
            disabled={usersQuery.isFetching}
            onClick={() => usersQuery.refetch()}
          >
            <RefreshCw
              className={`size-4 ${usersQuery.isFetching ? 'animate-spin' : ''}`}
              aria-hidden="true"
            />
            Làm mới
          </Button>
        </div>

        {feedback && (
          <Alert variant={feedback.type === 'error' ? 'destructive' : 'default'}>
            {feedback.type === 'error' ? (
              <AlertCircle className="size-4" aria-hidden="true" />
            ) : (
              <CheckCircle2 className="size-4 text-success" aria-hidden="true" />
            )}
            <AlertDescription>{feedback.message}</AlertDescription>
          </Alert>
        )}

        <Card>
          <CardContent className="pt-5">
            <div className="grid grid-cols-1 gap-3 md:grid-cols-12">
              <div className="relative md:col-span-5">
                <Search
                  className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
                  aria-hidden="true"
                />
                <Input
                  value={searchInput}
                  onChange={(e) => setSearchInput(e.target.value)}
                  placeholder="Tìm theo tên, email hoặc ID..."
                  className="pl-9"
                  aria-label="Tìm kiếm tài khoản"
                />
              </div>

              <div className="md:col-span-3">
                <select
                  value={roleFilter}
                  onChange={(e) => {
                    setRoleFilter(e.target.value)
                    setPage(0)
                  }}
                  aria-label="Lọc theo vai trò"
                  className="h-10 w-full rounded-md border border-input bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                >
                  {ROLE_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
              </div>

              <div className="md:col-span-4">
                <select
                  value={statusFilter}
                  onChange={(e) => {
                    setStatusFilter(e.target.value)
                    setPage(0)
                  }}
                  aria-label="Lọc theo trạng thái"
                  className="h-10 w-full rounded-md border border-input bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                >
                  {STATUS_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
              <label className="inline-flex cursor-pointer items-center gap-2 text-sm text-foreground">
                <input
                  type="checkbox"
                  checked={includeDeleted}
                  onChange={(e) => {
                    setIncludeDeleted(e.target.checked)
                    setPage(0)
                  }}
                  className="size-4 rounded border-input accent-primary"
                />
                Hiển thị tài khoản đã xóa mềm
              </label>

              <div className="flex items-center gap-3 text-xs text-muted-foreground">
                <span>Tổng: {totalElements} tài khoản</span>
                {hasActiveFilters && (
                  <Button type="button" variant="ghost" size="sm" onClick={clearFilters}>
                    Xóa bộ lọc
                  </Button>
                )}
              </div>
            </div>
          </CardContent>
        </Card>

        {usersQuery.isLoading ? (
          <Card>
            <CardContent className="space-y-3 pt-5">
              {Array.from({ length: 5 }).map((_, idx) => (
                <Skeleton key={idx} className="h-12 w-full" />
              ))}
            </CardContent>
          </Card>
        ) : usersQuery.isError ? (
          <Card>
            <CardContent className="flex flex-col items-center gap-3 py-10 text-center">
              <AlertCircle className="size-8 text-destructive" aria-hidden="true" />
              <p className="text-sm text-destructive">
                {usersQuery.error?.message || 'Không thể tải danh sách tài khoản.'}
              </p>
              <Button type="button" variant="outline" onClick={() => usersQuery.refetch()}>
                Thử lại
              </Button>
            </CardContent>
          </Card>
        ) : users.length === 0 ? (
          <Card>
            <CardContent className="flex flex-col items-center gap-3 py-12 text-center">
              <Users className="size-9 text-muted-foreground" aria-hidden="true" />
              <div>
                <p className="font-medium text-foreground">Không tìm thấy tài khoản phù hợp</p>
                <p className="mt-1 text-sm text-muted-foreground">
                  Thử thay đổi từ khóa tìm kiếm hoặc xóa bộ lọc đang áp dụng.
                </p>
              </div>
              {hasActiveFilters && (
                <Button type="button" variant="outline" onClick={clearFilters}>
                  Xóa bộ lọc
                </Button>
              )}
            </CardContent>
          </Card>
        ) : (
          <>
            {/* Desktop Table */}
            <div className="hidden overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm lg:block">
              <div className="overflow-x-auto">
                <table className="w-full border-collapse text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50/80 text-xs font-semibold uppercase tracking-wide text-slate-600">
                    <tr>
                      <th className="px-4 py-3">ID</th>
                      <th className="px-4 py-3">Họ tên</th>
                      <th className="px-4 py-3">Email</th>
                      <th className="px-4 py-3">Vai trò</th>
                      <th className="px-4 py-3">Trạng thái</th>
                      <th className="px-4 py-3">Ngày tạo</th>
                      <th className="px-4 py-3 text-right">Thao tác</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {users.map((item) => (
                      <tr key={item.id} className="hover:bg-slate-50/70">
                        <td className="px-4 py-3 font-mono text-xs font-medium text-slate-700">
                          #{item.id}
                        </td>
                        <td className="px-4 py-3 font-medium text-slate-900">
                          {item.fullName}
                          {currentUser?.id === item.id && (
                            <span className="ml-1.5 text-xs font-normal text-muted-foreground">
                              (Bạn)
                            </span>
                          )}
                        </td>
                        <td className="px-4 py-3 text-slate-600">{item.email}</td>
                        <td className="px-4 py-3">
                          <UserRoleBadges roles={item.roles} />
                        </td>
                        <td className="px-4 py-3">
                          <UserStatusBadge status={item.status} deleted={item.deleted} />
                        </td>
                        <td className="px-4 py-3 text-xs text-slate-500">
                          {formatAdminDateTime(item.createdAt)}
                        </td>
                        <td className="px-4 py-3">
                          <div className="flex justify-end">{renderActions(item)}</div>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>

            {/* Mobile Cards */}
            <div className="space-y-3 lg:hidden">
              {users.map((item) => (
                <Card key={item.id}>
                  <CardContent className="space-y-3 pt-4">
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <p className="font-mono text-xs text-muted-foreground">#{item.id}</p>
                        <p className="font-semibold text-foreground">{item.fullName}</p>
                        <p className="break-all text-xs text-muted-foreground">{item.email}</p>
                      </div>
                      <UserStatusBadge status={item.status} deleted={item.deleted} />
                    </div>
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <UserRoleBadges roles={item.roles} />
                      <span className="text-xs text-muted-foreground">
                        {formatAdminDateTime(item.createdAt)}
                      </span>
                    </div>
                    <div className="border-t border-border/60 pt-2.5">{renderActions(item)}</div>
                  </CardContent>
                </Card>
              ))}
            </div>

            {/* Pagination */}
            <div className="flex flex-wrap items-center justify-between gap-3">
              <p className="text-xs text-muted-foreground">
                Trang {totalPages === 0 ? 0 : page + 1} / {totalPages}
              </p>
              <div className="flex items-center gap-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={page === 0 || usersQuery.isFetching}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                >
                  <ChevronLeft className="size-4" aria-hidden="true" />
                  Trang trước
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={page + 1 >= totalPages || usersQuery.isFetching}
                  onClick={() => setPage((p) => p + 1)}
                >
                  Trang sau
                  <ChevronRight className="size-4" aria-hidden="true" />
                </Button>
              </div>
            </div>
          </>
        )}
      </div>

      <AdminUserDetailDialog
        open={Boolean(detailTarget)}
        userId={detailTarget?.id}
        initialUser={detailTarget}
        onClose={() => setDetailTarget(null)}
      />

      <AdminUserEditDialog
        open={Boolean(editTarget)}
        user={editTarget}
        isSubmitting={updateMutation.isPending}
        errorMessage={dialogError}
        onClose={() => {
          if (!updateMutation.isPending) {
            setEditTarget(null)
            setDialogError(null)
          }
        }}
        onSubmit={handleEditSubmit}
      />

      <AdminUserPasswordDialog
        open={Boolean(passwordTarget)}
        user={passwordTarget}
        isSubmitting={resetPasswordMutation.isPending}
        errorMessage={dialogError}
        onClose={() => {
          if (!resetPasswordMutation.isPending) {
            setPasswordTarget(null)
            setDialogError(null)
          }
        }}
        onSubmit={handlePasswordSubmit}
      />

      <AdminUserConfirmActionDialog
        open={Boolean(confirmState)}
        actionType={confirmState?.type}
        user={confirmState?.user}
        isSubmitting={isConfirmBusy}
        errorMessage={dialogError}
        onClose={() => {
          if (!isConfirmBusy) {
            setConfirmState(null)
            setDialogError(null)
          }
        }}
        onConfirm={handleConfirmAction}
      />
    </AppShell>
  )
}
