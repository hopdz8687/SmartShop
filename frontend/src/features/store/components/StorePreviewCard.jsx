import { useState } from 'react'
import { Eye, Mail, Phone, Store } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { StoreStatusBadge } from '@/features/store/components/StoreStatusBadge'

function StoreLogoImage({ url, name }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const trimmed = url?.trim()
  const showImage = Boolean(trimmed) && failedUrl !== trimmed

  if (showImage) {
    return (
      <img
        src={trimmed}
        alt={name ? `Logo ${name}` : 'Logo cửa hàng'}
        onError={() => setFailedUrl(trimmed)}
        className="size-16 shrink-0 rounded-xl border border-border bg-white object-cover shadow-xs"
      />
    )
  }

  return (
    <span className="flex size-16 shrink-0 items-center justify-center rounded-xl border border-blue-200 bg-secondary text-primary shadow-xs">
      <Store className="size-7" aria-hidden="true" />
    </span>
  )
}

export function StorePreviewCard({
  storeName,
  slug,
  status,
  description,
  logoUrl,
  contactEmail,
  contactPhone,
  isDirty,
}) {
  return (
    <Card className="border-border/80 shadow-sm lg:sticky lg:top-20">
      <CardHeader className="border-b border-border/60 pb-4">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <Eye className="size-4 text-primary" aria-hidden="true" />
            <CardTitle className="text-base">Xem trước cửa hàng</CardTitle>
          </div>
          <Badge
            variant={isDirty ? 'default' : 'secondary'}
            className="text-[11px]"
          >
            {isDirty ? 'Đang chỉnh sửa' : 'Đã lưu'}
          </Badge>
        </div>
        <CardDescription className="text-xs">
          Mô phỏng cách gian hàng của bạn hiển thị với khách hàng.
        </CardDescription>
      </CardHeader>

      <CardContent className="space-y-4 pt-5">
        <div className="rounded-xl border border-border bg-muted/30 p-4">
          <div className="flex items-start gap-3.5">
            <StoreLogoImage url={logoUrl} name={storeName} />
            <div className="min-w-0 flex-1 space-y-1">
              <p className="truncate text-base font-bold text-foreground">
                {storeName?.trim() || 'Tên cửa hàng'}
              </p>
              <p className="truncate font-mono text-xs text-muted-foreground">
                /{slug || 'store-slug'}
              </p>
              <div className="pt-0.5">
                <StoreStatusBadge status={status} />
              </div>
            </div>
          </div>

          <p className="mt-4 line-clamp-4 break-words text-xs leading-relaxed text-muted-foreground">
            {description?.trim() || 'Chưa có mô tả cửa hàng.'}
          </p>

          <div className="mt-4 space-y-1.5 border-t border-border/60 pt-3 text-xs text-muted-foreground">
            <div className="flex items-center gap-2">
              <Mail className="size-3.5 shrink-0 text-primary" aria-hidden="true" />
              <span className="truncate">
                {contactEmail?.trim() || 'Chưa cập nhật email liên hệ'}
              </span>
            </div>
            <div className="flex items-center gap-2">
              <Phone className="size-3.5 shrink-0 text-primary" aria-hidden="true" />
              <span className="truncate">
                {contactPhone?.trim() || 'Chưa cập nhật số điện thoại'}
              </span>
            </div>
          </div>
        </div>
      </CardContent>
    </Card>
  )
}
