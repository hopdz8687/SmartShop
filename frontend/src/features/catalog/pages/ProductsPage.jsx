import { useEffect, useMemo, useRef, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  AlertCircle,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Loader2,
  Package,
  Search,
  SlidersHorizontal,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { catalogApi } from '@/features/catalog/api/catalogApi'
import { ProductCard } from '@/features/catalog/components/ProductCard'

const SORT_OPTIONS = [
  { value: 'newest', label: 'Mới nhất' },
  { value: 'price_asc', label: 'Giá thấp đến cao' },
  { value: 'price_desc', label: 'Giá cao đến thấp' },
]

const PRICE_PRESETS = [
  { id: 'under-5m', label: 'Dưới 5 triệu', min: '', max: '5000000' },
  { id: '5m-15m', label: '5 – 15 triệu', min: '5000000', max: '15000000' },
  { id: 'over-15m', label: 'Trên 15 triệu', min: '15000000', max: '' },
]

function formatVndCompact(value) {
  const num = Number(value)
  if (!Number.isFinite(num) || value === '') return ''
  return `${new Intl.NumberFormat('vi-VN').format(num)} ₫`
}

function formatPriceRangeLabel(min, max) {
  if (min !== '' && max !== '') {
    return `${formatVndCompact(min)} – ${formatVndCompact(max)}`
  }
  if (min !== '') {
    return `Từ ${formatVndCompact(min)}`
  }
  if (max !== '') {
    return `Dưới ${formatVndCompact(max)}`
  }
  return ''
}

export function ProductsPage() {
  const [keywordInput, setKeywordInput] = useState('')
  const [keyword, setKeyword] = useState('')
  const [categoryId, setCategoryId] = useState(null)
  const [minPrice, setMinPrice] = useState('')
  const [maxPrice, setMaxPrice] = useState('')
  const [sort, setSort] = useState('newest')
  const [page, setPage] = useState(0)

  const [pricePopoverOpen, setPricePopoverOpen] = useState(false)
  const [mobileFilterOpen, setMobileFilterOpen] = useState(false)
  const [draftMinPrice, setDraftMinPrice] = useState('')
  const [draftMaxPrice, setDraftMaxPrice] = useState('')
  const [draftSort, setDraftSort] = useState('newest')

  const pricePopoverRef = useRef(null)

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

  const hasPriceFilter = minPrice !== '' || maxPrice !== ''
  const activePriceLabel = useMemo(
    () => formatPriceRangeLabel(minPrice, maxPrice),
    [minPrice, maxPrice],
  )
  const selectedCategoryName = useMemo(() => {
    if (categoryId === null) return null
    return categories.find((cat) => cat.id === categoryId)?.name || 'Danh mục'
  }, [categories, categoryId])

  const hasActiveChips = Boolean(keyword || categoryId !== null || hasPriceFilter)
  const mobileSheetFilterCount = (hasPriceFilter ? 1 : 0) + (sort !== 'newest' ? 1 : 0)

  useEffect(() => {
    if (!pricePopoverOpen) return undefined
    const handlePointerDown = (event) => {
      if (pricePopoverRef.current && !pricePopoverRef.current.contains(event.target)) {
        setPricePopoverOpen(false)
      }
    }
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setPricePopoverOpen(false)
      }
    }
    document.addEventListener('mousedown', handlePointerDown)
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('mousedown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [pricePopoverOpen])

  useEffect(() => {
    if (!mobileFilterOpen) return undefined
    const prevOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setMobileFilterOpen(false)
      }
    }
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.body.style.overflow = prevOverflow
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [mobileFilterOpen])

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

  const handleOpenPricePopover = () => {
    setDraftMinPrice(minPrice)
    setDraftMaxPrice(maxPrice)
    setPricePopoverOpen((prev) => !prev)
  }

  const handleApplyDesktopPrice = () => {
    setMinPrice(draftMinPrice)
    setMaxPrice(draftMaxPrice)
    setPage(0)
    setPricePopoverOpen(false)
  }

  const handleResetDesktopPrice = () => {
    setDraftMinPrice('')
    setDraftMaxPrice('')
    setMinPrice('')
    setMaxPrice('')
    setPage(0)
    setPricePopoverOpen(false)
  }

  const handleOpenMobileFilter = () => {
    setDraftMinPrice(minPrice)
    setDraftMaxPrice(maxPrice)
    setDraftSort(sort)
    setMobileFilterOpen(true)
  }

  const handleApplyMobileFilter = () => {
    setMinPrice(draftMinPrice)
    setMaxPrice(draftMaxPrice)
    setSort(draftSort)
    setPage(0)
    setMobileFilterOpen(false)
  }

  const handleResetMobileSheet = () => {
    setDraftMinPrice('')
    setDraftMaxPrice('')
    setDraftSort('newest')
    setMinPrice('')
    setMaxPrice('')
    setSort('newest')
    setPage(0)
    setMobileFilterOpen(false)
  }

  const handleResetFilters = () => {
    setKeywordInput('')
    setKeyword('')
    setCategoryId(null)
    setMinPrice('')
    setMaxPrice('')
    setDraftMinPrice('')
    setDraftMaxPrice('')
    setSort('newest')
    setDraftSort('newest')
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

        {/* Clean Compact Top-Bar */}
        <div className="space-y-2.5">
          <form
            onSubmit={handleSearchSubmit}
            className="rounded-2xl border border-slate-200/90 bg-white p-2 shadow-xs md:p-2.5"
          >
            <div className="flex items-center gap-2">
              <div className="relative min-w-0 flex-1">
                <Search
                  className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-slate-400"
                  aria-hidden="true"
                />
                <Input
                  value={keywordInput}
                  onChange={(e) => setKeywordInput(e.target.value)}
                  placeholder="Tìm sản phẩm, thương hiệu..."
                  aria-label="Từ khóa tìm kiếm"
                  className="h-9 rounded-xl border-slate-200 bg-slate-50/70 pr-8 pl-9 text-sm focus-visible:bg-white"
                />
                {keywordInput && (
                  <button
                    type="button"
                    onClick={handleClearKeyword}
                    aria-label="Xóa từ khóa tìm kiếm"
                    className="absolute top-1/2 right-2.5 flex size-5 -translate-y-1/2 cursor-pointer items-center justify-center rounded-full text-slate-400 hover:bg-slate-200/70 hover:text-slate-700"
                  >
                    <X className="size-3.5" aria-hidden="true" />
                  </button>
                )}
              </div>

              {/* Desktop Price Popover */}
              <div ref={pricePopoverRef} className="relative hidden md:block">
                <Button
                  type="button"
                  variant="outline"
                  onClick={handleOpenPricePopover}
                  aria-expanded={pricePopoverOpen}
                  aria-haspopup="dialog"
                  className={`h-9 cursor-pointer gap-1.5 rounded-xl px-3 text-sm font-medium ${
                    hasPriceFilter
                      ? 'border-blue-300 bg-blue-50/80 text-blue-700 hover:bg-blue-50'
                      : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                  }`}
                >
                  <span className="max-w-[170px] truncate">
                    {hasPriceFilter ? activePriceLabel : 'Khoảng giá'}
                  </span>
                  {hasPriceFilter && (
                    <span className="size-1.5 shrink-0 rounded-full bg-blue-600" />
                  )}
                  <ChevronDown
                    className={`size-3.5 shrink-0 transition-transform ${
                      pricePopoverOpen ? 'rotate-180' : ''
                    }`}
                    aria-hidden="true"
                  />
                </Button>

                {pricePopoverOpen && (
                  <div
                    role="dialog"
                    aria-label="Chọn khoảng giá"
                    className="absolute top-full right-0 z-40 mt-2 w-80 rounded-2xl border border-slate-200 bg-white p-4 shadow-xl"
                  >
                    <div className="space-y-3">
                      <p className="text-xs font-semibold tracking-wide text-slate-700 uppercase">
                        Khoảng giá (VNĐ)
                      </p>

                      <div className="flex items-center gap-2">
                        <Input
                          type="number"
                          min={0}
                          value={draftMinPrice}
                          onChange={(e) => setDraftMinPrice(e.target.value)}
                          placeholder="Giá từ"
                          aria-label="Giá tối thiểu"
                          className="h-9 text-sm"
                        />
                        <span className="text-slate-400">–</span>
                        <Input
                          type="number"
                          min={0}
                          value={draftMaxPrice}
                          onChange={(e) => setDraftMaxPrice(e.target.value)}
                          placeholder="Đến"
                          aria-label="Giá tối đa"
                          className="h-9 text-sm"
                        />
                      </div>

                      <div className="flex flex-wrap gap-1.5">
                        {PRICE_PRESETS.map((preset) => {
                          const isPresetActive =
                            draftMinPrice === preset.min && draftMaxPrice === preset.max
                          return (
                            <button
                              key={preset.id}
                              type="button"
                              onClick={() => {
                                setDraftMinPrice(preset.min)
                                setDraftMaxPrice(preset.max)
                              }}
                              className={`cursor-pointer rounded-full border px-2.5 py-1 text-xs font-medium transition-colors ${
                                isPresetActive
                                  ? 'border-blue-600 bg-blue-50 text-blue-700'
                                  : 'border-slate-200 bg-slate-50 text-slate-600 hover:border-slate-300 hover:bg-slate-100'
                              }`}
                            >
                              {preset.label}
                            </button>
                          )
                        })}
                      </div>

                      <div className="flex items-center justify-end gap-2 border-t border-slate-100 pt-3">
                        <Button
                          type="button"
                          variant="ghost"
                          size="sm"
                          onClick={handleResetDesktopPrice}
                          className="h-8 cursor-pointer text-xs text-slate-600"
                        >
                          Đặt lại
                        </Button>
                        <Button
                          type="button"
                          size="sm"
                          onClick={handleApplyDesktopPrice}
                          className="h-8 cursor-pointer rounded-lg bg-blue-600 px-3.5 text-xs font-semibold text-white hover:bg-blue-700"
                        >
                          Áp dụng
                        </Button>
                      </div>
                    </div>
                  </div>
                )}
              </div>

              {/* Desktop Sort */}
              <div className="hidden items-center md:flex">
                <select
                  value={sort}
                  onChange={(e) => {
                    setSort(e.target.value)
                    setPage(0)
                  }}
                  aria-label="Sắp xếp sản phẩm"
                  className="h-9 cursor-pointer rounded-xl border border-slate-200 bg-white px-3 text-sm font-medium text-slate-700 outline-none focus-visible:border-blue-500 focus-visible:ring-2 focus-visible:ring-blue-500/20"
                >
                  {SORT_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
              </div>

              {/* Desktop Search Submit */}
              <Button
                type="submit"
                className="hidden h-9 cursor-pointer rounded-xl bg-blue-600 px-4 text-sm font-semibold text-white hover:bg-blue-700 md:inline-flex"
              >
                Tìm
              </Button>

              {/* Mobile Filter Sheet Trigger */}
              <Button
                type="button"
                variant="outline"
                onClick={handleOpenMobileFilter}
                aria-label="Mở bộ lọc"
                className={`relative h-9 shrink-0 cursor-pointer gap-1.5 rounded-xl px-3 text-xs font-medium md:hidden ${
                  mobileSheetFilterCount > 0
                    ? 'border-blue-300 bg-blue-50 text-blue-700'
                    : 'border-slate-200 bg-white text-slate-700'
                }`}
              >
                <SlidersHorizontal className="size-4" aria-hidden="true" />
                <span>Bộ lọc</span>
                {mobileSheetFilterCount > 0 && (
                  <span className="inline-flex size-4 items-center justify-center rounded-full bg-blue-600 text-[10px] font-bold text-white">
                    {mobileSheetFilterCount}
                  </span>
                )}
              </Button>
            </div>
          </form>

          {/* 1-Row Horizontal Scrollable Categories */}
          <div className="flex flex-nowrap items-center gap-2 overflow-x-auto pb-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
            <Button
              type="button"
              size="sm"
              variant={categoryId === null ? 'default' : 'outline'}
              onClick={() => handleSelectCategory(null)}
              className={`h-8 shrink-0 cursor-pointer rounded-full px-3.5 text-xs font-medium ${
                categoryId === null
                  ? 'bg-blue-600 text-white hover:bg-blue-700'
                  : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
              }`}
            >
              Tất cả
            </Button>
            {categories.map((cat) => {
              const isSelected = categoryId === cat.id
              return (
                <Button
                  key={cat.id}
                  type="button"
                  size="sm"
                  variant={isSelected ? 'default' : 'outline'}
                  onClick={() => handleSelectCategory(cat.id)}
                  className={`h-8 shrink-0 cursor-pointer rounded-full px-3.5 text-xs font-medium ${
                    isSelected
                      ? 'bg-blue-600 text-white hover:bg-blue-700'
                      : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                  }`}
                >
                  {cat.name}
                </Button>
              )
            })}
          </div>

          {/* Active Filter Chips */}
          {hasActiveChips && (
            <div className="flex flex-wrap items-center gap-1.5">
              {keyword && (
                <span className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-blue-50 px-2.5 py-1 text-xs font-medium text-blue-700">
                  <span>Từ khóa: &ldquo;{keyword}&rdquo;</span>
                  <button
                    type="button"
                    onClick={handleClearKeyword}
                    aria-label="Gỡ bộ lọc từ khóa"
                    className="cursor-pointer rounded-full p-0.5 hover:bg-blue-100"
                  >
                    <X className="size-3" aria-hidden="true" />
                  </button>
                </span>
              )}

              {categoryId !== null && (
                <span className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-blue-50 px-2.5 py-1 text-xs font-medium text-blue-700">
                  <span>Danh mục: {selectedCategoryName}</span>
                  <button
                    type="button"
                    onClick={() => handleSelectCategory(null)}
                    aria-label="Gỡ bộ lọc danh mục"
                    className="cursor-pointer rounded-full p-0.5 hover:bg-blue-100"
                  >
                    <X className="size-3" aria-hidden="true" />
                  </button>
                </span>
              )}

              {hasPriceFilter && (
                <span className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-blue-50 px-2.5 py-1 text-xs font-medium text-blue-700">
                  <span>Giá: {activePriceLabel}</span>
                  <button
                    type="button"
                    onClick={() => {
                      setMinPrice('')
                      setMaxPrice('')
                      setDraftMinPrice('')
                      setDraftMaxPrice('')
                      setPage(0)
                    }}
                    aria-label="Gỡ bộ lọc khoảng giá"
                    className="cursor-pointer rounded-full p-0.5 hover:bg-blue-100"
                  >
                    <X className="size-3" aria-hidden="true" />
                  </button>
                </span>
              )}

              <button
                type="button"
                onClick={handleResetFilters}
                className="cursor-pointer px-2 py-1 text-xs font-medium text-slate-500 underline-offset-2 hover:text-blue-600 hover:underline"
              >
                Xóa tất cả
              </button>
            </div>
          )}
        </div>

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

      {/* Mobile Filter Bottom Sheet */}
      {mobileFilterOpen && (
        <div
          className="fixed inset-0 z-50 flex items-end bg-slate-900/45 backdrop-blur-[1px] md:hidden"
          onClick={() => setMobileFilterOpen(false)}
        >
          <div
            role="dialog"
            aria-modal="true"
            aria-label="Bộ lọc sản phẩm"
            onClick={(e) => e.stopPropagation()}
            className="w-full rounded-t-2xl bg-white p-4 pb-6 shadow-2xl animate-in slide-in-from-bottom duration-200"
          >
            <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-slate-200" />

            <div className="flex items-center justify-between border-b border-slate-100 pb-3">
              <h2 className="text-base font-bold text-slate-900">Bộ lọc sản phẩm</h2>
              <button
                type="button"
                onClick={() => setMobileFilterOpen(false)}
                aria-label="Đóng bộ lọc"
                className="flex size-8 cursor-pointer items-center justify-center rounded-full text-slate-500 hover:bg-slate-100"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>

            <div className="mt-4 space-y-5">
              <div className="space-y-2.5">
                <p className="text-xs font-semibold tracking-wide text-slate-700 uppercase">
                  Khoảng giá (VNĐ)
                </p>
                <div className="flex items-center gap-2">
                  <Input
                    type="number"
                    min={0}
                    value={draftMinPrice}
                    onChange={(e) => setDraftMinPrice(e.target.value)}
                    placeholder="Giá từ"
                    aria-label="Giá tối thiểu"
                    className="h-10 text-sm"
                  />
                  <span className="text-slate-400">–</span>
                  <Input
                    type="number"
                    min={0}
                    value={draftMaxPrice}
                    onChange={(e) => setDraftMaxPrice(e.target.value)}
                    placeholder="Đến"
                    aria-label="Giá tối đa"
                    className="h-10 text-sm"
                  />
                </div>
                <div className="flex flex-wrap gap-2">
                  {PRICE_PRESETS.map((preset) => {
                    const isPresetActive =
                      draftMinPrice === preset.min && draftMaxPrice === preset.max
                    return (
                      <button
                        key={preset.id}
                        type="button"
                        onClick={() => {
                          setDraftMinPrice(preset.min)
                          setDraftMaxPrice(preset.max)
                        }}
                        className={`cursor-pointer rounded-full border px-3 py-1.5 text-xs font-medium transition-colors ${
                          isPresetActive
                            ? 'border-blue-600 bg-blue-50 text-blue-700'
                            : 'border-slate-200 bg-slate-50 text-slate-600'
                        }`}
                      >
                        {preset.label}
                      </button>
                    )
                  })}
                </div>
              </div>

              <div className="space-y-2">
                <label
                  htmlFor="mobile-sort-select"
                  className="block text-xs font-semibold tracking-wide text-slate-700 uppercase"
                >
                  Sắp xếp theo
                </label>
                <select
                  id="mobile-sort-select"
                  value={draftSort}
                  onChange={(e) => setDraftSort(e.target.value)}
                  className="h-10 w-full rounded-xl border border-slate-200 bg-white px-3 text-sm font-medium text-slate-700 outline-none focus-visible:border-blue-500 focus-visible:ring-2 focus-visible:ring-blue-500/20"
                >
                  {SORT_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            <div className="mt-6 flex items-center gap-2.5 border-t border-slate-100 pt-4">
              <Button
                type="button"
                variant="outline"
                onClick={handleResetMobileSheet}
                className="h-10 flex-1 cursor-pointer rounded-xl text-sm font-medium"
              >
                Xóa lọc
              </Button>
              <Button
                type="button"
                onClick={handleApplyMobileFilter}
                className="h-10 flex-1 cursor-pointer rounded-xl bg-blue-600 text-sm font-semibold text-white hover:bg-blue-700"
              >
                Áp dụng
              </Button>
            </div>
          </div>
        </div>
      )}
    </AppShell>
  )
}
