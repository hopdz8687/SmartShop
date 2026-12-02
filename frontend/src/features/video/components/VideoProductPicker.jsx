import { useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { Check, RefreshCw, Search, ShoppingBag, Store, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { catalogApi } from '@/features/catalog/api/catalogApi'
import { formatVideoPrice } from '@/features/video/utils/videoFormatters'

export function VideoProductPicker({ selectedProduct, onSelect, onClear, disabled = false }) {
  const [searchInput, setSearchInput] = useState('')
  const [debouncedKeyword, setDebouncedKeyword] = useState('')

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedKeyword(searchInput.trim())
    }, 300)
    return () => clearTimeout(timer)
  }, [searchInput])

  const productsQuery = useQuery({
    queryKey: ['video-product-picker', debouncedKeyword],
    queryFn: async () => {
      const res = await catalogApi.searchPublicProducts({
        keyword: debouncedKeyword || undefined,
        sort: 'newest',
        page: 0,
        size: 8,
      })
      return res.data
    },
    staleTime: 30 * 1000,
  })

  const products = productsQuery.data?.content ?? []

  return (
    <div className="space-y-3">
      <div className="flex items-center justify-between gap-2">
        <label
          htmlFor="video-product-search"
          className="text-sm font-semibold text-foreground"
        >
          Gắn sản phẩm{' '}
          <span className="font-normal text-muted-foreground">(tùy chọn)</span>
        </label>
        {selectedProduct && (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            disabled={disabled}
            onClick={onClear}
            className="h-7 cursor-pointer px-2 text-xs text-muted-foreground hover:text-destructive"
          >
            <X className="size-3.5" aria-hidden="true" />
            Bỏ chọn
          </Button>
        )}
      </div>

      {selectedProduct && (
        <div className="flex items-center gap-3 rounded-xl border border-primary/40 bg-secondary/40 p-3">
          {selectedProduct.primaryImageUrl ? (
            <img
              src={selectedProduct.primaryImageUrl}
              alt={selectedProduct.name}
              className="size-12 shrink-0 rounded-lg border border-border object-cover"
            />
          ) : (
            <span className="flex size-12 shrink-0 items-center justify-center rounded-lg bg-muted text-muted-foreground">
              <ShoppingBag className="size-5" aria-hidden="true" />
            </span>
          )}
          <div className="min-w-0 flex-1">
            <p className="truncate text-sm font-semibold text-foreground">
              {selectedProduct.name}
            </p>
            <div className="mt-0.5 flex flex-wrap items-center gap-x-3 gap-y-0.5 text-xs text-muted-foreground">
              {selectedProduct.storeName && (
                <span className="inline-flex items-center gap-1">
                  <Store className="size-3" aria-hidden="true" />
                  {selectedProduct.storeName}
                </span>
              )}
              {formatVideoPrice(selectedProduct.minPrice) && (
                <span className="font-bold text-primary tabular-nums">
                  {formatVideoPrice(selectedProduct.minPrice)}
                </span>
              )}
            </div>
          </div>
          <span className="flex size-7 shrink-0 items-center justify-center rounded-full bg-primary text-primary-foreground">
            <Check className="size-4" aria-hidden="true" />
          </span>
        </div>
      )}

      <div className="relative">
        <Search
          className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
          aria-hidden="true"
        />
        <Input
          id="video-product-search"
          type="search"
          disabled={disabled}
          value={searchInput}
          onChange={(e) => setSearchInput(e.target.value)}
          placeholder="Tìm sản phẩm SmartShop theo tên hoặc thương hiệu..."
          className="pl-9"
        />
      </div>

      <div className="max-h-60 overflow-y-auto rounded-xl border border-border bg-background/60 p-2">
        {productsQuery.isLoading ? (
          <div className="space-y-2 p-1">
            {Array.from({ length: 3 }).map((_, idx) => (
              <div key={idx} className="flex items-center gap-3 rounded-lg p-2">
                <Skeleton className="size-10 shrink-0 rounded-lg" />
                <div className="flex-1 space-y-1.5">
                  <Skeleton className="h-3.5 w-3/4" />
                  <Skeleton className="h-3 w-1/3" />
                </div>
              </div>
            ))}
          </div>
        ) : productsQuery.isError ? (
          <div className="flex flex-col items-center justify-center py-6 text-center">
            <p className="text-xs text-muted-foreground">
              {productsQuery.error?.message || 'Không thể tải danh sách sản phẩm.'}
            </p>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => productsQuery.refetch()}
              className="mt-2 cursor-pointer"
            >
              <RefreshCw className="size-3.5" aria-hidden="true" />
              Thử lại
            </Button>
          </div>
        ) : products.length === 0 ? (
          <div className="py-6 text-center text-xs text-muted-foreground">
            Không tìm thấy sản phẩm công khai phù hợp.
          </div>
        ) : (
          <ul className="space-y-1">
            {products.map((product) => {
              const isSelected = selectedProduct?.id === product.id
              const price = formatVideoPrice(product.minPrice)
              return (
                <li key={product.id}>
                  <button
                    type="button"
                    disabled={disabled}
                    onClick={() => onSelect(product)}
                    className={`flex w-full cursor-pointer items-center gap-3 rounded-lg p-2 text-left transition-colors ${
                      isSelected
                        ? 'bg-secondary text-secondary-foreground'
                        : 'hover:bg-muted'
                    }`}
                  >
                    {product.primaryImageUrl ? (
                      <img
                        src={product.primaryImageUrl}
                        alt={product.name}
                        className="size-10 shrink-0 rounded-lg border border-border object-cover"
                      />
                    ) : (
                      <span className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-muted text-muted-foreground">
                        <ShoppingBag className="size-4" aria-hidden="true" />
                      </span>
                    )}
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-xs font-semibold text-foreground">
                        {product.name}
                      </p>
                      <div className="mt-0.5 flex items-center gap-2 text-[11px] text-muted-foreground">
                        {product.storeName && <span className="truncate">{product.storeName}</span>}
                        {price && (
                          <span className="shrink-0 font-semibold text-primary tabular-nums">
                            {price}
                          </span>
                        )}
                      </div>
                    </div>
                    {isSelected && (
                      <Check className="size-4 shrink-0 text-primary" aria-hidden="true" />
                    )}
                  </button>
                </li>
              )
            })}
          </ul>
        )}
      </div>
    </div>
  )
}
