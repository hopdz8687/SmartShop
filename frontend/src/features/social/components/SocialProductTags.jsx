import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ExternalLink, ShoppingBag } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { formatSocialPrice } from '@/features/social/utils/socialFormatters'

function ProductThumb({ src, alt }) {
  const [failed, setFailed] = useState(false)

  if (!src || failed) {
    return (
      <div className="flex size-12 shrink-0 items-center justify-center rounded-lg bg-muted text-muted-foreground">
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
      className="size-12 shrink-0 rounded-lg border border-border object-cover"
    />
  )
}

export function SocialProductTags({ products = [] }) {
  if (!products || products.length === 0) return null

  return (
    <div className="mt-3.5">
      <p className="mb-2 text-xs font-medium text-muted-foreground">
        Sản phẩm được gắn thẻ ({products.length})
      </p>
      <div className="flex gap-2.5 overflow-x-auto pb-1 sm:grid sm:grid-cols-2 sm:overflow-visible sm:pb-0">
        {products.map((product) => {
          const isAvailable = Boolean(product.available)
          const formattedPrice = isAvailable ? formatSocialPrice(product.minPrice) : null

          if (!isAvailable) {
            return (
              <div
                key={product.id}
                className="flex min-w-[230px] shrink-0 items-center gap-3 rounded-xl border border-border bg-muted/40 p-2.5 opacity-80 sm:min-w-0"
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

          return (
            <Link
              key={product.id}
              to={`/products/${product.id}`}
              className="group flex min-w-[230px] shrink-0 items-center gap-3 rounded-xl border border-border bg-background/60 p-2.5 transition-colors hover:border-primary/40 hover:bg-secondary/40 sm:min-w-0"
            >
              <ProductThumb
                src={product.primaryImageUrl}
                alt={product.name || 'Sản phẩm'}
              />
              <div className="min-w-0 flex-1">
                <p className="truncate text-xs font-semibold text-foreground group-hover:text-primary">
                  {product.name}
                </p>
                <div className="mt-0.5 flex items-center justify-between gap-1.5">
                  <span className="text-xs font-bold text-primary">
                    {formattedPrice || 'Xem sản phẩm'}
                  </span>
                  <ExternalLink
                    className="size-3 shrink-0 text-muted-foreground opacity-0 transition-opacity group-hover:opacity-100"
                    aria-hidden="true"
                  />
                </div>
              </div>
            </Link>
          )
        })}
      </div>
    </div>
  )
}
