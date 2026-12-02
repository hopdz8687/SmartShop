import { Clock, MessageSquareText, RotateCcw, Star } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { REVIEW_MEDIA_FILTERS } from '@/features/review/utils/reviewFormatters'
import { cn } from '@/lib/utils'

export function ReviewFilterBar({
  filters,
  summary,
  onChangeFilters,
  onResetFilters,
}) {
  const hasActiveFilters =
    filters.rating !== null ||
    filters.mediaFilter !== 'ALL' ||
    filters.hasComment === true

  const getMediaCount = (value) => {
    if (!summary) return null
    if (value === 'ALL') return summary.totalVisibleReviews ?? 0
    if (value === 'IMAGE') return summary.withImageCount ?? 0
    if (value === 'VIDEO') return summary.withVideoCount ?? 0
    if (value === 'IMAGE_AND_VIDEO') return summary.withImageAndVideoCount ?? 0
    return null
  }

  return (
    <div className="space-y-3 rounded-xl border border-border/80 bg-card p-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Lọc theo phương tiện">
          {REVIEW_MEDIA_FILTERS.map((option) => {
            const active = filters.mediaFilter === option.value
            const count = getMediaCount(option.value)

            return (
              <button
                key={option.value}
                type="button"
                aria-pressed={active}
                onClick={() =>
                  onChangeFilters({
                    ...filters,
                    mediaFilter: option.value,
                    page: 0,
                  })
                }
                className={cn(
                  'inline-flex min-h-11 items-center gap-1.5 rounded-lg border px-3.5 text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
                  active
                    ? 'border-primary bg-secondary text-secondary-foreground'
                    : 'border-border bg-card text-foreground hover:bg-muted/70',
                )}
              >
                <span>{option.label}</span>
                {typeof count === 'number' && (
                  <span className="text-muted-foreground tabular-nums">({count})</span>
                )}
              </button>
            )
          })}
        </div>

        <div className="flex items-center gap-2">
          <Badge variant="muted" className="min-h-8 px-2.5 text-xs">
            <Clock className="size-3.5" aria-hidden="true" />
            Mới nhất
          </Badge>
          {hasActiveFilters && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              className="min-h-11 gap-1.5 text-xs text-muted-foreground hover:text-foreground"
              onClick={onResetFilters}
            >
              <RotateCcw className="size-3.5" aria-hidden="true" />
              Đặt lại
            </Button>
          )}
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2 border-t border-border/60 pt-3">
        <div className="flex flex-wrap items-center gap-2" role="group" aria-label="Lọc theo số sao">
          <button
            type="button"
            aria-pressed={filters.rating === null}
            onClick={() => onChangeFilters({ ...filters, rating: null, page: 0 })}
            className={cn(
              'inline-flex min-h-11 items-center rounded-lg border px-3 text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
              filters.rating === null
                ? 'border-primary bg-secondary text-secondary-foreground'
                : 'border-border bg-card text-foreground hover:bg-muted/70',
            )}
          >
            Tất cả sao
          </button>

          {[5, 4, 3, 2, 1].map((star) => {
            const active = filters.rating === star
            return (
              <button
                key={star}
                type="button"
                aria-pressed={active}
                onClick={() =>
                  onChangeFilters({
                    ...filters,
                    rating: active ? null : star,
                    page: 0,
                  })
                }
                className={cn(
                  'inline-flex min-h-11 items-center gap-1 rounded-lg border px-3 text-xs font-medium transition-colors tabular-nums focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
                  active
                    ? 'border-primary bg-secondary text-secondary-foreground'
                    : 'border-border bg-card text-foreground hover:bg-muted/70',
                )}
              >
                <span>{star}</span>
                <Star className="size-3.5 fill-star-filled text-star-filled" aria-hidden="true" />
              </button>
            )
          })}
        </div>

        <button
          type="button"
          aria-pressed={filters.hasComment === true}
          onClick={() =>
            onChangeFilters({
              ...filters,
              hasComment: filters.hasComment === true ? null : true,
              page: 0,
            })
          }
          className={cn(
            'inline-flex min-h-11 items-center gap-1.5 rounded-lg border px-3.5 text-xs font-medium transition-colors focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
            filters.hasComment === true
              ? 'border-primary bg-secondary text-secondary-foreground'
              : 'border-border bg-card text-foreground hover:bg-muted/70',
          )}
        >
          <MessageSquareText className="size-3.5" aria-hidden="true" />
          Có bình luận
        </button>
      </div>
    </div>
  )
}
