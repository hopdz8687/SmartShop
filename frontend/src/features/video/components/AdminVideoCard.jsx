import { useState } from 'react'
import {
  Clock,
  Eye,
  FileText,
  Film,
  Heart,
  MessageCircle,
  Package,
  Pin,
  Sparkles,
  Trash2,
  User,
} from 'lucide-react'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import {
  formatAdminVideoDateTime,
  isVideoPriorityExpired,
  resolveMediaKind,
} from '@/features/video/utils/adminVideoFormatters'
import { formatCompactCount, formatVideoPrice } from '@/features/video/utils/videoFormatters'

export function AdminVideoCard({
  video,
  onViewDetail,
  onEditPriority,
  onDelete,
}) {
  const [mediaFailed, setMediaFailed] = useState(false)
  const mediaUrl = video?.media?.url || null
  const mediaKind = resolveMediaKind(video?.media)
  const expired = isVideoPriorityExpired(video)
  const productPrice = formatVideoPrice(video?.product?.minPrice)

  return (
    <Card className="overflow-hidden border-border/80 transition-colors hover:border-border">
      <CardContent className="p-0">
        <div className="flex flex-col sm:flex-row">
          {/* Video-first preview stage */}
          <button
            type="button"
            onClick={() => onViewDetail?.(video)}
            className="group relative flex aspect-video w-full shrink-0 cursor-pointer items-center justify-center overflow-hidden bg-muted/70 sm:aspect-[4/5] sm:w-44"
            aria-label={`Xem chi tiết video #${video.id}`}
          >
            {mediaUrl && !mediaFailed && mediaKind === 'VIDEO' ? (
              <video
                src={mediaUrl}
                muted
                playsInline
                preload="metadata"
                onError={() => setMediaFailed(true)}
                className="h-full w-full object-cover transition-transform duration-200 group-hover:scale-[1.02]"
              />
            ) : mediaUrl && !mediaFailed && mediaKind === 'IMAGE' ? (
              <img
                src={mediaUrl}
                alt={video.captionPreview || `Video #${video.id}`}
                onError={() => setMediaFailed(true)}
                className="h-full w-full object-cover transition-transform duration-200 group-hover:scale-[1.02]"
              />
            ) : (
              <div className="flex flex-col items-center justify-center gap-1.5 px-3 text-center text-muted-foreground">
                {mediaKind === 'OTHER' && mediaUrl ? (
                  <FileText className="size-7 opacity-60" aria-hidden="true" />
                ) : (
                  <Film className="size-7 opacity-60" aria-hidden="true" />
                )}
                <span className="text-[11px] font-medium">
                  {mediaFailed
                    ? 'Không tải được media'
                    : mediaUrl
                      ? video?.media?.mimeType || 'Tệp media'
                      : 'Chưa có media'}
                </span>
              </div>
            )}

            <span className="absolute top-2 left-2 rounded-md bg-black/70 px-2 py-0.5 text-[11px] font-medium text-white tabular-nums">
              #{video.id}
            </span>
          </button>

          {/* Content & metadata */}
          <div className="flex min-w-0 flex-1 flex-col justify-between gap-3 p-4">
            <div className="space-y-2.5">
              {/* Status & Priority badges */}
              <div className="flex flex-wrap items-center gap-1.5">
                {video.pinned && (
                  <span
                    className={
                      video.priorityActive
                        ? 'inline-flex items-center gap-1 rounded-full bg-primary/12 px-2.5 py-0.5 text-xs font-medium text-primary'
                        : 'inline-flex items-center gap-1 rounded-full bg-muted px-2.5 py-0.5 text-xs font-medium text-muted-foreground'
                    }
                  >
                    <Pin className="size-3" aria-hidden="true" />
                    {video.priorityActive ? 'Đang ghim' : 'Đã ghim (hết hạn)'}
                  </span>
                )}

                {video.priorityLevel > 0 && (
                  <span
                    className={
                      video.priorityActive
                        ? 'inline-flex items-center gap-1 rounded-full bg-amber-500/12 px-2.5 py-0.5 text-xs font-medium text-amber-700 dark:text-amber-300'
                        : 'inline-flex items-center gap-1 rounded-full bg-muted px-2.5 py-0.5 text-xs font-medium text-muted-foreground'
                    }
                  >
                    <Sparkles className="size-3" aria-hidden="true" />
                    Ưu tiên: {video.priorityLevel}
                  </span>
                )}

                {expired && (
                  <span className="inline-flex items-center gap-1 rounded-full border border-amber-500/30 bg-amber-500/10 px-2.5 py-0.5 text-xs font-medium text-amber-700 dark:text-amber-300">
                    Hết hạn ưu tiên
                  </span>
                )}

                {video.priorityUntil && (
                  <span className="inline-flex items-center gap-1 text-xs text-muted-foreground">
                    <Clock className="size-3" aria-hidden="true" />
                    Đến {formatAdminVideoDateTime(video.priorityUntil)}
                  </span>
                )}
              </div>

              {/* Caption */}
              <p className="line-clamp-2 text-sm font-medium text-foreground">
                {video.captionPreview || (
                  <span className="italic text-muted-foreground">Không có mô tả</span>
                )}
              </p>

              {/* Publisher & Date */}
              <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted-foreground">
                <span className="inline-flex items-center gap-1.5 text-foreground/90">
                  <User className="size-3.5 text-muted-foreground" aria-hidden="true" />
                  <span>{video.publisher?.fullName || `User #${video.publisher?.id ?? '?'}`}</span>
                  {video.publisher?.id && (
                    <span className="text-muted-foreground">(#{video.publisher.id})</span>
                  )}
                </span>
                <span>Đăng lúc {formatAdminVideoDateTime(video.createdAt)}</span>
              </div>

              {/* Linked product */}
              {video.product && (
                <div className="inline-flex max-w-full items-center gap-2 rounded-lg border border-border/70 bg-muted/35 px-2.5 py-1.5 text-xs">
                  <Package className="size-3.5 shrink-0 text-primary" aria-hidden="true" />
                  <span className="truncate font-medium text-foreground">
                    {video.product.name}
                  </span>
                  {productPrice && (
                    <span className="shrink-0 font-semibold text-primary tabular-nums">
                      {productPrice}
                    </span>
                  )}
                </div>
              )}
            </div>

            {/* Bottom bar: metrics + actions */}
            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-border/60 pt-3">
              <div className="flex items-center gap-4 text-xs text-muted-foreground tabular-nums">
                <span className="inline-flex items-center gap-1">
                  <Heart className="size-3.5" aria-hidden="true" />
                  {formatCompactCount(video.likeCount)} lượt thích
                </span>
                <span className="inline-flex items-center gap-1">
                  <MessageCircle className="size-3.5" aria-hidden="true" />
                  {formatCompactCount(video.commentCount)} bình luận
                </span>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => onViewDetail?.(video)}
                  className="h-8 cursor-pointer gap-1.5 px-2.5 text-xs"
                >
                  <Eye className="size-3.5" aria-hidden="true" />
                  Chi tiết
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => onEditPriority?.(video)}
                  className="h-8 cursor-pointer gap-1.5 px-2.5 text-xs"
                >
                  <Pin className="size-3.5" aria-hidden="true" />
                  Pin / Ưu tiên
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => onDelete?.(video)}
                  className="h-8 cursor-pointer gap-1.5 border-destructive/30 px-2.5 text-xs text-destructive hover:bg-destructive/10 hover:text-destructive"
                >
                  <Trash2 className="size-3.5" aria-hidden="true" />
                  Xóa
                </Button>
              </div>
            </div>
          </div>
        </div>
      </CardContent>
    </Card>
  )
}
