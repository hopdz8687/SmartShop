import { useState } from 'react'
import { ChevronDown, ChevronUp, RotateCcw, Search, SlidersHorizontal, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { cn } from '@/lib/utils'

const PINNED_FILTER_OPTIONS = [
  { value: '', label: 'Tất cả' },
  { value: 'true', label: 'Đang ghim / ưu tiên' },
  { value: 'false', label: 'Không ưu tiên' },
]

const SORT_OPTIONS = [
  { value: 'newest', label: 'Mới nhất' },
  { value: 'oldest', label: 'Cũ nhất' },
  { value: 'priority', label: 'Ưu tiên cao nhất' },
]

export function AdminVideoFilters({
  keywordInput,
  userIdInput,
  productIdInput,
  pinnedOnly,
  sort,
  hasActiveFilters,
  onKeywordChange,
  onUserIdChange,
  onProductIdChange,
  onPinnedOnlyChange,
  onSortChange,
  onResetFilters,
}) {
  const [showAdvanced, setShowAdvanced] = useState(
    Boolean(userIdInput || productIdInput),
  )

  return (
    <div className="space-y-3 rounded-xl border border-border/80 bg-card p-4">
      <div className="flex flex-col gap-3 lg:flex-row lg:items-center">
        <div className="relative flex-1">
          <Search
            className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            type="search"
            value={keywordInput}
            onChange={(e) => onKeywordChange(e.target.value)}
            placeholder="Tìm theo mô tả video, tên/email người đăng hoặc tên sản phẩm..."
            className="h-10 pl-9 pr-9"
            aria-label="Tìm kiếm video"
          />
          {keywordInput && (
            <button
              type="button"
              onClick={() => onKeywordChange('')}
              className="absolute top-1/2 right-2.5 -translate-y-1/2 rounded-md p-1 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
              aria-label="Xóa từ khóa"
            >
              <X className="size-3.5" aria-hidden="true" />
            </button>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <select
            value={sort}
            onChange={(e) => onSortChange(e.target.value)}
            aria-label="Sắp xếp danh sách video"
            className="h-10 rounded-lg border border-input bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
          >
            {SORT_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                Sắp xếp: {option.label}
              </option>
            ))}
          </select>

          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => setShowAdvanced((prev) => !prev)}
            className="h-10 cursor-pointer gap-1.5 px-3"
          >
            <SlidersHorizontal className="size-4" aria-hidden="true" />
            Lọc theo ID
            {showAdvanced ? (
              <ChevronUp className="size-3.5" aria-hidden="true" />
            ) : (
              <ChevronDown className="size-3.5" aria-hidden="true" />
            )}
          </Button>

          {hasActiveFilters && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={onResetFilters}
              className="h-10 cursor-pointer gap-1.5 px-3 text-muted-foreground hover:text-foreground"
            >
              <RotateCcw className="size-3.5" aria-hidden="true" />
              Xóa bộ lọc
            </Button>
          )}
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        <span className="text-xs font-medium text-muted-foreground">Ưu tiên:</span>
        {PINNED_FILTER_OPTIONS.map((option) => {
          const isActive = pinnedOnly === option.value
          return (
            <button
              key={option.value || 'all'}
              type="button"
              onClick={() => onPinnedOnlyChange(option.value)}
              className={cn(
                'cursor-pointer rounded-full border px-3 py-1 text-xs font-medium transition-colors',
                isActive
                  ? 'border-primary bg-primary text-primary-foreground'
                  : 'border-border bg-background text-muted-foreground hover:bg-muted hover:text-foreground',
              )}
            >
              {option.label}
            </button>
          )
        })}
      </div>

      {showAdvanced && (
        <div className="grid grid-cols-1 gap-3 border-t border-border/70 pt-3 sm:grid-cols-2">
          <div className="space-y-1">
            <label
              htmlFor="admin-video-filter-user-id"
              className="text-xs font-medium text-muted-foreground"
            >
              User ID người đăng
            </label>
            <Input
              id="admin-video-filter-user-id"
              type="number"
              min="1"
              inputMode="numeric"
              value={userIdInput}
              onChange={(e) => onUserIdChange(e.target.value)}
              placeholder="Ví dụ: 12"
              className="h-9"
            />
          </div>
          <div className="space-y-1">
            <label
              htmlFor="admin-video-filter-product-id"
              className="text-xs font-medium text-muted-foreground"
            >
              Product ID liên kết
            </label>
            <Input
              id="admin-video-filter-product-id"
              type="number"
              min="1"
              inputMode="numeric"
              value={productIdInput}
              onChange={(e) => onProductIdChange(e.target.value)}
              placeholder="Ví dụ: 105"
              className="h-9"
            />
          </div>
        </div>
      )}
    </div>
  )
}
