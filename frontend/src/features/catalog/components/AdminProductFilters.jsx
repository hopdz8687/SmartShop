import { RotateCcw, Search, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import {
  ADMIN_PRODUCT_SORT_OPTIONS,
  ADMIN_PRODUCT_STATUS_OPTIONS,
} from '@/features/catalog/utils/adminProductFormatters'
import { cn } from '@/lib/utils'

const PINNED_OPTIONS = [
  { value: '', label: 'Tất cả' },
  { value: 'true', label: 'Đang ghim / ưu tiên' },
  { value: 'false', label: 'Không ưu tiên' },
]

export function AdminProductFilters({
  keywordInput,
  status,
  categoryId,
  storeIdInput,
  pinnedOnly,
  includeDeleted,
  sort,
  categories = [],
  hasActiveFilters,
  onKeywordChange,
  onStatusChange,
  onCategoryChange,
  onStoreIdChange,
  onPinnedOnlyChange,
  onIncludeDeletedChange,
  onSortChange,
  onResetFilters,
}) {
  return (
    <div className="space-y-3 rounded-xl border border-border/80 bg-card p-4">
      <div className="grid grid-cols-1 gap-3 lg:grid-cols-12">
        <div className="relative lg:col-span-5">
          <Search
            className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            type="search"
            value={keywordInput}
            onChange={(e) => onKeywordChange(e.target.value)}
            placeholder="Tìm tên sản phẩm, thương hiệu, SKU biến thể, cửa hàng..."
            aria-label="Tìm kiếm sản phẩm"
            className="h-10 pl-9 pr-9"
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

        <select
          value={status}
          onChange={(e) => onStatusChange(e.target.value)}
          aria-label="Lọc theo trạng thái"
          className="h-10 rounded-lg border border-input bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring lg:col-span-2"
        >
          {ADMIN_PRODUCT_STATUS_OPTIONS.map((opt) => (
            <option key={opt.value || 'all'} value={opt.value}>
              {opt.label}
            </option>
          ))}
        </select>

        <select
          value={categoryId}
          onChange={(e) => onCategoryChange(e.target.value)}
          aria-label="Lọc theo danh mục"
          className="h-10 rounded-lg border border-input bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring lg:col-span-2"
        >
          <option value="">Tất cả danh mục</option>
          {categories.map((cat) => (
            <option key={cat.id} value={String(cat.id)}>
              {cat.name}
            </option>
          ))}
        </select>

        <Input
          type="number"
          min="1"
          inputMode="numeric"
          value={storeIdInput}
          onChange={(e) => onStoreIdChange(e.target.value)}
          placeholder="Store ID..."
          aria-label="Lọc theo Store ID"
          className="h-10 lg:col-span-1"
        />

        <select
          value={sort}
          onChange={(e) => onSortChange(e.target.value)}
          aria-label="Sắp xếp sản phẩm"
          className="h-10 rounded-lg border border-input bg-background px-3 text-sm text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring lg:col-span-2"
        >
          {ADMIN_PRODUCT_SORT_OPTIONS.map((opt) => (
            <option key={opt.value} value={opt.value}>
              {opt.label}
            </option>
          ))}
        </select>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3 border-t border-border/60 pt-3">
        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs font-medium text-muted-foreground">Ưu tiên:</span>
          {PINNED_OPTIONS.map((opt) => {
            const isActive = pinnedOnly === opt.value
            return (
              <button
                key={opt.value || 'all'}
                type="button"
                onClick={() => onPinnedOnlyChange(opt.value)}
                className={cn(
                  'cursor-pointer rounded-full border px-3 py-1 text-xs font-medium transition-colors',
                  isActive
                    ? 'border-primary bg-primary text-primary-foreground'
                    : 'border-border bg-background text-muted-foreground hover:bg-muted hover:text-foreground',
                )}
              >
                {opt.label}
              </button>
            )
          })}
        </div>

        <div className="flex flex-wrap items-center gap-3">
          <label className="flex cursor-pointer items-center gap-2 text-xs font-medium text-foreground">
            <input
              type="checkbox"
              checked={includeDeleted}
              onChange={(e) => onIncludeDeletedChange(e.target.checked)}
              className="size-3.5 accent-primary"
            />
            Hiển thị sản phẩm đã xóa mềm
          </label>

          {hasActiveFilters && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              onClick={onResetFilters}
              className="h-8 cursor-pointer gap-1.5 px-2.5 text-xs text-muted-foreground hover:text-foreground"
            >
              <RotateCcw className="size-3.5" aria-hidden="true" />
              Xóa bộ lọc
            </Button>
          )}
        </div>
      </div>
    </div>
  )
}
