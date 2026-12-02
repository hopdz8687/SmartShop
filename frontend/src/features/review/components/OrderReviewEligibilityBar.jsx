import { Edit3, Lock, MessageSquarePlus, Star, Trash2 } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { getReviewLockReasonMessage } from '@/features/review/utils/reviewFormatters'

export function OrderReviewEligibilityBar({
  eligibility,
  label,
  onCreate,
  onEdit,
  onDelete,
  disabled = false,
}) {
  if (!eligibility) return null

  const {
    canCreate,
    canEdit,
    canDelete,
    lockReason,
    reviewId,
    reviewStatus,
  } = eligibility

  const hasReview = reviewId != null
  const lockMessage = getReviewLockReasonMessage(lockReason)

  return (
    <div className="flex flex-col gap-2 rounded-lg border border-border/70 bg-muted/25 px-3 py-2.5 sm:flex-row sm:items-center sm:justify-between">
      <div className="min-w-0 space-y-1">
        <div className="flex flex-wrap items-center gap-2">
          <span className="inline-flex items-center gap-1.5 text-xs font-medium text-foreground">
            <Star className="size-3.5 fill-star-filled text-star-filled" aria-hidden="true" />
            {label}
          </span>

          {hasReview ? (
            reviewStatus === 'HIDDEN' ? (
              <Badge variant="warning">Đánh giá đang bị ẩn</Badge>
            ) : (
              <Badge variant="success">Đã đánh giá</Badge>
            )
          ) : (
            <Badge variant="muted">Chưa đánh giá</Badge>
          )}
        </div>

        {lockMessage && (
          <p className="flex items-center gap-1 text-xs text-muted-foreground">
            <Lock className="size-3 shrink-0" aria-hidden="true" />
            <span>{lockMessage}</span>
          </p>
        )}
      </div>

      <div className="flex flex-wrap items-center gap-2">
        {canCreate && (
          <Button
            type="button"
            size="sm"
            className="min-h-11 gap-1.5 sm:min-h-9"
            disabled={disabled}
            onClick={onCreate}
          >
            <MessageSquarePlus className="size-3.5" aria-hidden="true" />
            Viết đánh giá
          </Button>
        )}

        {canEdit && (
          <Button
            type="button"
            variant="outline"
            size="sm"
            className="min-h-11 gap-1.5 sm:min-h-9"
            disabled={disabled}
            onClick={onEdit}
          >
            <Edit3 className="size-3.5" aria-hidden="true" />
            Chỉnh sửa
          </Button>
        )}

        {canDelete && (
          <Button
            type="button"
            variant="outline"
            size="sm"
            className="min-h-11 gap-1.5 border-destructive/30 text-destructive hover:bg-destructive/10 hover:text-destructive sm:min-h-9"
            disabled={disabled}
            onClick={onDelete}
          >
            <Trash2 className="size-3.5" aria-hidden="true" />
            Xóa
          </Button>
        )}
      </div>
    </div>
  )
}
