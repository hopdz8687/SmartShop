import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  Package,
  RefreshCw,
  RotateCcw,
  Search,
  SlidersHorizontal,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { catalogApi } from '@/features/catalog/api/catalogApi'
import { ProductCard } from '@/features/catalog/components/ProductCard'
import { formatMetricCount } from '@/features/catalog/utils/catalogFormatters'

const STORE_SORT_OPTIONS = [
  { value: 'newest', label: 'Mới nhất' },
  { value: 'best_selling', label: 'Bán chạy' },
  { value: 'price_asc', label: 'Giá thấp đến cao' },
  { value: 'price_desc', label: 'Giá cao đến thấp' },
]

function validatePriceRange(minRaw, maxRaw) {
  const minTrimmed = String(minRaw ?? '').trim()
  const maxTrimmed = String(maxRaw ?? '').trim()

  const parsedMin = minTrimmed === '' ? null : Number(minTrimmed)
  const parsedMax = maxTrimmed === '' ? null : Number(maxTrimmed)

  if (parsedMin !== null && (!Number.isFinite(parsedMin) || parsedMin < 0)) {
    return {
      valid: false,
      error: 'Giá tối thiểu phải là số không âm hợp lệ.',
      minPrice: undefined,
      maxPrice: undefined,
    }
  }
  if (parsedMax !== null && (!Number.isFinite(parsedMax) || parsedMax < 0)) {
    return {
      valid: false,
      error: 'Giá tối đa phải là số không âm hợp lệ.',
      minPrice: undefined,
      maxPrice: undefined,
    }
  }
  if (parsedMin !== null && parsedMax !== null && parsedMin > parsedMax) {
    return {
      valid: false,
      error: 'Giá tối thiểu không được lớn hơn giá tối đa.',
      minPrice: undefined,
      maxPrice: undefined,
    }
  }

  return {
    valid: true,
    error: null,
    minPrice: parsedMin !== null ? parsedMin : undefined,
    maxPrice: parsedMax !== null ? parsedMax : undefined,
  }
}

export function StoreProductsTab({ storeId }) {
  const [keywordInput, setKeywordInput] = useState('')
  const [appliedKeyword, setAppliedKeyword] = useState('')
  const [categoryId, setCategoryId] = useState(null)
  const [minPriceInput, setMinPriceInput] = useState('')
  const [maxPriceInput, setMaxPriceInput] = useState('')
  const [appliedPrice, setAppliedPrice] = useState({ minPrice: undefined, maxPrice: undefined })
  const [priceError, setPriceError] = useState(null)
  const [sort, setSort] = useState('newest')
  const [page, setPage] = useState(0)

  const categoriesQuery = useQuery({
    queryKey: ['public', 'categories'],
    queryFn: async () => {
      const res = await catalogApi.getPublicCategories()
      return res.data || []
    },
  })

  const productsQuery = useQuery({
    queryKey: [
      'public',
      'stores',
      String(storeId),
      'products',
      {
        keyword: appliedKeyword || undefined,
        categoryId: categoryId || undefined,
        minPrice: appliedPrice.minPrice,
        maxPrice: appliedPrice.maxPrice,
        sort,
        page,
        size: 12,
      },
    ],
    queryFn: async () => {
      const res = await catalogApi.searchPublicProducts({
        storeId,
        keyword: appliedKeyword || undefined,
        categoryId: categoryId || undefined,
        minPrice: appliedPrice.minPrice,
        maxPrice: appliedPrice.maxPrice,
        sort,
        page,
        size: 12,
      })
      return res.data
    },
    enabled: Boolean(storeId),
  })

  const categories = categoriesQuery.data || []
  const pageData = productsQuery.data
  const products = pageData?.content ?? []
  const totalPages = pageData?.totalPages ?? 0
  const totalElements = Number(pageData?.totalElements ?? 0)

  const hasActiveFilters = Boolean(
    appliedKeyword ||
      categoryId !== null ||
      appliedPrice.minPrice !== undefined ||
      appliedPrice.maxPrice !== undefined ||
      sort !== 'newest',
  )

  const handleFilterSubmit = (event) => {
    event.preventDefault()
    const priceCheck = validatePriceRange(minPriceInput, maxPriceInput)
    if (!priceCheck.valid) {
      setPriceError(priceCheck.error)
      return
    }
    setPriceError(null)
    setAppliedKeyword(keywordInput.trim())
    setAppliedPrice({
      minPrice: priceCheck.minPrice,
      maxPrice: priceCheck.maxPrice,
    })
    setPage(0)
  }

  const handlePriceInputChange = (nextMin, nextMax) => {
    setMinPriceInput(nextMin)
    setMaxPriceInput(nextMax)
    const priceCheck = validatePriceRange(nextMin, nextMax)
    if (!priceCheck.valid) {
      setPriceError(priceCheck.error)
      return
    }
    setPriceError(null)
    setAppliedPrice({
      minPrice: priceCheck.minPrice,
      maxPrice: priceCheck.maxPrice,
    })
    setPage(0)
  }

  const handleSelectCategory = (nextCategoryId) => {
    setCategoryId(nextCategoryId)
    setPage(0)
  }

  const handleSortChange = (nextSort) => {
    setSort(nextSort)
    setPage(0)
  }

  const handleResetFilters = () => {
    setKeywordInput('')
    setAppliedKeyword('')
    setCategoryId(null)
    setMinPriceInput('')
    setMaxPriceInput('')
    setAppliedPrice({ minPrice: undefined, maxPrice: undefined })
    setPriceError(null)
    setSort('newest')
    setPage(0)
  }

  return (
    <section aria-label="Tìm kiếm và lọc sản phẩm của cửa hàng" className="space-y-4">
      <Card className="border-border/80 shadow-xs">
        <CardContent className="space-y-4 pt-5">
          <form onSubmit={handleFilterSubmit} className="space-y-3" noValidate>
            {/* Row 1: Search bar */}
            <div className="flex flex-col gap-2 sm:flex-row">
              <div className="relative flex-1">
                <Search
                  className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
                  aria-hidden="true"
                />
                <Input
                  value={keywordInput}
                  onChange={(e) => setKeywordInput(e.target.value)}
                  placeholder="Tìm sản phẩm trong Shop theo tên hoặc thương hiệu..."
                  aria-label="Tìm sản phẩm trong Shop"
                  className="pl-9"
                />
              </div>
              <Button type="submit" size="sm" className="h-9 shrink-0 cursor-pointer px-4">
                <Search className="size-3.5" aria-hidden="true" />
                Tìm kiếm
              </Button>
            </div>

            {/* Row 2: Price range & Sort */}
            <div className="grid gap-3 md:grid-cols-12">
              <div className="flex items-center gap-2 md:col-span-6">
                <span className="shrink-0 text-xs font-medium text-muted-foreground">
                  Khoảng giá:
                </span>
                <Input
                  type="number"
                  min={0}
                  value={minPriceInput}
                  onChange={(e) => handlePriceInputChange(e.target.value, maxPriceInput)}
                  placeholder="Giá từ"
                  aria-label="Giá tối thiểu"
                  aria-invalid={Boolean(priceError)}
                />
                <span className="text-muted-foreground">–</span>
                <Input
                  type="number"
                  min={0}
                  value={maxPriceInput}
                  onChange={(e) => handlePriceInputChange(minPriceInput, e.target.value)}
                  placeholder="Đến"
                  aria-label="Giá tối đa"
                  aria-invalid={Boolean(priceError)}
                />
              </div>

              <div className="flex items-center gap-2 md:col-span-6">
                <SlidersHorizontal
                  className="size-4 shrink-0 text-muted-foreground"
                  aria-hidden="true"
                />
                <label
                  htmlFor="store-products-sort"
                  className="shrink-0 text-xs font-medium text-muted-foreground"
                >
                  Sắp xếp:
                </label>
                <select
                  id="store-products-sort"
                  value={sort}
                  onChange={(e) => handleSortChange(e.target.value)}
                  className="h-9 flex-1 rounded-lg border border-input bg-card px-2.5 text-sm outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50"
                >
                  {STORE_SORT_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>

                {(hasActiveFilters || keywordInput || minPriceInput || maxPriceInput) && (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    onClick={handleResetFilters}
                    className="shrink-0 cursor-pointer text-xs text-primary"
                  >
                    <RotateCcw className="size-3.5" aria-hidden="true" />
                    Xóa bộ lọc
                  </Button>
                )}
              </div>
            </div>

            {priceError && (
              <p role="alert" className="text-xs font-medium text-destructive">
                {priceError}
              </p>
            )}
          </form>

          {/* Categories row */}
          <div className="flex flex-wrap items-center gap-2 border-t border-border/60 pt-3">
            <span className="text-xs font-medium text-muted-foreground">Danh mục:</span>
            <Button
              type="button"
              size="sm"
              variant={categoryId === null ? 'default' : 'outline'}
              onClick={() => handleSelectCategory(null)}
              className="h-7 cursor-pointer rounded-full px-3 text-xs"
            >
              Tất cả danh mục
            </Button>

            {categoriesQuery.isLoading ? (
              <div className="flex items-center gap-2">
                <Skeleton className="h-7 w-20 rounded-full" />
                <Skeleton className="h-7 w-24 rounded-full" />
              </div>
            ) : categoriesQuery.isError ? (
              <div className="flex items-center gap-2 text-xs text-destructive">
                <span>Không thể tải danh mục.</span>
                <button
                  type="button"
                  onClick={() => categoriesQuery.refetch()}
                  className="cursor-pointer font-semibold underline"
                >
                  Thử lại
                </button>
              </div>
            ) : (
              categories.map((cat) => (
                <Button
                  key={cat.id}
                  type="button"
                  size="sm"
                  variant={categoryId === cat.id ? 'default' : 'outline'}
                  onClick={() => handleSelectCategory(cat.id)}
                  className="h-7 cursor-pointer rounded-full px-3 text-xs"
                >
                  {cat.name}
                </Button>
              ))
            )}
          </div>
        </CardContent>
      </Card>

      {/* Results Header */}
      {!productsQuery.isLoading && !productsQuery.isError && (
        <div className="flex flex-wrap items-center justify-between gap-2 px-0.5 text-xs text-muted-foreground">
          <span>
            Tìm thấy{' '}
            <strong className="font-semibold text-foreground tabular-nums">
              {formatMetricCount(totalElements)}
            </strong>{' '}
            sản phẩm
            {appliedKeyword ? ` cho "${appliedKeyword}"` : ''}
          </span>
          {totalPages > 1 && (
            <span className="tabular-nums">
              Trang {page + 1} / {totalPages}
            </span>
          )}
        </div>
      )}

      {/* Results Grid / States */}
      {productsQuery.isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
          {Array.from({ length: 8 }).map((_, idx) => (
            <Skeleton key={idx} className="h-72 rounded-xl" />
          ))}
        </div>
      ) : productsQuery.isError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
            <span>
              {productsQuery.error?.message ||
                'Không thể tải danh sách sản phẩm của cửa hàng.'}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => productsQuery.refetch()}
              className="cursor-pointer bg-card"
            >
              <RefreshCw className="size-3.5" aria-hidden="true" />
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : products.length === 0 ? (
        <Card className="border-dashed border-border/80">
          <CardContent className="flex flex-col items-center justify-center gap-3 py-14 text-center">
            <Package className="size-9 text-muted-foreground/50" aria-hidden="true" />
            <div>
              <p className="font-medium text-foreground">
                {hasActiveFilters
                  ? 'Không tìm thấy sản phẩm phù hợp với bộ lọc'
                  : 'Cửa hàng chưa có sản phẩm nào đang mở bán'}
              </p>
              <p className="mt-1 text-xs text-muted-foreground">
                {hasActiveFilters
                  ? 'Thử thay đổi từ khóa, danh mục hoặc khoảng giá khác.'
                  : 'Vui lòng quay lại sau hoặc khám phá thêm các cửa hàng khác trên SmartShop.'}
              </p>
            </div>
            {hasActiveFilters && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={handleResetFilters}
                className="cursor-pointer"
              >
                <RotateCcw className="size-3.5" aria-hidden="true" />
                Xóa bộ lọc
              </Button>
            )}
          </CardContent>
        </Card>
      ) : (
        <>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
            {products.map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </div>

          {totalPages > 1 && (
            <div className="flex items-center justify-between border-t border-border/60 pt-4">
              <span className="text-xs text-muted-foreground tabular-nums">
                Trang {page + 1} / {totalPages}
              </span>
              <div className="flex items-center gap-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={page <= 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="cursor-pointer"
                >
                  <ChevronLeft className="size-4" aria-hidden="true" />
                  Trước
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={page + 1 >= totalPages}
                  onClick={() => setPage((p) => p + 1)}
                  className="cursor-pointer"
                >
                  Sau
                  <ChevronRight className="size-4" aria-hidden="true" />
                </Button>
              </div>
            </div>
          )}
        </>
      )}
    </section>
  )
}
