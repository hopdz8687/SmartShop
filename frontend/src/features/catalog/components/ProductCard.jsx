import { Link } from 'react-router-dom'
import { Package, Star, Store } from 'lucide-react'
import {
  formatMetricCount,
  formatPriceRange,
} from '@/features/catalog/utils/catalogFormatters'

export function ProductCard({ product }) {
  return (
    <article className="group flex flex-col rounded-xl border border-border/80 bg-card shadow-xs transition-all hover:-translate-y-0.5 hover:border-primary/40 hover:shadow-md">
      <Link
        to={`/products/${product.id}`}
        className="block flex-1 rounded-t-xl focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
      >
        <div className="flex aspect-[4/3] w-full items-center justify-center overflow-hidden rounded-t-xl bg-muted/30 p-2">
          {product.primaryImageUrl ? (
            <img
              src={product.primaryImageUrl}
              alt={product.name}
              loading="lazy"
              className="h-full w-full object-contain transition-transform duration-300 group-hover:scale-105"
            />
          ) : (
            <div className="flex h-full w-full items-center justify-center text-muted-foreground/50">
              <Package className="size-10" aria-hidden="true" />
            </div>
          )}
        </div>

        <div className="space-y-2 p-4 pb-3">
          <div className="flex items-center justify-between gap-2">
            <span className="truncate rounded-md bg-secondary px-2 py-0.5 text-[11px] font-medium text-secondary-foreground">
              {product.categoryName}
            </span>
            {product.brand && (
              <span className="truncate text-[11px] text-muted-foreground">
                {product.brand}
              </span>
            )}
          </div>

          <h2 className="line-clamp-2 min-h-[2.5rem] text-sm font-semibold text-foreground group-hover:text-primary">
            {product.name}
          </h2>

          <p className="text-base font-bold text-primary">
            {formatPriceRange(product.minPrice, product.maxPrice)}
          </p>

          <div className="flex items-center justify-between gap-2 text-xs text-muted-foreground">
            <span className="inline-flex min-w-0 items-center gap-1 truncate">
              <Star
                className={`size-3.5 shrink-0 ${
                  product.reviewCount > 0
                    ? 'fill-amber-400 text-amber-400'
                    : 'text-muted-foreground/45'
                }`}
                aria-hidden="true"
              />
              {product.reviewCount > 0 ? (
                <span className="truncate tabular-nums">
                  <span className="font-semibold text-foreground">
                    {Number(product.averageRating || 0).toFixed(1)}
                  </span>{' '}
                  ({formatMetricCount(product.reviewCount)})
                </span>
              ) : (
                <span className="truncate">Chưa có đánh giá</span>
              )}
            </span>
            <span className="shrink-0 tabular-nums">
              {product.soldCount > 0
                ? `Đã bán ${formatMetricCount(product.soldCount)}`
                : 'Chưa có lượt bán'}
            </span>
          </div>
        </div>
      </Link>

      <div className="border-t border-border/50 px-4 py-2.5 text-xs text-muted-foreground">
        {product.storeId ? (
          <Link
            to={`/stores/${product.storeId}`}
            className="inline-flex max-w-full items-center gap-1.5 truncate transition-colors hover:text-primary hover:underline"
          >
            <Store className="size-3.5 shrink-0" aria-hidden="true" />
            <span className="truncate">{product.storeName}</span>
          </Link>
        ) : (
          <span className="inline-flex max-w-full items-center gap-1.5 truncate">
            <Store className="size-3.5 shrink-0" aria-hidden="true" />
            <span className="truncate">{product.storeName}</span>
          </span>
        )}
      </div>
    </article>
  )
}
