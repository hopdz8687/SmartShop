import { useMemo, useState } from 'react'
import { Eye, User } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { SocialPostMediaGrid } from '@/features/social/components/SocialPostMediaGrid'
import { SocialProductTags } from '@/features/social/components/SocialProductTags'

function getInitials(name) {
  const parts = String(name || '')
    .trim()
    .split(/\s+/)
    .filter(Boolean)
  if (parts.length === 0) return null
  if (parts.length === 1) return parts[0].slice(0, 1).toUpperCase()
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase()
}

export function SocialPostPreview({
  author,
  content,
  mediaItems = [],
  selectedProducts = [],
}) {
  const [avatarFailed, setAvatarFailed] = useState(false)

  const trimmedContent = String(content || '').trim()
  const displayName = author?.fullName || author?.displayName || author?.email || 'Bạn'
  const initials = getInitials(author?.fullName || author?.displayName)
  const showAvatarImage = Boolean(author?.avatarUrl) && !avatarFailed

  const previewMedia = useMemo(
    () =>
      mediaItems
        .filter((item) => item && item.status !== 'error' && item.url)
        .map((item, idx) => ({
          mediaId: item.mediaId ?? item.localId ?? `preview-${idx}`,
          mediaType: item.mediaType,
          url: item.url,
          displayOrder: idx,
        })),
    [mediaItems],
  )

  const previewProducts = useMemo(
    () =>
      selectedProducts.map((product) => ({
        ...product,
        available: product.available !== false,
      })),
    [selectedProducts],
  )

  return (
    <div className="overflow-hidden rounded-2xl border border-border bg-card text-card-foreground shadow-xs">
      {/* Preview Header Bar */}
      <div className="flex items-center justify-between gap-2 border-b border-border/60 px-4 py-3">
        <div className="flex items-center gap-2 text-xs font-semibold tracking-wide text-muted-foreground uppercase">
          <Eye className="size-3.5 text-primary" aria-hidden="true" />
          Xem trước bài viết
        </div>
        <Badge variant="secondary" className="text-[11px]">
          Bản nháp trực tiếp
        </Badge>
      </div>

      {/* Live Feed Card Mirror (read-only) */}
      <div className="pb-4">
        <div className="px-3.5 pt-3.5 md:px-4 md:pt-4">
          <div className="flex items-center gap-2.5">
            <div className="relative flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded-full border border-border/60 bg-primary/10 text-sm font-semibold text-primary">
              {showAvatarImage ? (
                <img
                  src={author.avatarUrl}
                  alt={displayName}
                  onError={() => setAvatarFailed(true)}
                  className="h-full w-full object-cover"
                />
              ) : initials ? (
                <span>{initials}</span>
              ) : (
                <User className="size-4" aria-hidden="true" />
              )}
            </div>
            <div className="min-w-0">
              <div className="flex items-center gap-1.5">
                <p className="truncate text-sm font-semibold text-foreground">{displayName}</p>
                <span className="rounded-full bg-secondary px-2 py-0.5 text-[10px] font-semibold text-primary">
                  Bạn
                </span>
              </div>
              <p className="text-xs text-muted-foreground">Vừa xong · Công khai trên SmartShop</p>
            </div>
          </div>

          {trimmedContent ? (
            <p className="mt-2.5 whitespace-pre-line break-words text-sm leading-relaxed text-foreground">
              {trimmedContent}
            </p>
          ) : previewMedia.length === 0 ? (
            <p className="mt-3 rounded-xl border border-dashed border-border bg-muted/30 px-3 py-5 text-center text-xs text-muted-foreground">
              Nội dung hoặc hình ảnh/video của bài viết sẽ hiển thị tại đây khi bạn nhập liệu.
            </p>
          ) : null}
        </div>

        <SocialPostMediaGrid media={previewMedia} />
        <SocialProductTags products={previewProducts} readOnly />
      </div>
    </div>
  )
}
