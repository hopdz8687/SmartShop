import { useEffect, useState } from 'react'
import {
  AlertCircle,
  CheckCircle2,
  ClipboardList,
  Eye,
  ImageOff,
  Package,
  Pin,
  RefreshCw,
  Sparkles,
  Store,
  Trash2,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminProductDeleteDialog } from '@/features/catalog/components/AdminProductDeleteDialog'
import { AdminProductDetailDialog } from '@/features/catalog/components/AdminProductDetailDialog'
import { AdminProductFilters } from '@/features/catalog/components/AdminProductFilters'
import { AdminProductModerationLogsSection } from '@/features/catalog/components/AdminProductModerationLogsSection'
import { AdminProductPagination } from '@/features/catalog/components/AdminProductPagination'
import { AdminProductPinPriorityDialog } from '@/features/catalog/components/AdminProductPinPriorityDialog'
import { AdminProductStatusDialog } from '@/features/catalog/components/AdminProductStatusDialog'
import {
  useAdminProductCategoriesQuery,
  useAdminProductsQuery,
  useDeleteAdminProductMutation,
  useResetAdminProductPriorityMutation,
  useUpdateAdminProductPriorityMutation,
  useUpdateAdminProductStatusMutation,
} from '@/features/catalog/hooks/useAdminProducts'
import {
  formatAdminProductDateTime,
  isProductPriorityExpired,
  mapAdminProductErrorMessage,
} from '@/features/catalog/utils/adminProductFormatters'
import {
  formatMetricCount,
  formatPriceRange,
  getProductStatusMeta,
} from '@/features/catalog/utils/catalogFormatters'
import { cn } from '@/lib/utils'

const PAGE_SIZE = 20

function ProductThumbnail({ url, name, isDeleted }) {
  const [failed, setFailed] = useState(false)
  return (
    <div className="relative size-16 shrink-0 overflow-hidden rounded-lg border border-border/80 bg-muted/40">
      {url && !failed ? (
        <img
          src={url}
          alt={name}
          onError={() => setFailed(true)}
          className={cn(
            'h-full w-full object-cover',
            isDeleted && 'opacity-50 grayscale',
          )}
        />
      ) : (
        <div className="flex h-full w-full items-center justify-center text-muted-foreground">
          <ImageOff className="size-5 opacity-60" aria-hidden="true" />
        </div>
      )}
    </div>
  )
}

export function AdminProductsPage() {
  const [activeTab, setActiveTab] = useState('products')

  const [keywordInput, setKeywordInput] = useState('')
  const [debouncedKeyword, setDebouncedKeyword] = useState('')
  const [status, setStatus] = useState('')
  const [categoryId, setCategoryId] = useState('')
  const [storeIdInput, setStoreIdInput] = useState('')
  const [pinnedOnly, setPinnedOnly] = useState('')
  const [includeDeleted, setIncludeDeleted] = useState(false)
  const [sort, setSort] = useState('newest')
  const [page, setPage] = useState(0)

  const [selectedProductId, setSelectedProductId] = useState(null)
  const [statusTarget, setStatusTarget] = useState(null)
  const [statusError, setStatusError] = useState(null)
  const [priorityTarget, setPriorityTarget] = useState(null)
  const [priorityError, setPriorityError] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)
  const [feedback, setFeedback] = useState(null)

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedKeyword(keywordInput.trim())
    }, 300)
    return () => clearTimeout(timer)
  }, [keywordInput])

  const categoriesQuery = useAdminProductCategoriesQuery()
  const categories = Array.isArray(categoriesQuery.data)
    ? categoriesQuery.data
    : categoriesQuery.data?.content || []

  const productsQuery = useAdminProductsQuery({
    status,
    storeId: storeIdInput,
    categoryId,
    keyword: debouncedKeyword,
    includeDeleted,
    pinnedOnly,
    page,
    size: PAGE_SIZE,
    sort,
    enabled: activeTab === 'products',
  })

  const updateStatusMutation = useUpdateAdminProductStatusMutation()
  const updatePriorityMutation = useUpdateAdminProductPriorityMutation()
  const resetPriorityMutation = useResetAdminProductPriorityMutation()
  const deleteProductMutation = useDeleteAdminProductMutation()

  const isPrioritySubmitting =
    updatePriorityMutation.isPending || resetPriorityMutation.isPending

  const pageData = productsQuery.data
  const products = pageData?.content || []
  const totalElements = pageData?.totalElements ?? 0
  const totalPages = pageData?.totalPages ?? 0
  const activePriorityOnPage = products.filter((p) => p.priorityActive).length

  const hasActiveFilters = Boolean(
    keywordInput.trim() ||
      status ||
      categoryId ||
      storeIdInput.trim() ||
      pinnedOnly ||
      includeDeleted ||
      sort !== 'newest',
  )

  const handleResetFilters = () => {
    setKeywordInput('')
    setDebouncedKeyword('')
    setStatus('')
    setCategoryId('')
    setStoreIdInput('')
    setPinnedOnly('')
    setIncludeDeleted(false)
    setSort('newest')
    setPage(0)
  }

  const handleSaveStatus = async ({ status: nextStatus, reason }) => {
    if (!statusTarget) return
    setStatusError(null)
    try {
      await updateStatusMutation.mutateAsync({
        productId: statusTarget.id,
        status: nextStatus,
        reason,
      })
      setFeedback(`Đã cập nhật trạng thái sản phẩm #${statusTarget.id} sang ${nextStatus}.`)
      setStatusTarget(null)
    } catch (err) {
      setStatusError(
        mapAdminProductErrorMessage(err, 'Không thể cập nhật trạng thái sản phẩm.'),
      )
    }
  }

  const handleSavePriority = async (payload) => {
    if (!priorityTarget) return
    setPriorityError(null)
    try {
      await updatePriorityMutation.mutateAsync({
        productId: priorityTarget.id,
        ...payload,
      })
      setFeedback(`Đã cập nhật Pin / Ưu tiên cho sản phẩm #${priorityTarget.id}.`)
      setPriorityTarget(null)
    } catch (err) {
      setPriorityError(
        mapAdminProductErrorMessage(err, 'Không thể cập nhật Pin / Ưu tiên.'),
      )
    }
  }

  const handleResetPriority = async (reason) => {
    if (!priorityTarget) return
    setPriorityError(null)
    try {
      await resetPriorityMutation.mutateAsync({
        productId: priorityTarget.id,
        reason,
      })
      setFeedback(`Đã đặt lại Pin / Ưu tiên sản phẩm #${priorityTarget.id} về mặc định.`)
      setPriorityTarget(null)
    } catch (err) {
      setPriorityError(
        mapAdminProductErrorMessage(err, 'Không thể đặt lại Pin / Ưu tiên.'),
      )
    }
  }

  const handleConfirmDelete = async (reason) => {
    if (!deleteTarget) return
    setDeleteError(null)
    try {
      const targetId = deleteTarget.id
      await deleteProductMutation.mutateAsync({ productId: targetId, reason })
      setFeedback(`Đã xóa mềm sản phẩm #${targetId} và tách MediaLink vào hàng đợi Cleanup.`)
      setDeleteTarget(null)
    } catch (err) {
      setDeleteError(
        mapAdminProductErrorMessage(err, 'Không thể xóa mềm sản phẩm.'),
      )
    }
  }

  return (
    <AppShell>
      <div className="mx-auto w-full max-w-7xl space-y-6 px-4 py-6 sm:px-6">
        {/* Header */}
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-2.5">
            <div className="flex size-10 items-center justify-center rounded-xl bg-primary/10 text-primary">
              <Package className="size-5" aria-hidden="true" />
            </div>
            <div>
              <h1 className="text-xl font-bold tracking-tight text-foreground sm:text-2xl">
                Quản lý Sản phẩm
              </h1>
              <p className="text-xs text-muted-foreground sm:text-sm">
                Quản trị sản phẩm toàn hệ thống, điều phối Pin / Priority trên sort mặc định và theo dõi nhật ký thao tác.
              </p>
            </div>
          </div>

          {activeTab === 'products' && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => productsQuery.refetch()}
              disabled={productsQuery.isFetching}
              className="h-9 cursor-pointer gap-1.5 self-start sm:self-auto"
            >
              <RefreshCw
                className={cn('size-4', productsQuery.isFetching && 'animate-spin')}
                aria-hidden="true"
              />
              Làm mới
            </Button>
          )}
        </div>

        {/* Summary KPI cards (real API data only) */}
        {activeTab === 'products' && (
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <Card className="border-border/80">
              <CardContent className="flex items-center justify-between p-4">
                <div>
                  <p className="text-xs font-medium text-muted-foreground">
                    {hasActiveFilters ? 'Sản phẩm khớp bộ lọc' : 'Tổng sản phẩm đang quản lý'}
                  </p>
                  <p className="mt-1 text-2xl font-bold text-foreground tabular-nums">
                    {productsQuery.isLoading ? '—' : totalElements.toLocaleString('vi-VN')}
                  </p>
                </div>
                <div className="flex size-10 items-center justify-center rounded-lg bg-primary/10 text-primary">
                  <Package className="size-5" aria-hidden="true" />
                </div>
              </CardContent>
            </Card>

            <Card className="border-border/80">
              <CardContent className="flex items-center justify-between p-4">
                <div>
                  <p className="text-xs font-medium text-muted-foreground">
                    Đang ưu tiên (trang hiện tại)
                  </p>
                  <p className="mt-1 text-2xl font-bold text-foreground tabular-nums">
                    {productsQuery.isLoading ? '—' : activePriorityOnPage}
                  </p>
                </div>
                <div className="flex size-10 items-center justify-center rounded-lg bg-amber-500/12 text-amber-600 dark:text-amber-300">
                  <Pin className="size-5" aria-hidden="true" />
                </div>
              </CardContent>
            </Card>

            <Card className="border-border/80">
              <CardContent className="flex items-center justify-between p-4">
                <div>
                  <p className="text-xs font-medium text-muted-foreground">Phân trang hiện tại</p>
                  <p className="mt-1 text-2xl font-bold text-foreground tabular-nums">
                    {productsQuery.isLoading
                      ? '—'
                      : totalPages > 0
                        ? `${page + 1} / ${totalPages}`
                        : '0 / 0'}
                  </p>
                </div>
                <div className="flex size-10 items-center justify-center rounded-lg bg-muted text-muted-foreground">
                  <ClipboardList className="size-5" aria-hidden="true" />
                </div>
              </CardContent>
            </Card>
          </div>
        )}

        {/* Feedback alert */}
        {feedback && (
          <Alert className="border-emerald-500/40 bg-emerald-500/10 text-emerald-800 dark:text-emerald-200">
            <CheckCircle2 className="size-4" aria-hidden="true" />
            <AlertTitle className="text-sm font-semibold">Thao tác thành công</AlertTitle>
            <AlertDescription className="flex items-center justify-between gap-2 text-xs">
              <span>{feedback}</span>
              <button
                type="button"
                onClick={() => setFeedback(null)}
                className="cursor-pointer rounded-md p-1 hover:bg-emerald-500/15"
                aria-label="Đóng thông báo"
              >
                <X className="size-3.5" aria-hidden="true" />
              </button>
            </AlertDescription>
          </Alert>
        )}

        {/* Tabs */}
        <div className="flex flex-wrap items-center gap-2 border-b border-border/80 pb-3">
          <Button
            type="button"
            variant={activeTab === 'products' ? 'default' : 'ghost'}
            size="sm"
            onClick={() => setActiveTab('products')}
            className="cursor-pointer gap-1.5"
          >
            <Package className="size-4" aria-hidden="true" />
            Danh sách Sản phẩm
          </Button>
          <Button
            type="button"
            variant={activeTab === 'logs' ? 'default' : 'ghost'}
            size="sm"
            onClick={() => setActiveTab('logs')}
            className="cursor-pointer gap-1.5"
          >
            <ClipboardList className="size-4" aria-hidden="true" />
            Nhật ký kiểm duyệt
          </Button>
        </div>

        {activeTab === 'products' ? (
          <div className="space-y-4">
            <AdminProductFilters
              keywordInput={keywordInput}
              status={status}
              categoryId={categoryId}
              storeIdInput={storeIdInput}
              pinnedOnly={pinnedOnly}
              includeDeleted={includeDeleted}
              sort={sort}
              categories={categories}
              hasActiveFilters={hasActiveFilters}
              onKeywordChange={(v) => {
                setKeywordInput(v)
                setPage(0)
              }}
              onStatusChange={(v) => {
                setStatus(v)
                setPage(0)
              }}
              onCategoryChange={(v) => {
                setCategoryId(v)
                setPage(0)
              }}
              onStoreIdChange={(v) => {
                setStoreIdInput(v)
                setPage(0)
              }}
              onPinnedOnlyChange={(v) => {
                setPinnedOnly(v)
                setPage(0)
              }}
              onIncludeDeletedChange={(v) => {
                setIncludeDeleted(v)
                setPage(0)
              }}
              onSortChange={(v) => {
                setSort(v)
                setPage(0)
              }}
              onResetFilters={handleResetFilters}
            />

            {productsQuery.isLoading ? (
              <div className="space-y-2.5">
                {Array.from({ length: 5 }).map((_, idx) => (
                  <Skeleton key={idx} className="h-24 w-full rounded-xl" />
                ))}
              </div>
            ) : productsQuery.isError ? (
              <Alert variant="destructive">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
                  <span>
                    {mapAdminProductErrorMessage(
                      productsQuery.error,
                      'Không thể tải danh sách sản phẩm.',
                    )}
                  </span>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => productsQuery.refetch()}
                  >
                    Thử lại
                  </Button>
                </AlertDescription>
              </Alert>
            ) : products.length === 0 ? (
              <Card className="border-dashed border-border">
                <CardContent className="flex flex-col items-center justify-center py-14 text-center">
                  <Package className="mb-3 size-9 text-muted-foreground/60" aria-hidden="true" />
                  <p className="text-sm font-semibold text-foreground">
                    Không tìm thấy sản phẩm phù hợp
                  </p>
                  <p className="mt-1 max-w-md text-xs text-muted-foreground">
                    {hasActiveFilters
                      ? 'Thử thay đổi từ khóa hoặc xóa bộ lọc để xem các sản phẩm khác.'
                      : 'Hệ thống hiện chưa có sản phẩm nào.'}
                  </p>
                  {hasActiveFilters && (
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={handleResetFilters}
                      className="mt-4 cursor-pointer"
                    >
                      Xóa bộ lọc
                    </Button>
                  )}
                </CardContent>
              </Card>
            ) : (
              <div className="space-y-3">
                <div className="overflow-x-auto rounded-xl border border-border/80 bg-card">
                  <table className="w-full min-w-[980px] border-collapse text-left text-sm">
                    <thead className="border-b border-border/80 bg-muted/45 text-xs text-muted-foreground">
                      <tr>
                        <th className="px-4 py-3 font-medium">Sản phẩm</th>
                        <th className="px-3 py-3 font-medium">Danh mục / Cửa hàng</th>
                        <th className="px-3 py-3 font-medium">Giá bán</th>
                        <th className="px-3 py-3 font-medium">Kho / Đã bán</th>
                        <th className="px-3 py-3 font-medium">Trạng thái & Ưu tiên</th>
                        <th className="px-3 py-3 font-medium">Cập nhật</th>
                        <th className="px-4 py-3 text-right font-medium">Thao tác</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-border/70">
                      {products.map((product) => {
                        const isDeleted = Boolean(product.deletedAt)
                        const statusMeta = getProductStatusMeta(product.status)
                        const expired = isProductPriorityExpired(product)

                        return (
                          <tr
                            key={product.id}
                            className={cn(
                              'transition-colors hover:bg-muted/25',
                              isDeleted && 'bg-muted/20',
                            )}
                          >
                            <td className="px-4 py-3">
                              <div className="flex items-center gap-3">
                                <ProductThumbnail
                                  url={product.primaryImageUrl}
                                  name={product.name}
                                  isDeleted={isDeleted}
                                />
                                <div className="min-w-0 max-w-[260px]">
                                  <button
                                    type="button"
                                    onClick={() => setSelectedProductId(product.id)}
                                    className="line-clamp-2 cursor-pointer text-left text-sm font-semibold text-foreground hover:text-primary hover:underline"
                                  >
                                    {product.name}
                                  </button>
                                  <p className="mt-0.5 truncate text-xs text-muted-foreground">
                                    #{product.id}
                                    {product.brand ? ` · ${product.brand}` : ''}
                                    {` · ${product.variantCount} biến thể`}
                                  </p>
                                </div>
                              </div>
                            </td>

                            <td className="px-3 py-3 text-xs">
                              <p className="font-medium text-foreground">{product.categoryName}</p>
                              <p className="mt-0.5 flex items-center gap-1 text-muted-foreground">
                                <Store className="size-3 shrink-0" aria-hidden="true" />
                                <span className="max-w-[160px] truncate">{product.storeName}</span>
                              </p>
                              <p className="mt-0.5 truncate text-[11px] text-muted-foreground">
                                {product.sellerName || `Seller #${product.sellerUserId ?? '?'}`}
                              </p>
                            </td>

                            <td className="px-3 py-3 text-xs font-semibold text-foreground tabular-nums">
                              {formatPriceRange(product.minPrice, product.maxPrice)}
                            </td>

                            <td className="px-3 py-3 text-xs tabular-nums">
                              <p className="text-foreground">
                                Kho: <strong>{formatMetricCount(product.totalStock)}</strong>
                              </p>
                              <p className="mt-0.5 text-muted-foreground">
                                Bán: {formatMetricCount(product.soldCount)}
                              </p>
                            </td>

                            <td className="px-3 py-3">
                              <div className="flex flex-wrap items-center gap-1.5">
                                <span
                                  className={cn(
                                    'inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-semibold',
                                    statusMeta.className,
                                  )}
                                >
                                  {statusMeta.label}
                                </span>
                                {isDeleted && (
                                  <span className="inline-flex items-center rounded-full border border-destructive/30 bg-destructive/10 px-2 py-0.5 text-[11px] font-semibold text-destructive">
                                    DELETED
                                  </span>
                                )}
                                {product.pinned && !isDeleted && (
                                  <span
                                    className={cn(
                                      'inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-medium',
                                      product.priorityActive
                                        ? 'bg-primary/12 text-primary'
                                        : 'bg-muted text-muted-foreground',
                                    )}
                                  >
                                    <Pin className="size-3" aria-hidden="true" />
                                    Ghim
                                  </span>
                                )}
                                {product.priorityLevel > 0 && !isDeleted && (
                                  <span
                                    className={cn(
                                      'inline-flex items-center gap-1 rounded-full px-2 py-0.5 text-[11px] font-medium tabular-nums',
                                      product.priorityActive
                                        ? 'bg-amber-500/12 text-amber-700 dark:text-amber-300'
                                        : 'bg-muted text-muted-foreground',
                                    )}
                                  >
                                    <Sparkles className="size-3" aria-hidden="true" />
                                    {product.priorityLevel}
                                  </span>
                                )}
                                {expired && (
                                  <span className="text-[10px] font-medium text-amber-700 dark:text-amber-300">
                                    Hết hạn
                                  </span>
                                )}
                              </div>
                            </td>

                            <td className="px-3 py-3 text-xs text-muted-foreground whitespace-nowrap">
                              {formatAdminProductDateTime(product.updatedAt || product.createdAt)}
                            </td>

                            <td className="px-4 py-3">
                              <div className="flex items-center justify-end gap-1.5">
                                <Button
                                  type="button"
                                  variant="outline"
                                  size="sm"
                                  onClick={() => setSelectedProductId(product.id)}
                                  className="h-8 cursor-pointer gap-1 px-2 text-xs"
                                  title="Xem chi tiết"
                                >
                                  <Eye className="size-3.5" aria-hidden="true" />
                                </Button>
                                {!isDeleted && (
                                  <>
                                    <Button
                                      type="button"
                                      variant="outline"
                                      size="sm"
                                      onClick={() => {
                                        setPriorityError(null)
                                        setPriorityTarget(product)
                                      }}
                                      disabled={product.status !== 'ACTIVE' && !product.pinned && product.priorityLevel === 0}
                                      className="h-8 cursor-pointer gap-1 px-2 text-xs"
                                      title={
                                        product.status === 'ACTIVE'
                                          ? 'Pin / Ưu tiên'
                                          : 'Chỉ sản phẩm ACTIVE mới được ưu tiên'
                                      }
                                    >
                                      <Pin className="size-3.5" aria-hidden="true" />
                                    </Button>
                                    <Button
                                      type="button"
                                      variant="outline"
                                      size="sm"
                                      onClick={() => {
                                        setDeleteError(null)
                                        setDeleteTarget(product)
                                      }}
                                      className="h-8 cursor-pointer border-destructive/30 px-2 text-xs text-destructive hover:bg-destructive/10 hover:text-destructive"
                                      title="Xóa mềm sản phẩm"
                                    >
                                      <Trash2 className="size-3.5" aria-hidden="true" />
                                    </Button>
                                  </>
                                )}
                              </div>
                            </td>
                          </tr>
                        )
                      })}
                    </tbody>
                  </table>
                </div>

                <AdminProductPagination
                  page={pageData?.number ?? page}
                  totalPages={totalPages}
                  totalElements={totalElements}
                  size={pageData?.size ?? PAGE_SIZE}
                  itemLabel="sản phẩm"
                  isFetching={productsQuery.isFetching}
                  onPageChange={setPage}
                />
              </div>
            )}
          </div>
        ) : (
          <AdminProductModerationLogsSection />
        )}
      </div>

      {/* Dialogs */}
      <AdminProductDetailDialog
        productId={selectedProductId}
        onClose={() => setSelectedProductId(null)}
        onEditStatus={(p) => {
          setStatusError(null)
          setStatusTarget(p)
        }}
        onEditPriority={(p) => {
          setPriorityError(null)
          setPriorityTarget(p)
        }}
        onDelete={(p) => {
          setDeleteError(null)
          setDeleteTarget(p)
        }}
      />

      <AdminProductStatusDialog
        product={statusTarget}
        isSubmitting={updateStatusMutation.isPending}
        errorMessage={statusError}
        onClose={() => {
          setStatusTarget(null)
          setStatusError(null)
        }}
        onSave={handleSaveStatus}
      />

      <AdminProductPinPriorityDialog
        product={priorityTarget}
        isSubmitting={isPrioritySubmitting}
        errorMessage={priorityError}
        onClose={() => {
          setPriorityTarget(null)
          setPriorityError(null)
        }}
        onSave={handleSavePriority}
        onReset={handleResetPriority}
      />

      <AdminProductDeleteDialog
        product={deleteTarget}
        isSubmitting={deleteProductMutation.isPending}
        errorMessage={deleteError}
        onClose={() => {
          setDeleteTarget(null)
          setDeleteError(null)
        }}
        onConfirm={handleConfirmDelete}
      />
    </AppShell>
  )
}
