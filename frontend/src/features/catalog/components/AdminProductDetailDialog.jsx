import { useState } from 'react'
import {
  AlertCircle,
  Clock,
  ImageOff,
  Package,
  Pin,
  RefreshCw,
  ShoppingBag,
  Sparkles,
  Star,
  Store,
  Trash2,
  User,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminUserModalFrame } from '@/features/admin/components/AdminUserModalFrame'
import { useAdminProductDetailQuery } from '@/features/catalog/hooks/useAdminProducts'
import {
  formatAdminProductDateTime,
  isProductPriorityExpired,
  mapAdminProductErrorMessage,
} from '@/features/catalog/utils/adminProductFormatters'
import {
  formatCurrency,
  formatMetricCount,
  getProductStatusMeta,
} from '@/features/catalog/utils/catalogFormatters'
import { getProductGalleryImages } from '@/features/catalog/utils/productMedia'
import { cn } from '@/lib/utils'

export function AdminProductDetailDialog({
  productId,
  onClose,
  onEditStatus,
  onEditPriority,
  onDelete,
}) {
  const [selectedImageUrl, setSelectedImageUrl] = useState(null)
  const [brokenUrls, setBrokenUrls] = useState(() => new Set())

  const detailQuery = useAdminProductDetailQuery(productId, {
    enabled: Boolean(productId),
  })

  if (!productId) return null

  const detail = detailQuery.data
  const { galleryImages, primaryImageUrl } = getProductGalleryImages(detail)
  const activeUrl = selectedImageUrl && galleryImages.some((g) => g.url === selectedImageUrl)
    ? selectedImageUrl
    : primaryImageUrl
  const isDeleted = Boolean(detail?.deletedAt)
  const expired = isProductPriorityExpired(detail)
  const statusMeta = getProductStatusMeta(detail?.status)

  const handleMarkBroken = (url) => {
    setBrokenUrls((prev) => {
      const next = new Set(prev)
      next.add(url)
      return next
    })
  }

  return (
    <AdminUserModalFrame
      open={Boolean(productId)}
      title={`Chi tiết Sản phẩm #${productId}`}
      description="Hình ảnh, biến thể, tồn kho, cửa hàng và cấu hình Pin / Priority."
      maxWidthClass="max-w-5xl"
      onClose={onClose}
    >
      {detailQuery.isLoading ? (
        <div className="space-y-4">
          <div className="grid grid-cols-1 gap-4 md:grid-cols-12">
            <Skeleton className="h-72 rounded-xl md:col-span-5" />
            <Skeleton className="h-72 rounded-xl md:col-span-7" />
          </div>
          <Skeleton className="h-40 rounded-xl" />
        </div>
      ) : detailQuery.isError ? (
        <Alert variant="destructive">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
            <span>
              {mapAdminProductErrorMessage(
                detailQuery.error,
                'Không thể tải chi tiết sản phẩm.',
              )}
            </span>
            <Button type="button" variant="outline" size="sm" onClick={() => detailQuery.refetch()}>
              <RefreshCw className="mr-1.5 size-3.5" aria-hidden="true" />
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : detail ? (
        <div className="space-y-6">
          <div className="grid grid-cols-1 gap-5 md:grid-cols-12">
            {/* Image gallery */}
            <div className="space-y-3 md:col-span-5">
              <div className="relative flex aspect-square w-full items-center justify-center overflow-hidden rounded-xl border border-border/80 bg-muted/40">
                {activeUrl && !brokenUrls.has(activeUrl) ? (
                  <img
                    src={activeUrl}
                    alt={detail.name}
                    onError={() => handleMarkBroken(activeUrl)}
                    className="h-full w-full object-contain"
                  />
                ) : (
                  <div className="flex flex-col items-center gap-2 text-muted-foreground">
                    <ImageOff className="size-10 opacity-50" aria-hidden="true" />
                    <span className="text-xs">
                      {activeUrl ? 'Không tải được hình ảnh' : 'Chưa có hình ảnh'}
                    </span>
                  </div>
                )}
                {isDeleted && (
                  <span className="absolute top-3 left-3 rounded-full bg-destructive px-2.5 py-1 text-xs font-semibold text-white">
                    Đã xóa mềm
                  </span>
                )}
              </div>

              {galleryImages.length > 1 && (
                <div className="flex gap-2 overflow-x-auto pb-1">
                  {galleryImages.map((img) => {
                    const isActive = img.url === activeUrl
                    return (
                      <button
                        key={img.key}
                        type="button"
                        onClick={() => setSelectedImageUrl(img.url)}
                        className={cn(
                          'size-16 shrink-0 cursor-pointer overflow-hidden rounded-lg border-2 bg-muted/40 transition-colors',
                          isActive ? 'border-primary' : 'border-border/70 hover:border-border',
                        )}
                      >
                        {brokenUrls.has(img.url) ? (
                          <div className="flex h-full w-full items-center justify-center text-muted-foreground">
                            <ImageOff className="size-4" aria-hidden="true" />
                          </div>
                        ) : (
                          <img
                            src={img.url}
                            alt={img.alt}
                            onError={() => handleMarkBroken(img.url)}
                            className="h-full w-full object-cover"
                          />
                        )}
                      </button>
                    )
                  })}
                </div>
              )}

              <p className="text-xs text-muted-foreground">
                {detail.mediaImages?.length || 0} media mới · {detail.images?.length || 0} ảnh legacy
              </p>
            </div>

            {/* Product info */}
            <div className="space-y-4 md:col-span-7">
              <div className="space-y-2">
                <div className="flex flex-wrap items-center gap-1.5">
                  <span
                    className={cn(
                      'inline-flex items-center rounded-full border px-2.5 py-0.5 text-xs font-semibold',
                      statusMeta.className,
                    )}
                  >
                    {statusMeta.label}
                  </span>
                  {isDeleted && (
                    <span className="inline-flex items-center rounded-full border border-destructive/30 bg-destructive/10 px-2.5 py-0.5 text-xs font-semibold text-destructive">
                      Đã xóa mềm ({formatAdminProductDateTime(detail.deletedAt)})
                    </span>
                  )}
                  {detail.pinned && (
                    <span
                      className={cn(
                        'inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-medium',
                        detail.priorityActive
                          ? 'bg-primary/12 text-primary'
                          : 'bg-muted text-muted-foreground',
                      )}
                    >
                      <Pin className="size-3" aria-hidden="true" />
                      {detail.priorityActive ? 'Đang ghim' : 'Đã ghim (không hiệu lực)'}
                    </span>
                  )}
                  {detail.priorityLevel > 0 && (
                    <span
                      className={cn(
                        'inline-flex items-center gap-1 rounded-full px-2.5 py-0.5 text-xs font-medium',
                        detail.priorityActive
                          ? 'bg-amber-500/12 text-amber-700 dark:text-amber-300'
                          : 'bg-muted text-muted-foreground',
                      )}
                    >
                      <Sparkles className="size-3" aria-hidden="true" />
                      Ưu tiên: {detail.priorityLevel}
                    </span>
                  )}
                  {expired && (
                    <span className="inline-flex items-center rounded-full border border-amber-500/30 bg-amber-500/10 px-2.5 py-0.5 text-xs font-medium text-amber-700 dark:text-amber-300">
                      Hết hạn ưu tiên
                    </span>
                  )}
                </div>

                <h2 className="text-lg font-bold text-foreground">{detail.name}</h2>
                <p className="text-xs text-muted-foreground">
                  Slug: <code className="text-foreground">{detail.slug}</code>
                  {detail.brand ? ` · Thương hiệu: ${detail.brand}` : ''}
                  {detail.categoryName ? ` · Danh mục: ${detail.categoryName}` : ''}
                </p>
              </div>

              {!isDeleted && (
                <div className="flex flex-wrap items-center gap-2">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => onEditStatus?.(detail)}
                    className="h-8 cursor-pointer text-xs"
                  >
                    Đổi trạng thái
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => onEditPriority?.(detail)}
                    className="h-8 cursor-pointer gap-1.5 text-xs"
                  >
                    <Pin className="size-3.5" aria-hidden="true" />
                    Pin / Ưu tiên
                  </Button>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => onDelete?.(detail)}
                    className="h-8 cursor-pointer gap-1.5 border-destructive/30 text-xs text-destructive hover:bg-destructive/10 hover:text-destructive"
                  >
                    <Trash2 className="size-3.5" aria-hidden="true" />
                    Xóa mềm
                  </Button>
                </div>
              )}

              <div className="grid grid-cols-1 gap-3 text-xs sm:grid-cols-2">
                <div className="rounded-lg border border-border/70 p-3">
                  <p className="mb-1 flex items-center gap-1.5 font-medium text-muted-foreground">
                    <Store className="size-3.5" aria-hidden="true" />
                    Cửa hàng & Người bán
                  </p>
                  <p className="font-semibold text-foreground">{detail.storeName}</p>
                  <p className="mt-0.5 flex items-center gap-1 text-muted-foreground">
                    <User className="size-3" aria-hidden="true" />
                    {detail.sellerName || '—'} (#{detail.sellerUserId ?? '?'}) · Store #{detail.storeId}
                  </p>
                </div>

                <div className="rounded-lg border border-border/70 p-3">
                  <p className="mb-1 flex items-center gap-1.5 font-medium text-muted-foreground">
                    <ShoppingBag className="size-3.5" aria-hidden="true" />
                    Thống kê & Lịch sử
                  </p>
                  <div className="flex flex-wrap items-center gap-x-3 gap-y-1 text-foreground tabular-nums">
                    <span className="inline-flex items-center gap-1">
                      <Star className="size-3 text-amber-500" aria-hidden="true" />
                      {(detail.averageRating ?? 0).toFixed(1)} ({formatMetricCount(detail.reviewCount)})
                    </span>
                    <span>Đã bán: <strong>{formatMetricCount(detail.soldCount)}</strong></span>
                    <span>Dòng đơn hàng: <strong>{formatMetricCount(detail.orderItemCount)}</strong></span>
                  </div>
                </div>
              </div>

              <div className="rounded-lg border border-border/70 p-3 text-xs">
                <p className="mb-1 flex items-center gap-1.5 font-medium text-muted-foreground">
                  <Clock className="size-3.5" aria-hidden="true" />
                  Cấu hình Pin / Priority & Thời gian
                </p>
                <div className="grid grid-cols-1 gap-1 sm:grid-cols-2">
                  <p>Thời hạn: <strong>{detail.priorityUntil ? formatAdminProductDateTime(detail.priorityUntil) : 'Vô thời hạn'}</strong></p>
                  <p>Tạo lúc: <strong>{formatAdminProductDateTime(detail.createdAt)}</strong></p>
                  <p>Cập nhật: <strong>{formatAdminProductDateTime(detail.updatedAt)}</strong></p>
                  {detail.priorityUpdatedAt && (
                    <p>
                      Cập nhật ưu tiên: <strong>{formatAdminProductDateTime(detail.priorityUpdatedAt)}</strong>
                      {detail.priorityUpdatedByName ? ` (${detail.priorityUpdatedByName})` : ''}
                    </p>
                  )}
                </div>
              </div>

              <div className="rounded-lg border border-border/70 bg-muted/20 p-3">
                <p className="mb-1 text-xs font-medium text-muted-foreground">Mô tả sản phẩm</p>
                <p className="max-h-36 overflow-y-auto whitespace-pre-wrap break-words text-sm text-foreground">
                  {detail.description || <span className="italic text-muted-foreground">Không có mô tả</span>}
                </p>
              </div>
            </div>
          </div>

          {/* Variants table */}
          <div className="space-y-2 border-t border-border/80 pt-4">
            <h3 className="flex items-center gap-2 text-sm font-semibold text-foreground">
              <Package className="size-4 text-primary" aria-hidden="true" />
              Biến thể sản phẩm ({detail.variants?.length || 0})
            </h3>
            <div className="overflow-x-auto rounded-xl border border-border/80">
              <table className="w-full min-w-[600px] border-collapse text-left text-xs">
                <thead className="bg-muted/50 text-muted-foreground">
                  <tr>
                    <th className="px-3 py-2.5 font-medium">SKU</th>
                    <th className="px-3 py-2.5 font-medium">Tên biến thể</th>
                    <th className="px-3 py-2.5 font-medium">Giá bán</th>
                    <th className="px-3 py-2.5 font-medium">Tồn kho</th>
                    <th className="px-3 py-2.5 font-medium">Trạng thái</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-border/70">
                  {(detail.variants || []).length === 0 ? (
                    <tr>
                      <td colSpan={5} className="px-3 py-6 text-center text-muted-foreground">
                        Không có biến thể nào.
                      </td>
                    </tr>
                  ) : (
                    detail.variants.map((v) => (
                      <tr key={v.id} className="hover:bg-muted/25">
                        <td className="px-3 py-2.5 font-mono font-medium text-foreground">
                          {v.sku}
                          {v.isDefault && (
                            <span className="ml-2 rounded bg-primary/12 px-1.5 py-0.5 font-sans text-[10px] font-semibold text-primary">
                              Mặc định
                            </span>
                          )}
                        </td>
                        <td className="px-3 py-2.5 text-foreground">{v.variantName || '—'}</td>
                        <td className="px-3 py-2.5 font-semibold text-foreground tabular-nums">
                          {formatCurrency(v.price)}
                        </td>
                        <td className="px-3 py-2.5 tabular-nums">{formatMetricCount(v.stockQuantity)}</td>
                        <td className="px-3 py-2.5">
                          <span
                            className={cn(
                              'rounded-full border px-2 py-0.5 text-[11px] font-medium',
                              v.status === 'ACTIVE'
                                ? 'border-green-200 bg-green-50 text-green-700'
                                : 'border-slate-200 bg-slate-100 text-slate-600',
                            )}
                          >
                            {v.status === 'ACTIVE' ? 'Hoạt động' : 'Ngừng'}
                          </span>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      ) : null}
    </AdminUserModalFrame>
  )
}
