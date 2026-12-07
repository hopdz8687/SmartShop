import { useMemo, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  AlertCircle,
  ChevronLeft,
  ChevronRight,
  Loader2,
  Package,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { catalogApi } from '@/features/catalog/api/catalogApi'
import { ProductCard } from '@/features/catalog/components/ProductCard'
import { ProductCatalogFilters } from '@/features/catalog/components/ProductCatalogFilters'

export function ProductsPage() {
  const [keywordInput, setKeywordInput] = useState('')
  const [keyword, setKeyword] = useState('')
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
    queryKey: ['public', 'products', { keyword, categoryId, minPrice, maxPrice, sort, page }],
    queryFn: async () => {
      const res = await catalogApi.searchPublicProducts({
        keyword: keyword || undefined,
        categoryId: categoryId || undefined,
        minPrice: minPrice !== '' ? minPrice : undefined,
        maxPrice: maxPrice !== '' ? maxPrice : undefined,
        sort,
        page,
        size: 12,
      })
      return res.data
    },
  })

  const categories = useMemo(() => categoriesQuery.data || [], [categoriesQuery.data])
  const pageData = productsQuery.data
  const products = pageData?.content || []
  const totalPages = pageData?.totalPages ?? 0

  const handleSearchSubmit = (e) => {
    e.preventDefault()
    setKeyword(keywordInput.trim())
    setPage(0)
  }

  const handleClearKeyword = () => {
    setKeywordInput('')
    if (keyword) {
      setKeyword('')
      setPage(0)
    }
  }

  const handleSelectCategory = (id) => {
    setCategoryId(id)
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
    setKeyword('')
    setCategoryId(null)
    setMinPrice('')
    setMaxPrice('')
    setSort('newest')
    setPage(0)
  }

  return (
    <AppShell>
      <div className="space-y-3.5 md:space-y-5">
        {/* Compact Header */}
        <div className="flex items-center justify-between gap-3 md:items-end">
          <div className="min-w-0">
            <h1 className="text-lg font-bold tracking-tight text-slate-900 md:text-2xl">
              Khám phá sản phẩm
            </h1>
            <p className="mt-1 hidden text-sm text-slate-500 md:block">
              Tìm kiếm và lọc sản phẩm đang mở bán từ các gian hàng chính hãng trên SmartShop.
            </p>
          </div>
          {pageData && (
            <Badge
              variant="secondary"
              className="shrink-0 rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700 tabular-nums"
            >
              {pageData.totalElements} sản phẩm
            </Badge>
          )}
        </div>

        <ProductCatalogFilters
          keywordInput={keywordInput}
          onKeywordInputChange={setKeywordInput}
          keyword={keyword}
          onSearchSubmit={handleSearchSubmit}
          onClearKeyword={handleClearKeyword}
          searchPlaceholder="Tìm sản phẩm, thương hiệu..."
          searchAriaLabel="Từ khóa tìm kiếm"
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

        {/* Product Grid */}
        {productsQuery.isLoading ? (
          <div className="flex items-center justify-center gap-2 py-16 text-sm text-muted-foreground">
            <Loader2 className="size-5 animate-spin text-blue-600" aria-hidden="true" />
            Đang tải sản phẩm...
          </div>
        ) : productsQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải danh sách sản phẩm</AlertTitle>
            <AlertDescription>
              {productsQuery.error?.message || 'Vui lòng thử lại sau.'}
            </AlertDescription>
          </Alert>
        ) : products.length === 0 ? (
          <Card className="border-slate-200/80 shadow-xs">
            <CardContent className="flex flex-col items-center justify-center gap-3 py-16 text-center">
              <span className="flex size-12 items-center justify-center rounded-full bg-blue-50 text-blue-600">
                <Package className="size-6" aria-hidden="true" />
              </span>
              <div>
                <p className="font-semibold text-slate-900">
                  Không tìm thấy sản phẩm phù hợp
                </p>
                <p className="mt-1 text-sm text-slate-500">
                  Thử thay đổi từ khóa, khoảng giá hoặc chọn danh mục khác.
                </p>
              </div>
              <Button variant="outline" size="sm" onClick={handleResetFilters}>
                Xem tất cả sản phẩm
              </Button>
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
              <div className="flex items-center justify-between border-t border-slate-200/80 pt-4">
                <span className="text-xs text-slate-500">
                  Trang {page + 1} / {totalPages}
                </span>
                <div className="flex gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={page === 0}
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
      </div>
    </AppShell>
  )
}
