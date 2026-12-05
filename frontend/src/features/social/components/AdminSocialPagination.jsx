import { ChevronLeft, ChevronRight, Loader2 } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function AdminSocialPagination({
  page = 0,
  totalPages = 0,
  totalElements = 0,
  size = 20,
  itemLabel = 'báo cáo',
  disabled = false,
  isFetching = false,
  onPageChange,
}) {
  const safeTotalElements = Math.max(0, Number(totalElements) || 0)
  const safeTotalPages = Math.max(0, Number(totalPages) || 0)
  if (safeTotalPages === 0 || safeTotalElements === 0) {
    return null
  }

  const safePage = Math.max(0, Math.min(safeTotalPages - 1, Number(page) || 0))
  const safeSize = Math.max(1, Number(size) || 20)
  const canPrev = safePage > 0
  const canNext = safePage + 1 < safeTotalPages
  const isLocked = disabled || isFetching

  const goToPage = (targetPage) => {
    if (isLocked) return
    const clamped = Math.max(0, Math.min(safeTotalPages - 1, targetPage))
    if (clamped !== safePage) {
      onPageChange?.(clamped)
    }
  }

  return (
    <nav
      aria-label="Phân trang danh sách"
      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-border/80 bg-card px-4 py-3"
    >
      <div className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground tabular-nums">
        <span>
          Trang <strong className="text-foreground">{safePage + 1}</strong> / {safeTotalPages}
        </span>
        <span aria-hidden="true">·</span>
        <span>
          {safeTotalElements.toLocaleString('vi-VN')} {itemLabel} (tối đa {safeSize}/trang)
        </span>
        {isFetching && (
          <Loader2
            className="size-3.5 animate-spin text-primary"
            aria-label="Đang tải trang"
          />
        )}
      </div>

      <div className="flex items-center gap-2">
        <Button
          type="button"
          variant="outline"
          size="sm"
          className="min-h-9 cursor-pointer gap-1 px-3"
          disabled={!canPrev || isLocked}
          onClick={() => goToPage(safePage - 1)}
          aria-label="Trang trước"
        >
          <ChevronLeft className="size-4" aria-hidden="true" />
          Trang trước
        </Button>

        <Button
          type="button"
          variant="outline"
          size="sm"
          className="min-h-9 cursor-pointer gap-1 px-3"
          disabled={!canNext || isLocked}
          onClick={() => goToPage(safePage + 1)}
          aria-label="Trang sau"
        >
          Trang sau
          <ChevronRight className="size-4" aria-hidden="true" />
        </Button>
      </div>
    </nav>
  )
}
