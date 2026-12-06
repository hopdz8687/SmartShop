import { Link } from 'react-router-dom'
import { Package, Star, Store } from 'lucide-react'
import {
  formatMetricCount,
  formatPriceRange,
} from '@/features/catalog/utils/catalogFormatters'

export function ProductCard({ product }) {
  return (
    <article className="group flex flex-col rounded-2xl border border-slate-200/80 bg-white p-2.5 shadow-xs transition-all hover:border-blue-200 hover:shadow-md sm:p-4">
      <Link
        to={`/products/${product.id}`}
        className="flex flex-1 flex-col rounded-xl focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
      >
        <div className="flex aspect-square w-full items-center justify-center overflow-hidden rounded-xl bg-slate-50 p-2.5 sm:p-3">
          {product.primaryImageUrl ? (
            <img
              src={product.primaryImageUrl}
              alt={product.name}
              loading="lazy"
              className="h-full w-full object-contain transition-transform duration-300 group-hover:scale-105"
            />
          ) : (
            <div className="flex h-full w-full items-center justify-center text-muted-foreground/45">
              <Package className="size-10" aria-hidden="true" />
            </div>
          )}
        </div>

        <div className="mt-2.5 flex flex-1 flex-col space-y-1.5 sm:mt-3 sm:space-y-2">
          <div className="flex min-w-0 items-center justify-between gap-1.5">
            <span className="max-w-[65%] truncate rounded-md bg-blue-50 px-1.5 py-0.5 text-[11px] font-medium text-blue-700 sm:px-2 sm:text-xs">
              {product.categoryName}
            </span>
            {product.brand && (
              <span className="min-w-0 truncate text-[11px] text-slate-500 sm:text-xs">
                {product.brand}
              </span>
            )}
          </div>

          <h2 className="line-clamp-2 min-h-[2.25rem] text-xs leading-snug font-medium text-slate-900 group-hover:text-blue-600 sm:min-h-[2.5rem] sm:text-sm">
            {product.name}
          </h2>

          <p className="pt-0.5 text-sm leading-snug font-bold break-words text-blue-600 sm:text-base">
            {formatPriceRange(product.minPrice, product.maxPrice)}
          </p>

          <div className="mt-auto flex items-center justify-between gap-1.5 pt-1 text-[11px] text-slate-500 sm:text-xs">
            <span className="inline-flex min-w-0 items-center gap-1 truncate">
              <Star
                className={`size-3 shrink-0 sm:size-3.5 ${
                  product.reviewCount > 0
                    ? 'fill-amber-400 text-amber-400'
                    : 'text-slate-300'
                }`}
                aria-hidden="true"
              />
              {product.reviewCount > 0 ? (
                <span className="truncate tabular-nums">
                  <span className="font-semibold text-slate-800">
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
                : 'Mới mở bán'}
            </span>
          </div>
        </div>
      </Link>

      <div className="mt-2.5 border-t border-slate-100 pt-2 text-[11px] text-slate-500 sm:mt-3 sm:pt-2.5 sm:text-xs">
        {product.storeId ? (
          <Link
            to={`/stores/${product.storeId}`}
            className="inline-flex max-w-full items-center gap-1.5 truncate transition-colors hover:text-blue-600 hover:underline"
          >
            <Store className="size-3 shrink-0 sm:size-3.5" aria-hidden="true" />
            <span className="truncate">{product.storeName}</span>
          </Link>
        ) : (
          <span className="inline-flex max-w-full items-center gap-1.5 truncate">
            <Store className="size-3 shrink-0 sm:size-3.5" aria-hidden="true" />
            <span className="truncate">{product.storeName}</span>
          </span>
        )}
      </div>
    </article>
  )
}
