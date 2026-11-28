import { Link } from 'react-router-dom'
import { ArrowUpRight, Package, Store } from 'lucide-react'
import { formatPriceRange } from '@/features/catalog/utils/catalogFormatters'

export function AiProductCard({ product }) {
  const isPreview = Boolean(product?.isPreviewPlaceholder)
  const cardContent = (
    <>
      <div className="relative aspect-[16/10] w-full overflow-hidden rounded-t-xl bg-muted/60">
        {product.primaryImageUrl ? (
          <img
            src={product.primaryImageUrl}
            alt={product.name}
            loading="lazy"
            className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
          />
        ) : (
          <div className="flex h-full w-full flex-col items-center justify-center gap-1 text-muted-foreground/60">
            <Package className="size-8" aria-hidden="true" />
            {isPreview && (
              <span className="text-[11px] font-medium">Khung thẻ sản phẩm</span>
            )}
          </div>
        )}
        {product.categoryName && (
          <span className="absolute top-2.5 left-2.5 max-w-[75%] truncate rounded-full bg-card/95 px-2.5 py-0.5 text-[11px] font-medium text-secondary-foreground shadow-xs backdrop-blur-xs">
            {product.categoryName}
          </span>
        )}
      </div>

      <div className="flex flex-1 flex-col justify-between gap-2.5 p-3.5">
        <div className="space-y-1.5">
          {product.brand && (
            <p className="truncate text-[11px] font-medium tracking-wide text-muted-foreground uppercase">
              {product.brand}
            </p>
          )}
          <h3 className="line-clamp-2 min-h-[2.5rem] text-sm leading-snug font-semibold text-foreground transition-colors group-hover:text-primary">
            {product.name}
          </h3>
          <p className="text-base font-bold text-primary tabular-nums">
            {formatPriceRange(product.minPrice, product.maxPrice)}
          </p>
        </div>

        <div className="flex items-center justify-between gap-2 border-t border-border/60 pt-2.5 text-xs text-muted-foreground">
          <span className="flex min-w-0 items-center gap-1.5">
            <Store className="size-3.5 shrink-0" aria-hidden="true" />
            <span className="truncate">{product.storeName || 'Cửa hàng SmartShop'}</span>
          </span>
          <span className="inline-flex shrink-0 items-center gap-0.5 font-medium text-primary">
            {isPreview ? 'Mẫu UI' : 'Xem'}
            <ArrowUpRight className="size-3.5 transition-transform duration-200 group-hover:translate-x-0.5 group-hover:-translate-y-0.5" aria-hidden="true" />
          </span>
        </div>
      </div>
    </>
  )

  if (isPreview) {
    return (
      <div className="group flex flex-col rounded-xl border border-dashed border-primary/35 bg-card/90 shadow-xs">
        {cardContent}
      </div>
    )
  }

  return (
    <Link
      to={`/products/${product.id}`}
      className="group flex cursor-pointer flex-col rounded-xl border border-border/80 bg-card shadow-xs transition-all duration-200 hover:-translate-y-0.5 hover:border-primary/40 hover:shadow-md focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
    >
      {cardContent}
    </Link>
  )
}
