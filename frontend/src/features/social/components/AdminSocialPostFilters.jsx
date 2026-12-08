import { useId } from 'react'
import { RefreshCw, RotateCcw, Search } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { SOCIAL_POST_STATUS_LABELS } from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const POST_STATUS_OPTIONS = [
  { value: '', label: 'Tất cả' },
  { value: 'PUBLISHED', label: SOCIAL_POST_STATUS_LABELS.PUBLISHED },
  { value: 'HIDDEN', label: SOCIAL_POST_STATUS_LABELS.HIDDEN },
  { value: 'DELETED', label: SOCIAL_POST_STATUS_LABELS.DELETED },
]

const HAS_MEDIA_OPTIONS = [
  { value: '', label: 'Tất cả Media' },
  { value: 'true', label: 'Có Media' },
  { value: 'false', label: 'Không có Media' },
]

const SORT_OPTIONS = [
  { value: 'newest', label: 'Mới nhất' },
  { value: 'oldest', label: 'Cũ nhất' },
  { value: 'updated', label: 'Cập nhật gần nhất' },
]

const SIZE_OPTIONS = [10, 20, 50]

export function AdminSocialPostFilters({
  keywordInput,
  status,
  hasMedia,
  authorUserIdInput,
  authorIdError,
  sort,
  size,
  hasActiveFilters,
  isFetching,
  onKeywordChange,
  onStatusChange,
  onHasMediaChange,
  onAuthorUserIdChange,
  onSortChange,
  onSizeChange,
  onResetFilters,
  onRefresh,
}) {
  const keywordId = useId()
  const authorIdInputId = useId()
  const hasMediaId = useId()
  const sortId = useId()
  const sizeId = useId()

  return (
    <Card className="border-border/80 bg-card">
      <CardContent className="space-y-4 p-4 sm:p-5">
        <div className="grid grid-cols-1 gap-3 md:grid-cols-12">
          <div className="space-y-1.5 md:col-span-5">
            <Label htmlFor={keywordId} className="text-xs font-medium text-muted-foreground">
              Tìm kiếm nội dung hoặc tác giả
            </Label>
            <div className="relative">
              <Search
                className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
                aria-hidden="true"
              />
              <Input
                id={keywordId}
                type="text"
                value={keywordInput}
                onChange={(event) => onKeywordChange(event.target.value)}
                placeholder="Nhập từ khóa nội dung, tên, email, username..."
                className="pl-9"
              />
            </div>
          </div>

          <div className="space-y-1.5 md:col-span-3">
            <Label htmlFor={authorIdInputId} className="text-xs font-medium text-muted-foreground">
              Author User ID
            </Label>
            <Input
              id={authorIdInputId}
              type="text"
              inputMode="numeric"
              value={authorUserIdInput}
              aria-invalid={Boolean(authorIdError)}
              onChange={(event) => onAuthorUserIdChange(event.target.value)}
              placeholder="VD: 12"
            />
          </div>

          <div className="space-y-1.5 md:col-span-2">
            <Label htmlFor={hasMediaId} className="text-xs font-medium text-muted-foreground">
              Media đính kèm
            </Label>
            <select
              id={hasMediaId}
              value={hasMedia}
              onChange={(event) => onHasMediaChange(event.target.value)}
              className="flex h-9 w-full rounded-md border border-input bg-background px-3 py-1 text-sm shadow-xs transition-colors focus-visible:ring-1 focus-visible:ring-ring focus-visible:outline-none"
            >
              {HAS_MEDIA_OPTIONS.map((option) => (
                <option key={option.value || 'ALL'} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </div>

          <div className="space-y-1.5 md:col-span-2">
            <Label htmlFor={sortId} className="text-xs font-medium text-muted-foreground">
              Sắp xếp
            </Label>
            <select
              id={sortId}
              value={sort}
              onChange={(event) => onSortChange(event.target.value)}
              className="flex h-9 w-full rounded-md border border-input bg-background px-3 py-1 text-sm shadow-xs transition-colors focus-visible:ring-1 focus-visible:ring-ring focus-visible:outline-none"
            >
              {SORT_OPTIONS.map((option) => (
                <option key={option.value} value={option.value}>
                  {option.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        <div className="flex flex-col gap-3 border-t border-border/60 pt-3 sm:flex-row sm:items-center sm:justify-between">
          <div
            role="group"
            aria-label="Lọc bài viết theo trạng thái"
            className="flex flex-wrap items-center gap-2"
          >
            {POST_STATUS_OPTIONS.map((option) => {
              const isSelected = status === option.value
              return (
                <Button
                  key={option.value || 'ALL'}
                  type="button"
                  variant={isSelected ? 'default' : 'outline'}
                  size="sm"
                  aria-pressed={isSelected}
                  onClick={() => onStatusChange(option.value)}
                  className="cursor-pointer rounded-full"
                >
                  {option.label}
                </Button>
              )
            })}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <div className="flex items-center gap-1.5">
              <Label htmlFor={sizeId} className="text-xs text-muted-foreground">
                Hiển thị
              </Label>
              <select
                id={sizeId}
                value={size}
                onChange={(event) => onSizeChange(Number(event.target.value))}
                className="h-8 rounded-md border border-input bg-background px-2 text-xs shadow-xs focus-visible:ring-1 focus-visible:ring-ring focus-visible:outline-none"
              >
                {SIZE_OPTIONS.map((num) => (
                  <option key={num} value={num}>
                    {num}/trang
                  </option>
                ))}
              </select>
            </div>

            {hasActiveFilters && (
              <Button
                type="button"
                variant="ghost"
                size="sm"
                onClick={onResetFilters}
                className="cursor-pointer gap-1.5 text-muted-foreground"
              >
                <RotateCcw className="size-3.5" aria-hidden="true" />
                Xóa bộ lọc
              </Button>
            )}

            <Button
              type="button"
              variant="outline"
              size="sm"
              disabled={isFetching}
              onClick={onRefresh}
              className="cursor-pointer gap-1.5"
            >
              <RefreshCw
                className={cn('size-3.5', isFetching && 'animate-spin')}
                aria-hidden="true"
              />
              Làm mới
            </Button>
          </div>
        </div>
      </CardContent>
    </Card>
  )
}
