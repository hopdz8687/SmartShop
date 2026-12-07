import { useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  Package,
  RefreshCw,
  RotateCcw,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { catalogApi } from '@/features/catalog/api/catalogApi'
import { ProductCard } from '@/features/catalog/components/ProductCard'
import { ProductCatalogFilters } from '@/features/catalog/components/ProductCatalogFilters'
import { formatMetricCount } from '@/features/catalog/utils/catalogFormatters'

export function StoreProductsTab({ storeId }) {
  const [keywordInput, setKeywordInput] = useState('')
  const [appliedKeyword, setAppliedKeyword] = useState('')
  const [categoryId, setCategoryId] = useState(null)
  const [minPrice, setMinPrice] = useState('')
  const [maxPrice, setMaxPrice] = useState('')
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
        minPrice: minPrice !== '' ? minPrice : undefined,
        maxPrice: maxPrice !== '' ? maxPrice : undefined,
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
        minPrice: minPrice !== '' ? minPrice : undefined,
        maxPrice: maxPrice !== '' ? maxPrice : undefined,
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
      minPrice !== '' ||
      maxPrice !== '' ||
      sort !== 'newest',
  )

  const handleSearchSubmit = (event) => {
    event.preventDefault()
    setAppliedKeyword(keywordInput.trim())
    setPage(0)
  }

  const handleClearKeyword = () => {
    setKeywordInput('')
    if (appliedKeyword) {
      setAppliedKeyword('')
      setPage(0)
    }
  }

  const handleSelectCategory = (nextCategoryId) => {
    setCategoryId(nextCategoryId)
    setPage(0)
  }

  const handleApplyPriceRange = (nextMin, nextMax) => {
    setMinPrice(nextMin)
    setMaxPrice(nextMax)
    setPage(0)
  }

  const handleClearPriceRange = () => {
    setMinPrice('')
    setMaxPrice('')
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
    setMinPrice('')
    setMaxPrice('')
    setSort('newest')
    setPage(0)
  }

  return (
    <section aria-label="Tìm kiếm và lọc sản phẩm của cửa hàng" className="space-y-4">
      <ProductCatalogFilters
        keywordInput={keywordInput}
        onKeywordInputChange={setKeywordInput}
        keyword={appliedKeyword}
        onSearchSubmit={handleSearchSubmit}
        onClearKeyword={handleClearKeyword}
        searchPlaceholder="Tìm sản phẩm trong Shop theo tên hoặc thương hiệu..."
        searchAriaLabel="Tìm sản phẩm trong Shop"
        categories={categories}
        categoriesLoading={categoriesQuery.isLoading}
        categoriesError={categoriesQuery.isError}
        onRetryCategories={() => categoriesQuery.refetch()}
        categoryId={categoryId}
        onCategoryChange={handleSelectCategory}
        minPrice={minPrice}
        maxPrice={maxPrice}
        onApplyPriceRange={handleApplyPriceRange}
        onClearPriceRange={handleClearPriceRange}
        sort={sort}
        onSortChange={handleSortChange}
        onResetAll={handleResetFilters}
      />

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
        <div className="grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-3 lg:grid-cols-4">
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
          <div className="grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-3 lg:grid-cols-4">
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
