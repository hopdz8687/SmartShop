import { useEffect, useId, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  AlertTriangle,
  ArrowDown,
  ArrowUp,
  Check,
  Plus,
  RefreshCw,
  Search,
  ShoppingBag,
  Store,
  X,
} from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { catalogApi } from '@/features/catalog/api/catalogApi'
import { formatSocialPrice } from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const MAX_TAGGED_PRODUCTS = 5

export function SocialProductMultiPicker({
  selectedProducts,
  onChange,
  onUserMutate,
  disabled = false,
}) {
  const searchInputId = useId()
  const [searchInput, setSearchInput] = useState('')
  const [debouncedKeyword, setDebouncedKeyword] = useState('')

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedKeyword(searchInput.trim())
    }, 300)
    return () => window.clearTimeout(timer)
  }, [searchInput])

  const productsQuery = useQuery({
    queryKey: ['catalog', 'public-products', 'social-picker', debouncedKeyword],
    queryFn: async () => {
      const res = await catalogApi.searchPublicProducts({
        keyword: debouncedKeyword || undefined,
        sort: 'newest',
        page: 0,
        size: 10,
      })
      return res.data
    },
    staleTime: 60_000,
  })

  const catalogProducts = productsQuery.data?.content || []
  const selectedIds = new Set(selectedProducts.map((item) => String(item.id)))
  const isAtLimit = selectedProducts.length >= MAX_TAGGED_PRODUCTS
  const hasUnavailable = selectedProducts.some((item) => item.available === false)

  const handleToggleProduct = (product) => {
    if (disabled) return
    const exists = selectedIds.has(String(product.id))
    if (exists) {
      onChange(selectedProducts.filter((item) => String(item.id) !== String(product.id)))
      onUserMutate?.()
      return
    }
    if (isAtLimit) return
    onChange([
      ...selectedProducts,
      {
        id: product.id,
        name: product.name,
        slug: product.slug,
        minPrice: product.minPrice,
        primaryImageUrl: product.primaryImageUrl,
        storeName: product.storeName,
        available: true,
      },
    ])
    onUserMutate?.()
  }

  const handleRemove = (productId) => {
    if (disabled) return
    onChange(selectedProducts.filter((item) => String(item.id) !== String(productId)))
    onUserMutate?.()
  }

  const handleMove = (index, direction) => {
    if (disabled) return
    const targetIndex = index + direction
    if (targetIndex < 0 || targetIndex >= selectedProducts.length) return
    const next = [...selectedProducts]
    const [moved] = next.splice(index, 1)
    next.splice(targetIndex, 0, moved)
    onChange(next)
    onUserMutate?.()
  }

  return (
    <div className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div>
          <label
            htmlFor={searchInputId}
            className="text-sm font-semibold text-foreground"
          >
            Gắn thẻ sản phẩm SmartShop
          </label>
          <p className="text-xs text-muted-foreground">
            Tùy chọn tối đa {MAX_TAGGED_PRODUCTS} sản phẩm công khai để người xem bấm mua trực tiếp.
          </p>
        </div>
        <Badge variant="outline" className="tabular-nums">
          {selectedProducts.length}/{MAX_TAGGED_PRODUCTS} sản phẩm
        </Badge>
      </div>

      {hasUnavailable && (
        <div className="flex items-start gap-2 rounded-xl border border-amber-300 bg-amber-50/90 px-3 py-2.5 text-xs text-amber-900 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-200">
          <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden="true" />
          <p>
            Có sản phẩm đã gắn trước đó hiện không còn khả dụng. Nếu bạn giữ nguyên danh sách sản
            phẩm, bài viết vẫn giữ thẻ cũ; nếu thay đổi danh sách sản phẩm, hãy gỡ các sản phẩm
            không khả dụng trước khi lưu.
          </p>
        </div>
      )}

      {selectedProducts.length > 0 && (
        <ul className="space-y-2">
          {selectedProducts.map((product, index) => {
            const isUnavailable = product.available === false
            const priceLabel = formatSocialPrice(product.minPrice)
            return (
              <li
                key={product.id}
                className={cn(
                  'flex items-center gap-3 rounded-xl border p-2.5',
                  isUnavailable
                    ? 'border-amber-300 bg-amber-50/50 dark:border-amber-800 dark:bg-amber-950/20'
                    : 'border-primary/30 bg-primary/5',
                )}
              >
                {product.primaryImageUrl ? (
                  <img
                    src={product.primaryImageUrl}
                    alt={product.name}
                    className="size-11 shrink-0 rounded-lg border border-border object-cover"
                  />
                ) : (
                  <span className="flex size-11 shrink-0 items-center justify-center rounded-lg bg-muted text-muted-foreground">
                    <ShoppingBag className="size-4" aria-hidden="true" />
                  </span>
                )}

                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-1.5">
                    <p className="truncate text-sm font-medium text-foreground">
                      {product.name}
                    </p>
                    {isUnavailable && (
                      <Badge
                        variant="outline"
                        className="border-amber-400 bg-amber-100 text-[10px] text-amber-900 dark:border-amber-700 dark:bg-amber-900/50 dark:text-amber-100"
                      >
                        Không còn khả dụng
                      </Badge>
                    )}
                  </div>
                  <div className="mt-0.5 flex flex-wrap items-center gap-x-2.5 text-xs text-muted-foreground">
                    {product.storeName && (
                      <span className="inline-flex items-center gap-1">
                        <Store className="size-3" aria-hidden="true" />
                        {product.storeName}
                      </span>
                    )}
                    {priceLabel && (
                      <span className="font-semibold text-primary tabular-nums">
                        {priceLabel}
                      </span>
                    )}
                  </div>
                </div>

                <div className="flex shrink-0 items-center gap-1">
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon-xs"
                    disabled={disabled || index === 0}
                    onClick={() => handleMove(index, -1)}
                    aria-label={`Đưa sản phẩm ${product.name} lên trước`}
                    title="Đưa lên trước"
                    className="cursor-pointer"
                  >
                    <ArrowUp className="size-3.5" aria-hidden="true" />
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon-xs"
                    disabled={disabled || index === selectedProducts.length - 1}
                    onClick={() => handleMove(index, 1)}
                    aria-label={`Đưa sản phẩm ${product.name} xuống sau`}
                    title="Đưa xuống sau"
                    className="cursor-pointer"
                  >
                    <ArrowDown className="size-3.5" aria-hidden="true" />
                  </Button>
                  <Button
                    type="button"
                    variant="ghost"
                    size="icon-xs"
                    disabled={disabled}
                    onClick={() => handleRemove(product.id)}
                    aria-label={`Bỏ chọn sản phẩm ${product.name}`}
                    title="Bỏ chọn"
                    className="cursor-pointer text-muted-foreground hover:text-destructive"
                  >
                    <X className="size-3.5" aria-hidden="true" />
                  </Button>
                </div>
              </li>
            )
          })}
        </ul>
      )}

      <div className="relative">
        <Search
          className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
          aria-hidden="true"
        />
        <Input
          id={searchInputId}
          type="search"
          disabled={disabled}
          value={searchInput}
          onChange={(event) => setSearchInput(event.target.value)}
          placeholder="Tìm sản phẩm theo tên hoặc thương hiệu..."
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
        ) : catalogProducts.length === 0 ? (
          <div className="py-6 text-center text-xs text-muted-foreground">
            Không tìm thấy sản phẩm công khai phù hợp.
          </div>
        ) : (
          <ul className="space-y-1">
            {catalogProducts.map((product) => {
              const isSelected = selectedIds.has(String(product.id))
              const cannotAdd = !isSelected && isAtLimit
              const priceLabel = formatSocialPrice(product.minPrice)
              return (
                <li key={product.id}>
                  <button
                    type="button"
                    disabled={disabled || cannotAdd}
                    onClick={() => handleToggleProduct(product)}
                    className={cn(
                      'flex w-full items-center gap-3 rounded-lg px-2.5 py-2 text-left transition-colors',
                      isSelected
                        ? 'bg-primary/10 text-foreground'
                        : 'hover:bg-muted/70',
                      (disabled || cannotAdd) && 'cursor-not-allowed opacity-50',
                    )}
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
                      <p className="truncate text-sm font-medium text-foreground">
                        {product.name}
                      </p>
                      <div className="flex flex-wrap items-center gap-x-2 text-xs text-muted-foreground">
                        {product.storeName && (
                          <span className="truncate">{product.storeName}</span>
                        )}
                        {priceLabel && (
                          <span className="font-semibold text-primary tabular-nums">
                            {priceLabel}
                          </span>
                        )}
                      </div>
                    </div>

                    <span
                      className={cn(
                        'flex size-7 shrink-0 items-center justify-center rounded-full border text-xs',
                        isSelected
                          ? 'border-primary bg-primary text-primary-foreground'
                          : 'border-border bg-background text-muted-foreground',
                      )}
                    >
                      {isSelected ? (
                        <Check className="size-3.5" aria-hidden="true" />
                      ) : (
                        <Plus className="size-3.5" aria-hidden="true" />
                      )}
                    </span>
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
