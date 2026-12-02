import { ChevronLeft, ChevronRight, Loader2 } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function ReviewPagination({
  page = 0,
  totalPages = 0,
  totalElements = 0,
  isFetching = false,
  onPageChange,
}) {
  if (totalPages <= 1) return null

  const canPrev = page > 0
  const canNext = page + 1 < totalPages

  return (
    <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-border/80 bg-card px-4 py-3">
      <div className="flex items-center gap-2 text-xs text-muted-foreground tabular-nums">
        <span>
          Trang <strong className="text-foreground">{page + 1}</strong> / {totalPages}
        </span>
        <span aria-hidden="true">·</span>
        <span>{totalElements} đánh giá</span>
        {isFetching && (
          <Loader2 className="size-3.5 animate-spin text-primary" aria-label="Đang tải trang" />
        )}
      </div>

      <div className="flex items-center gap-2">
        <Button
          type="button"
          variant="outline"
          size="sm"
          className="min-h-11 gap-1 px-3"
          disabled={!canPrev || isFetching}
          onClick={() => onPageChange?.(page - 1)}
          aria-label="Trang đánh giá trước"
        >
          <ChevronLeft className="size-4" aria-hidden="true" />
          Trước
        </Button>

        <Button
          type="button"
          variant="outline"
          size="sm"
          className="min-h-11 gap-1 px-3"
          disabled={!canNext || isFetching}
          onClick={() => onPageChange?.(page + 1)}
          aria-label="Trang đánh giá tiếp theo"
        >
          Sau
          <ChevronRight className="size-4" aria-hidden="true" />
        </Button>
      </div>
    </div>
  )
}
