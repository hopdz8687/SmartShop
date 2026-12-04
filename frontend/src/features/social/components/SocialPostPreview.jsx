import { Eye, ShoppingBag, User } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Card, CardContent, CardHeader } from '@/components/ui/card'
import { formatSocialPrice } from '@/features/social/utils/socialFormatters'

function getInitials(name) {
  const parts = String(name || 'SM')
    .trim()
    .split(/\s+/)
    .filter(Boolean)
  if (parts.length === 0) return 'SM'
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase()
}

export function SocialPostPreview({
  author,
  content,
  mediaItems,
  selectedProducts,
}) {
  const trimmedContent = String(content || '').trim()
  const activeMedia = mediaItems.filter((item) => item.status !== 'error')
  const previewImages = activeMedia.filter((item) => item.mediaType !== 'VIDEO')
  const previewVideos = activeMedia.filter((item) => item.mediaType === 'VIDEO')
  const displayName = author?.fullName || author?.displayName || author?.email || 'Bạn'

  return (
    <Card className="border-border/80 bg-card/95 shadow-sm">
      <CardHeader className="border-b border-border/60 pb-3">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-muted-foreground">
            <Eye className="size-3.5 text-primary" aria-hidden="true" />
            Xem trước bài viết
          </div>
          <Badge variant="secondary" className="text-[11px]">
            Bản nháp trực tiếp
          </Badge>
        </div>
      </CardHeader>

      <CardContent className="space-y-4 pt-4">
        <div className="flex items-center gap-3">
          <div className="flex size-10 shrink-0 items-center justify-center rounded-full bg-primary/15 text-xs font-bold text-primary">
            {author?.fullName ? getInitials(author.fullName) : <User className="size-4" aria-hidden="true" />}
          </div>
          <div className="min-w-0">
            <p className="truncate text-sm font-semibold text-foreground">{displayName}</p>
            <p className="text-xs text-muted-foreground">Vừa xong · Công khai trên SmartShop</p>
          </div>
        </div>

        {trimmedContent ? (
          <p className="whitespace-pre-wrap break-words text-sm leading-relaxed text-foreground">
            {trimmedContent}
          </p>
        ) : activeMedia.length === 0 ? (
          <p className="rounded-lg border border-dashed border-border bg-muted/30 px-3 py-4 text-center text-xs text-muted-foreground">
            Nội dung hoặc hình ảnh/video của bài viết sẽ hiển thị tại đây khi bạn nhập liệu.
          </p>
        ) : null}

        {previewImages.length === 1 && (
          <div className="overflow-hidden rounded-xl border border-border bg-muted/50">
            <img
              src={previewImages[0].url}
              alt={previewImages[0].filename}
              className="mx-auto max-h-[460px] w-full object-contain"
            />
          </div>
        )}

        {previewImages.length === 2 && (
          <div className="grid grid-cols-2 gap-1.5 overflow-hidden rounded-xl border border-border">
            {previewImages.map((item) => (
              <div
                key={item.localId}
                className="relative aspect-square overflow-hidden bg-muted/50"
              >
                <img
                  src={item.url}
                  alt={item.filename}
                  className="h-full w-full object-contain"
                />
              </div>
            ))}
          </div>
        )}

        {previewImages.length === 3 && (
          <div className="grid grid-cols-2 gap-1.5 overflow-hidden rounded-xl border border-border">
            <div className="relative row-span-2 flex min-h-[220px] items-center justify-center overflow-hidden bg-muted/50">
              <img
                src={previewImages[0].url}
                alt={previewImages[0].filename}
                className="h-full w-full object-contain"
              />
            </div>
            {previewImages.slice(1, 3).map((item) => (
              <div
                key={item.localId}
                className="relative aspect-square overflow-hidden bg-muted/50"
              >
                <img
                  src={item.url}
                  alt={item.filename}
                  className="h-full w-full object-contain"
                />
              </div>
            ))}
          </div>
        )}

        {previewImages.length >= 4 && (
          <div className="grid grid-cols-2 gap-1.5 overflow-hidden rounded-xl border border-border">
            {previewImages.slice(0, 4).map((item, idx) => (
              <div
                key={item.localId}
                className="relative aspect-square overflow-hidden bg-muted/50"
              >
                <img
                  src={item.url}
                  alt={item.filename}
                  className="h-full w-full object-contain"
                />
                {idx === 3 && previewImages.length > 4 && (
                  <div className="absolute inset-0 flex items-center justify-center bg-black/55 text-base font-bold text-white">
                    +{previewImages.length - 4}
                  </div>
                )}
              </div>
            ))}
          </div>
        )}

        {previewVideos.length > 0 && (
          <div className="space-y-2">
            {previewVideos.map((video) => (
              <div
                key={video.localId}
                className="aspect-video overflow-hidden rounded-xl border border-border bg-black"
              >
                <video
                  src={video.url}
                  controls
                  preload="metadata"
                  className="h-full w-full object-contain"
                />
              </div>
            ))}
          </div>
        )}

        {selectedProducts.length > 0 && (
          <div className="space-y-2 border-t border-border/60 pt-3">
            <p className="text-xs font-semibold text-muted-foreground">
              Sản phẩm được gắn thẻ ({selectedProducts.length})
            </p>
            <div className="flex gap-2.5 overflow-x-auto pb-1">
              {selectedProducts.map((product) => {
                const priceLabel = formatSocialPrice(product.minPrice)
                return (
                  <div
                    key={product.id}
                    className="flex w-52 shrink-0 items-center gap-2.5 rounded-xl border border-border bg-background p-2"
                  >
                    {product.primaryImageUrl ? (
                      <img
                        src={product.primaryImageUrl}
                        alt={product.name}
                        className="size-10 shrink-0 rounded-lg object-cover"
                      />
                    ) : (
                      <span className="flex size-10 shrink-0 items-center justify-center rounded-lg bg-muted text-muted-foreground">
                        <ShoppingBag className="size-4" aria-hidden="true" />
                      </span>
                    )}
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-xs font-medium text-foreground">
                        {product.name}
                      </p>
                      <p className="text-xs font-semibold text-primary tabular-nums">
                        {product.available === false
                          ? 'Không khả dụng'
                          : priceLabel || 'Xem chi tiết'}
                      </p>
                    </div>
                  </div>
                )
              })}
            </div>
          </div>
        )}
      </CardContent>
    </Card>
  )
}
