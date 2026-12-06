import { Badge } from '@/components/ui/badge'

const STATUS_META = {
  ACTIVE: { label: 'Hoạt động', variant: 'success' },
  LOCKED: { label: 'Đã khóa', variant: 'destructive' },
  INACTIVE: { label: 'Ngừng hoạt động', variant: 'muted' },
  PENDING: { label: 'Chờ xử lý', variant: 'warning' },
}

const ROLE_META = {
  ADMIN: { label: 'Admin', variant: 'default' },
  SELLER: { label: 'Seller', variant: 'warning' },
  CUSTOMER: { label: 'Customer', variant: 'secondary' },
}

export function UserStatusBadge({ status, deleted = false }) {
  if (deleted) {
    return <Badge variant="destructive">Đã xóa</Badge>
  }
  const meta = STATUS_META[status] || { label: status || 'Không rõ', variant: 'outline' }
  return <Badge variant={meta.variant}>{meta.label}</Badge>
}

export function UserRoleBadges({ roles = [] }) {
  if (!roles || roles.length === 0) {
    return <span className="text-xs text-muted-foreground">—</span>
  }
  return (
    <div className="flex flex-wrap gap-1.5">
      {roles.map((role) => {
        const meta = ROLE_META[role] || { label: role, variant: 'outline' }
        return (
          <Badge key={role} variant={meta.variant}>
            {meta.label}
          </Badge>
        )
      })}
    </div>
  )
}

export function formatAdminDateTime(value) {
  if (!value) return '—'
  const parsed = new Date(value)
  if (Number.isNaN(parsed.getTime())) return '—'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'short',
    timeStyle: 'short',
  }).format(parsed)
}
