import { Star } from 'lucide-react'
import { Skeleton } from '@/components/ui/skeleton'
import { StarRating } from '@/features/review/components/StarRating'
import { formatAverageRating } from '@/features/review/utils/reviewFormatters'
import { cn } from '@/lib/utils'

export function ReviewSummary({
  summary,
  isLoading,
  selectedRating,
  onSelectRating,
}) {
  if (isLoading) {
    return (
      <div className="grid gap-6 rounded-xl border border-border/80 bg-card p-5 md:grid-cols-[220px_1fr]">
        <div className="flex flex-col items-center justify-center gap-2 border-b border-border/60 pb-4 md:border-r md:border-b-0 md:pr-6 md:pb-0">
          <Skeleton className="h-10 w-24" />
          <Skeleton className="h-4 w-28" />
          <Skeleton className="h-4 w-20" />
        </div>
        <div className="space-y-2.5">
          {[5, 4, 3, 2, 1].map((s) => (
            <Skeleton key={s} className="h-6 w-full" />
          ))}
        </div>
      </div>
    )
  }

  const totalVisible = summary?.totalVisibleReviews ?? 0
  const average = formatAverageRating(summary?.averageRating ?? 0)
  const ratingCounts = summary?.ratingCounts || {}

  return (
    <div className="grid gap-6 rounded-xl border border-border/80 bg-card p-5 shadow-xs md:grid-cols-[220px_1fr]">
      <div className="flex flex-col items-center justify-center border-b border-border/60 pb-4 text-center md:border-r md:border-b-0 md:pr-6 md:pb-0">
        <div className="flex items-baseline gap-1">
          <span className="text-4xl font-bold tracking-tight text-foreground tabular-nums">
            {average}
          </span>
          <span className="text-sm font-medium text-muted-foreground">/ 5</span>
        </div>
        <div className="mt-2">
          <StarRating rating={summary?.averageRating ?? 0} size="lg" />
        </div>
        <p className="mt-2 text-xs font-medium text-muted-foreground tabular-nums">
          {totalVisible} đánh giá hiển thị
        </p>
      </div>

      <div className="flex flex-col justify-center gap-1.5" role="group" aria-label="Phân bố điểm đánh giá">
        {[5, 4, 3, 2, 1].map((star) => {
          const count = Number(ratingCounts[star] ?? ratingCounts[String(star)] ?? 0)
          const percentage = totalVisible > 0 ? Math.round((count / totalVisible) * 100) : 0
          const isSelected = selectedRating === star

          return (
            <button
              key={star}
              type="button"
              onClick={() => onSelectRating?.(isSelected ? null : star)}
              aria-pressed={isSelected}
              aria-label={`Lọc đánh giá ${star} sao (${count} đánh giá)`}
              className={cn(
                'group flex min-h-11 w-full items-center gap-3 rounded-lg px-2.5 text-left transition-colors focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50',
                isSelected
                  ? 'bg-secondary text-secondary-foreground'
                  : 'hover:bg-muted/70',
              )}
            >
              <span className="inline-flex w-12 shrink-0 items-center gap-1 text-xs font-medium tabular-nums">
                {star}
                <Star className="size-3.5 fill-star-filled text-star-filled" aria-hidden="true" />
              </span>

              <div className="h-2.5 flex-1 overflow-hidden rounded-full bg-muted">
                <div
                  className="h-full rounded-full bg-star-filled transition-[width] duration-300"
                  style={{ width: `${percentage}%` }}
                />
              </div>

              <span className="w-12 shrink-0 text-right text-xs text-muted-foreground tabular-nums">
                {count}
              </span>
            </button>
          )
        })}
      </div>
    </div>
  )
}
