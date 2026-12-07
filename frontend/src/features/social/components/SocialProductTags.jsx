import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ChevronRight, ShoppingBag } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { formatSocialPrice } from '@/features/social/utils/socialFormatters'

function ProductThumb({ src, alt }) {
  const [failed, setFailed] = useState(false)

  if (!src || failed) {
    return (
      <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-lg border border-border/60 bg-white text-muted-foreground">
        <ShoppingBag className="size-5" aria-hidden="true" />
      </div>
    )
  }

  return (
    <img
      src={src}
      alt={alt}
      loading="lazy"
      onError={() => setFailed(true)}
      className="h-12 w-12 shrink-0 rounded-lg border border-border/60 bg-white object-contain p-0.5"
    />
  )
}

export function SocialProductTags({ products = [], readOnly = false }) {
  if (!products || products.length === 0) return null

  return (
    <div className="mt-3 px-3.5 md:px-4">
      <div className="mb-1.5 flex items-center gap-1.5 text-xs font-medium text-muted-foreground">
        <ShoppingBag className="h-3.5 w-3.5 text-primary" aria-hidden="true" />
        <span>Sản phẩm được gắn thẻ ({products.length})</span>
      </div>

      <div className="flex flex-nowrap gap-2.5 overflow-x-auto pb-1 [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
        {products.map((product) => {
          const isAvailable = Boolean(product.available)
          const formattedPrice = isAvailable ? formatSocialPrice(product.minPrice) : null

          if (!isAvailable) {
            return (
              <div
                key={product.id}
                className="flex w-[236px] shrink-0 items-center gap-2.5 rounded-xl border border-border bg-muted/40 p-2 opacity-80 sm:w-[260px]"
              >
                <ProductThumb src={null} alt={product.name || 'Sản phẩm'} />
                <div className="min-w-0 flex-1">
                  <p className="truncate text-xs font-medium text-muted-foreground">
                    {product.name || `Sản phẩm #${product.id}`}
                  </p>
                  <Badge variant="secondary" className="mt-1 text-[11px]">
                    Ngừng kinh doanh
                  </Badge>
                </div>
              </div>
            )
          }

          const cardContent = (
            <>
              <ProductThumb
                src={product.primaryImageUrl}
                alt={product.name || 'Sản phẩm'}
              />
              <div className="min-w-0 flex-1">
                <p className="truncate text-xs font-medium text-foreground group-hover:text-primary">
                  {product.name}
                </p>
                <p className="mt-0.5 text-xs font-bold text-primary tabular-nums">
                  {formattedPrice || 'Xem sản phẩm'}
                </p>
              </div>
              <ChevronRight
                className="h-4 w-4 shrink-0 text-muted-foreground transition-transform group-hover:translate-x-0.5 group-hover:text-primary"
                aria-hidden="true"
              />
            </>
          )

          if (readOnly) {
            return (
              <div
                key={product.id}
                className="group flex w-[236px] shrink-0 items-center gap-2.5 rounded-xl border border-border bg-muted/30 p-2 text-left sm:w-[260px]"
              >
                {cardContent}
              </div>
            )
          }

          return (
            <Link
              key={product.id}
              to={`/products/${product.id}`}
              className="group flex w-[236px] shrink-0 items-center gap-2.5 rounded-xl border border-border bg-muted/30 p-2 text-left transition-colors hover:border-primary/40 hover:bg-secondary/40 sm:w-[260px]"
            >
              {cardContent}
            </Link>
          )
        })}
      </div>
    </div>
  )
}
