import { Star } from 'lucide-react'
import { cn } from '@/lib/utils'

const SIZE_CLASSES = {
  sm: 'size-3.5',
  md: 'size-4',
  lg: 'size-5',
}

export function StarRating({ rating = 0, size = 'md', className }) {
  const safeRating = Math.max(0, Math.min(5, Number(rating) || 0))
  const iconClass = SIZE_CLASSES[size] || SIZE_CLASSES.md

  return (
    <div
      className={cn('inline-flex items-center gap-0.5', className)}
      role="img"
      aria-label={`Đánh giá ${safeRating} trên 5 sao`}
    >
      {[1, 2, 3, 4, 5].map((star) => {
        const filled = star <= Math.round(safeRating)
        return (
          <Star
            key={star}
            className={cn(
              iconClass,
              filled
                ? 'fill-star-filled text-star-filled'
                : 'fill-transparent text-star-empty',
            )}
            aria-hidden="true"
          />
        )
      })}
    </div>
  )
}
