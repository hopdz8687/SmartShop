import { Badge } from '@/components/ui/badge'

const STATUS_META = {
  PENDING: {
    label: 'Chờ xử lý',
    variant: 'warning',
  },
  RESOLVED_HIDDEN: {
    label: 'Đã ẩn đánh giá',
    variant: 'success',
  },
  DISMISSED: {
    label: 'Đã bác bỏ',
    variant: 'muted',
  },
}

export function AdminReviewReportStatusBadge({ status }) {
  const meta = STATUS_META[status] || {
    label: status || 'Không xác định',
    variant: 'outline',
  }
  return <Badge variant={meta.variant}>{meta.label}</Badge>
}
