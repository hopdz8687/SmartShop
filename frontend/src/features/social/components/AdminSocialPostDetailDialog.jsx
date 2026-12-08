import { useState } from 'react'
import {
  AlertCircle,
  Clock,
  Flag,
  ImageOff,
  Package,
  Pin,
  RefreshCw,
  Share2,
  Sparkles,
  Trash2,
  User,
} from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'
import { AdminSocialCommentsTree } from '@/features/social/components/AdminSocialCommentsTree'
import { useAdminSocialPostDetailQuery } from '@/features/social/hooks/useAdminSocialModeration'
import {
  SOCIAL_POST_STATUS_LABELS,
  SOCIAL_REACTION_META,
  formatSocialCount,
  formatSocialPrice,
  mapSocialErrorMessage,
} from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const POST_STATUS_CLASSES = {
  PUBLISHED:
    'border-emerald-300 bg-emerald-50 text-emerald-800 dark:border-emerald-800 dark:bg-emerald-950/40 dark:text-emerald-200',
  HIDDEN:
    'border-amber-300 bg-amber-50 text-amber-800 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-200',
  DELETED: 'border-destructive/40 bg-destructive/10 text-destructive',
}

function PostDetailMediaItem({ item }) {
  const [failed, setFailed] = useState(false)
  const isVideo = item?.mediaType === 'VIDEO'

  if (!item?.url || failed) {
    return (
      <div className="flex h-36 flex-col items-center justify-center gap-1.5 rounded-xl border border-border/70 bg-muted/40 p-3 text-center text-xs text-muted-foreground">
        <ImageOff className="size-5" aria-hidden="true" />
        <span>Không thể hiển thị media #{item?.mediaId ?? '?'}</span>
      </div>
    )
  }

  if (isVideo) {
    return (
      <div className="overflow-hidden rounded-xl border border-border/70 bg-black">
        <video
          src={item.url}
          controls
          preload="metadata"
          onError={() => setFailed(true)}
          className="h-44 w-full object-contain"
        />
        <div className="bg-card px-2.5 py-1.5 text-[11px] text-muted-foreground">
          Media #{item.mediaId} · {item.mimeType || 'video'}
        </div>
      </div>
    )
  }

  return (
    <a
      href={item.url}
      target="_blank"
      rel="noreferrer"
      className="group overflow-hidden rounded-xl border border-border/70 bg-muted/20"
    >
      <img
        src={item.url}
        alt={`Media bài viết #${item.mediaId}`}
        loading="lazy"
        onError={() => setFailed(true)}
        className="h-36 w-full object-cover transition-transform group-hover:scale-[1.02]"
      />
      <div className="bg-card px-2.5 py-1.5 text-[11px] text-muted-foreground">
        Media #{item.mediaId} · {item.mimeType || 'image'}
      </div>
    </a>
  )
}

function TaggedProductRow({ product }) {
  const [imgFailed, setImgFailed] = useState(false)
  const priceLabel = formatSocialPrice(product.minPrice)

  return (
    <div className="flex items-center gap-3 rounded-xl border border-border/70 bg-muted/20 p-2.5">
      {product.primaryImageUrl && !imgFailed ? (
        <img
          src={product.primaryImageUrl}
          alt={product.name || `Sản phẩm #${product.id}`}
          loading="lazy"
          onError={() => setImgFailed(true)}
          className="size-12 shrink-0 rounded-lg border border-border/60 object-cover"
        />
      ) : (
        <div className="flex size-12 shrink-0 items-center justify-center rounded-lg border border-border/60 bg-muted text-muted-foreground">
          <Package className="size-5" aria-hidden="true" />
        </div>
      )}

      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-medium text-foreground">
          {product.name || `Sản phẩm #${product.id}`}
        </p>
        <div className="mt-0.5 flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
          <span className="font-mono">#{product.id}</span>
          {priceLabel && <span className="font-medium text-primary">{priceLabel}</span>}
          <Badge variant="outline" className="text-[11px]">
            {product.available ? 'Đang bán' : 'Không khả dụng'}
          </Badge>
        </div>
      </div>
    </div>
  )
}

function PostDetailContent({
  postId,
  onOpenPinPriority,
  onOpenDeletePost,
  onOpenDeleteComment,
}) {
  const detailQuery = useAdminSocialPostDetailQuery(postId, { enabled: Boolean(postId) })
  const post = detailQuery.data

  if (detailQuery.isLoading) {
    return (
      <div className="space-y-4">
        <Skeleton className="h-6 w-56" />
        <Skeleton className="h-28 w-full rounded-xl" />
        <Skeleton className="h-32 w-full rounded-xl" />
      </div>
    )
  }

  if (detailQuery.isError) {
    return (
      <Alert variant="destructive">
        <AlertCircle className="size-4" aria-hidden="true" />
        <AlertTitle>Không thể tải chi tiết bài viết</AlertTitle>
        <AlertDescription className="mt-1 flex flex-wrap items-center justify-between gap-2">
          <span>
            {mapSocialErrorMessage(
              detailQuery.error,
              'Đã xảy ra lỗi khi tải chi tiết bài viết.',
            )}
          </span>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => detailQuery.refetch()}
            className="cursor-pointer bg-card"
          >
            <RefreshCw className="size-3.5" aria-hidden="true" />
            Thử lại
          </Button>
        </AlertDescription>
      </Alert>
    )
  }

  if (!post) return null

  const statusLabel = SOCIAL_POST_STATUS_LABELS[post.status] || post.status
  const statusClass =
    POST_STATUS_CLASSES[post.status] ||
    'border-slate-300 bg-slate-100 text-slate-800 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300'

  const reactionEntries = Object.entries(post.reactionBreakdown || {}).filter(
    ([, count]) => Number(count) > 0,
  )
  const isDeleted = post.status === 'DELETED'

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex flex-wrap items-center gap-2">
          <Badge variant="outline" className="font-mono text-xs">
            Bài viết #{post.id}
          </Badge>
          <Badge variant="outline" className={cn('text-xs font-medium', statusClass)}>
            {statusLabel}
          </Badge>
          {post.pinned && (
            <Badge
              variant="outline"
              className={cn(
                'gap-1 text-xs font-medium',
                post.priorityActive
                  ? 'border-primary/40 bg-primary/10 text-primary'
                  : 'border-slate-300 bg-slate-100 text-slate-700 dark:border-slate-700 dark:bg-slate-900/60 dark:text-slate-300',
              )}
            >
              <Pin className="size-3" aria-hidden="true" />
              {post.priorityActive ? 'Đang ghim' : 'Ghim (Hết hạn)'}
            </Badge>
          )}
          {Number(post.priorityLevel ?? 0) > 0 && (
            <Badge variant="outline" className="gap-1 text-xs font-medium">
              <Sparkles className="size-3" aria-hidden="true" />
              Ưu tiên: {post.priorityLevel}
            </Badge>
          )}
          <Badge variant="outline" className="gap-1 text-xs">
            <Flag className="size-3" aria-hidden="true" />
            Chờ xử lý: {post.pendingReportCount ?? 0} / Tổng báo cáo: {post.totalReportCount ?? 0}
          </Badge>
        </div>

        {!isDeleted && (
          <div className="flex flex-wrap items-center gap-2">
            {onOpenPinPriority && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => onOpenPinPriority(post)}
                className="cursor-pointer gap-1.5"
              >
                <Pin className="size-3.5" aria-hidden="true" />
                Pin / Ưu tiên
              </Button>
            )}
            {onOpenDeletePost && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => onOpenDeletePost(post)}
                className="cursor-pointer gap-1.5 border-destructive/40 text-destructive hover:bg-destructive/10 hover:text-destructive"
              >
                <Trash2 className="size-3.5" aria-hidden="true" />
                Xóa bài viết
              </Button>
            )}
          </div>
        )}
      </div>

      <div className="grid grid-cols-1 gap-2 rounded-xl border border-border/70 bg-muted/20 p-3.5 text-xs text-muted-foreground sm:grid-cols-2">
        <div className="flex items-center gap-1.5 text-foreground">
          <User className="size-3.5 text-muted-foreground" aria-hidden="true" />
          <span>Tác giả:</span>
          <strong>{post.author?.fullName || `Người dùng #${post.author?.id ?? '?'}`}</strong>
          {post.author?.id != null && <span className="font-mono">(#{post.author.id})</span>}
        </div>
        <div className="flex items-center gap-1.5">
          <Clock className="size-3.5" aria-hidden="true" />
          <span>
            Tạo lúc: {post.createdAt ? new Date(post.createdAt).toLocaleString('vi-VN') : '—'}
          </span>
        </div>
        <div>
          Trạng thái ghim / ưu tiên:{' '}
          <strong className="text-foreground">
            {post.pinned ? 'Đang ghim' : 'Chưa ghim'} · Mức {post.priorityLevel ?? 0}
          </strong>
        </div>
        <div>
          Thời hạn ưu tiên:{' '}
          <strong className="text-foreground">
            {post.priorityUntil
              ? `${new Date(post.priorityUntil).toLocaleString('vi-VN')} (${
                  post.priorityActive ? 'Còn hiệu lực' : 'Đã hết hạn'
                })`
              : post.pinned || Number(post.priorityLevel ?? 0) > 0
                ? 'Vô thời hạn (Đang có hiệu lực)'
                : 'Không có'}
          </strong>
        </div>
        {post.updatedAt && (
          <div>Cập nhật: {new Date(post.updatedAt).toLocaleString('vi-VN')}</div>
        )}
        {post.editedAt && (
          <div>Chỉnh sửa: {new Date(post.editedAt).toLocaleString('vi-VN')}</div>
        )}
        {post.deletedAt && (
          <div className="text-destructive">
            Đã xóa lúc: {new Date(post.deletedAt).toLocaleString('vi-VN')}
          </div>
        )}
      </div>

      <div className="space-y-1.5">
        <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
          Nội dung đầy đủ
        </h3>
        <div className="rounded-xl border border-border/70 bg-card p-4 text-sm leading-relaxed text-foreground whitespace-pre-wrap break-words">
          {post.content ? (
            post.content
          ) : (
            <span className="italic text-muted-foreground">
              (Bài viết không có nội dung văn bản)
            </span>
          )}
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-2 rounded-xl border border-border/70 bg-muted/20 p-3 text-xs tabular-nums">
        <Badge variant="secondary">
          Tổng tương tác: {formatSocialCount(post.reactionCount)}
        </Badge>
        <Badge variant="secondary">
          Bình luận: {formatSocialCount(post.commentCount)}
        </Badge>
        <Badge variant="secondary" className="gap-1">
          <Share2 className="size-3" aria-hidden="true" />
          Chia sẻ: {formatSocialCount(post.shareCount)}
        </Badge>
        {reactionEntries.map(([type, count]) => {
          const meta = SOCIAL_REACTION_META[type]
          return (
            <span
              key={type}
              className="inline-flex items-center gap-1 rounded-full border border-border/70 bg-card px-2.5 py-0.5 text-xs"
            >
              <span>{meta?.emoji || ''}</span>
              <span>{meta?.label || type}:</span>
              <strong>{formatSocialCount(count)}</strong>
            </span>
          )
        })}
      </div>

      {post.media?.length > 0 && (
        <div className="space-y-2">
          <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
            Media đính kèm ({post.media.length})
          </h3>
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {post.media.map((item) => (
              <PostDetailMediaItem key={item.mediaId} item={item} />
            ))}
          </div>
        </div>
      )}

      {post.products?.length > 0 && (
        <div className="space-y-2">
          <h3 className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">
            Sản phẩm gắn thẻ ({post.products.length})
          </h3>
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2">
            {post.products.map((product) => (
              <TaggedProductRow key={product.id} product={product} />
            ))}
          </div>
        </div>
      )}

      <AdminSocialCommentsTree
        postId={postId}
        onDeleteComment={onOpenDeleteComment}
      />
    </div>
  )
}

export function AdminSocialPostDetailDialog({
  open,
  postId,
  onClose,
  onOpenPinPriority,
  onOpenDeletePost,
  onOpenDeleteComment,
}) {
  return (
    <AdminUserModalFrame
      open={open && Boolean(postId)}
      title={postId ? `Chi tiết bài viết #${postId}` : 'Chi tiết bài viết'}
      description="Xem nội dung, media, sản phẩm gắn thẻ, trạng thái ưu tiên và cây bình luận."
      maxWidthClass="max-w-4xl"
      onClose={onClose}
    >
      {postId ? (
        <PostDetailContent
          key={postId}
          postId={postId}
          onOpenPinPriority={onOpenPinPriority}
          onOpenDeletePost={onOpenDeletePost}
          onOpenDeleteComment={onOpenDeleteComment}
        />
      ) : null}
    </AdminUserModalFrame>
  )
}
