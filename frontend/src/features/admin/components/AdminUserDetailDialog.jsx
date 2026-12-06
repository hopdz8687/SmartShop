import { AlertCircle } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import {
  formatAdminDateTime,
  UserRoleBadges,
  UserStatusBadge,
} from '@/features/admin/components/AdminUserBadges'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'
import { useAdminUserDetailQuery } from '@/features/admin/hooks/useAdminUsers'

export function AdminUserDetailDialog({ open, userId, initialUser = null, onClose }) {
  const detailQuery = useAdminUserDetailQuery(userId, open)
  const user = detailQuery.data || initialUser

  return (
    <AdminUserModalFrame
      open={open}
      title={user ? `Chi tiết tài khoản #${user.id}` : 'Chi tiết tài khoản'}
      description="Thông tin định danh, vai trò và trạng thái hoạt động của tài khoản."
      onClose={onClose}
    >
      <div className="mt-4 space-y-4">
        {detailQuery.isLoading && !user ? (
          <div className="space-y-3">
            <Skeleton className="h-5 w-2/3" />
            <Skeleton className="h-5 w-full" />
            <Skeleton className="h-5 w-1/2" />
          </div>
        ) : detailQuery.isError && !user ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertDescription>
              {detailQuery.error?.message || 'Không thể tải thông tin tài khoản.'}
            </AlertDescription>
          </Alert>
        ) : user ? (
          <dl className="grid grid-cols-1 gap-3 rounded-xl border border-border/70 bg-muted/20 p-4 text-sm sm:grid-cols-2">
            <div>
              <dt className="text-xs font-medium text-muted-foreground">ID</dt>
              <dd className="mt-0.5 font-mono font-medium text-foreground">#{user.id}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-muted-foreground">Trạng thái</dt>
              <dd className="mt-1">
                <UserStatusBadge status={user.status} deleted={user.deleted} />
              </dd>
            </div>
            <div className="sm:col-span-2">
              <dt className="text-xs font-medium text-muted-foreground">Họ và tên</dt>
              <dd className="mt-0.5 font-medium text-foreground">{user.fullName}</dd>
            </div>
            <div className="sm:col-span-2">
              <dt className="text-xs font-medium text-muted-foreground">Email</dt>
              <dd className="mt-0.5 break-all text-foreground">{user.email}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-muted-foreground">Số điện thoại</dt>
              <dd className="mt-0.5 text-foreground">{user.phone || '—'}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-muted-foreground">Xác thực email</dt>
              <dd className="mt-0.5 text-foreground">
                {user.emailVerified ? 'Đã xác thực' : 'Chưa xác thực'}
              </dd>
            </div>
            <div className="sm:col-span-2">
              <dt className="text-xs font-medium text-muted-foreground">Vai trò (chỉ xem)</dt>
              <dd className="mt-1">
                <UserRoleBadges roles={user.roles} />
              </dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-muted-foreground">Ngày tạo</dt>
              <dd className="mt-0.5 text-foreground">{formatAdminDateTime(user.createdAt)}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-muted-foreground">Cập nhật gần nhất</dt>
              <dd className="mt-0.5 text-foreground">{formatAdminDateTime(user.updatedAt)}</dd>
            </div>
            {user.deletedAt && (
              <div className="sm:col-span-2">
                <dt className="text-xs font-medium text-destructive">Thời điểm xóa mềm</dt>
                <dd className="mt-0.5 text-destructive">{formatAdminDateTime(user.deletedAt)}</dd>
              </div>
            )}
          </dl>
        ) : null}

        <div className="flex justify-end border-t border-border/60 pt-3.5">
          <Button type="button" variant="outline" className="min-h-10" onClick={onClose}>
            Đóng
          </Button>
        </div>
      </div>
    </AdminUserModalFrame>
  )
}
