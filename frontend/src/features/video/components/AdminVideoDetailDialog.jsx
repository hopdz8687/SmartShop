import { useState } from 'react'
import {
  AlertCircle,
  Clock,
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
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'
import { AdminVideoCommentsTree } from '@/features/video/components/AdminVideoCommentsTree'
import { useAdminVideoDetailQuery } from '@/features/video/hooks/useAdminVideos'
import {
  formatAdminVideoDateTime,
  formatMediaSize,
  isVideoPriorityExpired,
  mapAdminVideoErrorMessage,
  resolveMediaKind,
} from '@/features/video/utils/adminVideoFormatters'
import { formatVideoPrice } from '@/features/video/utils/videoFormatters'

export function AdminVideoDetailDialog({
  videoId,
  onClose,
  onEditPriority,
  onDeleteVideo,
  onDeleteComment,
}) {
  const [failedMediaUrl, setFailedMediaUrl] = useState(null)
  const detailQuery = useAdminVideoDetailQuery(videoId, {
    enabled: Boolean(videoId),
  })

  if (!videoId) return null

  const detail = detailQuery.data
  const mediaUrl = detail?.media?.url || null
  const mediaKind = resolveMediaKind(detail?.media)
  const mediaFailed = Boolean(mediaUrl && failedMediaUrl === mediaUrl)
  const mediaSizeLabel = formatMediaSize(detail?.media?.sizeBytes)
  const expired = isVideoPriorityExpired(detail)
  const productPrice = formatVideoPrice(detail?.product?.minPrice)

  return (
    <AdminUserModalFrame
      open={Boolean(videoId)}
      title={`Chi tiết Video #${videoId}`}
      description="Thông tin đầy đủ, cấu hình Pin/Priority và cây bình luận."
      maxWidthClass="max-w-4xl"
      onClose={onClose}
    >
      {detailQuery.isLoading ? (
        <div className="space-y-4">
          <Skeleton className="h-64 w-full rounded-xl" />
          <Skeleton className="h-24 w-full rounded-xl" />
          <Skeleton className="h-40 w-full rounded-xl" />
        </div>
      ) : detailQuery.isError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="flex items-center justify-between gap-2">
            <span>
              {mapAdminVideoErrorMessage(
                detailQuery.error,
                'Không thể tải chi tiết video.',
              )}
            </span>
            <Button type="button" variant="outline" size="sm" onClick={() => detailQuery.refetch()}>
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : detail ? (
        <div className="space-y-6">
          <div className="grid grid-cols-1 gap-5 md:grid-cols-12">
            {/* Video / Media player */}
            <div className="md:col-span-5">
              <div className="relative flex aspect-[9/12] max-h-96 w-full items-center justify-center overflow-hidden rounded-xl border border-border/80 bg-black/90">
                {mediaUrl && !mediaFailed && mediaKind === 'VIDEO' ? (
                  <video
                    key={mediaUrl}
                    src={mediaUrl}
                    controls
                    playsInline
                    preload="metadata"
                    onError={() => setFailedMediaUrl(mediaUrl)}
                    className="h-full w-full object-contain"
                  />
                ) : mediaUrl && !mediaFailed && mediaKind === 'IMAGE' ? (
                  <img
                    src={mediaUrl}
                    alt={detail.caption || `Video #${detail.id}`}
                    onError={() => setFailedMediaUrl(mediaUrl)}
                    className="h-full w-full object-contain"
                  />
                ) : (
                  <div className="flex flex-col items-center gap-2 px-4 text-center text-muted-foreground">
                    {mediaKind === 'OTHER' && mediaUrl ? (
                      <FileText className="size-8 opacity-60" aria-hidden="true" />
                    ) : (
                      <Film className="size-8 opacity-60" aria-hidden="true" />
                    )}
                    <span className="text-xs">
                      {mediaFailed
                        ? 'Không thể tải tệp media'
                        : mediaUrl
                          ? `Loại tệp không hỗ trợ phát trực tiếp (${detail.media?.mimeType || 'unknown'})`
                          : 'Video chưa có tệp media'}
                    </span>
                  </div>
                )}
              </div>
              {detail.media && (
                <p className="mt-2 text-xs text-muted-foreground">
                  Media #{detail.media.mediaId} · {detail.media.mimeType || 'media'}
                  {mediaSizeLabel ? ` · ${mediaSizeLabel}` : ''}
                </p>
              )}
            </div>

            {/* Metadata */}
            <div className="space-y-4 md:col-span-7">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex flex-wrap items-center gap-1.5">
                  <span
                    className={
                      detail.pinned && detail.priorityActive
                        ? 'inline-flex items-center gap-1 rounded-full bg-primary/12 px-2.5 py-0.5 text-xs font-medium text-primary'
                        : 'inline-flex items-center gap-1 rounded-full bg-muted px-2.5 py-0.5 text-xs font-medium text-muted-foreground'
                    }
                  >
                    <Pin className="size-3" aria-hidden="true" />
                    {detail.pinned ? 'Đang ghim' : 'Không ghim'}
                  </span>
                  <span className="inline-flex items-center gap-1 rounded-full bg-amber-500/12 px-2.5 py-0.5 text-xs font-medium text-amber-700 dark:text-amber-300">
                    <Sparkles className="size-3" aria-hidden="true" />
                    Priority: {detail.priorityLevel}
                  </span>
                  {expired && (
                    <span className="inline-flex items-center rounded-full border border-amber-500/30 bg-amber-500/10 px-2.5 py-0.5 text-xs font-medium text-amber-700 dark:text-amber-300">
                      Đã hết hạn
                    </span>
                  )}
                </div>

                <div className="flex items-center gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => onEditPriority?.(detail)}
                    className="h-8 cursor-pointer gap-1.5 text-xs"
                  >
                    <Pin className="size-3.5" aria-hidden="true" />
                    Chỉnh Pin / Ưu tiên
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => onDeleteVideo?.(detail)}
                    className="h-8 cursor-pointer gap-1.5 border-destructive/30 text-xs text-destructive hover:bg-destructive/10 hover:text-destructive"
                  >
                    <Trash2 className="size-3.5" aria-hidden="true" />
                    Xóa Video
                  </Button>
                </div>
              </div>

              <div className="rounded-xl border border-border/80 bg-muted/20 p-3.5">
                <p className="mb-1 text-xs font-medium text-muted-foreground">Mô tả video</p>
                <p className="whitespace-pre-wrap break-words text-sm text-foreground">
                  {detail.caption || <span className="italic text-muted-foreground">Không có mô tả</span>}
                </p>
              </div>

              <div className="grid grid-cols-1 gap-3 text-xs sm:grid-cols-2">
                <div className="rounded-lg border border-border/70 p-3">
                  <p className="mb-1 flex items-center gap-1.5 font-medium text-muted-foreground">
                    <User className="size-3.5" aria-hidden="true" />
                    Người đăng
                  </p>
                  <p className="font-semibold text-foreground">
                    {detail.publisher?.fullName || `User #${detail.publisher?.id ?? '?'}`}
                  </p>
                  <p className="text-muted-foreground">User ID: #{detail.publisher?.id ?? '?'}</p>
                </div>

                <div className="rounded-lg border border-border/70 p-3">
                  <p className="mb-1 flex items-center gap-1.5 font-medium text-muted-foreground">
                    <Clock className="size-3.5" aria-hidden="true" />
                    Thời gian & Tương tác
                  </p>
                  <p className="text-foreground">Đăng: {formatAdminVideoDateTime(detail.createdAt)}</p>
                  <div className="mt-1 flex items-center gap-3 text-muted-foreground tabular-nums">
                    <span className="inline-flex items-center gap-1">
                      <Heart className="size-3" aria-hidden="true" />
                      {detail.likeCount}
                    </span>
                    <span className="inline-flex items-center gap-1">
                      <MessageCircle className="size-3" aria-hidden="true" />
                      {detail.commentCount}
                    </span>
                  </div>
                </div>
              </div>

              <div className="rounded-lg border border-border/70 p-3 text-xs">
                <p className="mb-1 font-medium text-muted-foreground">Chi tiết Pin / Priority</p>
                <div className="grid grid-cols-1 gap-1.5 sm:grid-cols-2">
                  <p>
                    Hiệu lực:{' '}
                    <strong className="text-foreground">
                      {detail.priorityActive ? 'Đang kích hoạt' : expired ? 'Đã hết hạn' : 'Không áp dụng'}
                    </strong>
                  </p>
                  <p>
                    Thời hạn:{' '}
                    <strong className="text-foreground">
                      {detail.priorityUntil
                        ? formatAdminVideoDateTime(detail.priorityUntil)
                        : 'Vô thời hạn'}
                    </strong>
                  </p>
                  {detail.priorityUpdatedAt && (
                    <p className="sm:col-span-2 text-muted-foreground">
                      Cập nhật lần cuối: {formatAdminVideoDateTime(detail.priorityUpdatedAt)}
                      {detail.priorityUpdatedByName
                        ? ` bởi ${detail.priorityUpdatedByName}`
                        : detail.priorityUpdatedById
                          ? ` bởi Admin #${detail.priorityUpdatedById}`
                          : ''}
                    </p>
                  )}
                </div>
              </div>

              {detail.product && (
                <div className="flex items-center gap-3 rounded-lg border border-border/70 bg-muted/20 p-3 text-xs">
                  {detail.product.primaryImageUrl ? (
                    <img
                      src={detail.product.primaryImageUrl}
                      alt={detail.product.name}
                      className="size-12 shrink-0 rounded-md border border-border/70 object-cover"
                    />
                  ) : (
                    <div className="flex size-12 shrink-0 items-center justify-center rounded-md border border-border/70 bg-muted">
                      <Package className="size-5 text-muted-foreground" aria-hidden="true" />
                    </div>
                  )}
                  <div className="min-w-0 flex-1">
                    <p className="truncate font-semibold text-foreground">
                      {detail.product.name}
                    </p>
                    <p className="text-muted-foreground">
                      Product #{detail.product.id}
                      {detail.product.slug ? ` · ${detail.product.slug}` : ''}
                    </p>
                    {productPrice && (
                      <p className="font-semibold text-primary tabular-nums">{productPrice}</p>
                    )}
                  </div>
                </div>
              )}
            </div>
          </div>

          <div className="border-t border-border/80 pt-4">
            <AdminVideoCommentsTree
              key={detail.id}
              videoId={detail.id}
              onDeleteComment={(comment) => onDeleteComment?.(detail.id, comment)}
            />
          </div>
        </div>
      ) : null}
    </AdminUserModalFrame>
  )
}
