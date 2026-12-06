import { useState } from 'react'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  AlertCircle,
  ArrowLeft,
  ArrowRight,
  Calendar,
  ChevronLeft,
  ChevronRight,
  Flame,
  Info,
  Loader2,
  Mail,
  MessageSquare,
  Package,
  Phone,
  Sparkles,
  Star,
  Store,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { catalogApi } from '@/features/catalog/api/catalogApi'
import { ProductCard } from '@/features/catalog/components/ProductCard'
import { formatMetricCount } from '@/features/catalog/utils/catalogFormatters'
import { useOpenConversationMutation } from '@/features/chat/hooks/useChat'
import { ReviewSection } from '@/features/review/components/ReviewSection'
import { usePublicReviewSummary } from '@/features/review/hooks/usePublicReviews'
import {
  formatDateTime,
  StoreStatusBadge,
} from '@/features/store/components/StoreStatusBadge'
import { usePublicStoreQuery } from '@/features/store/hooks/useStore'
import { useAuth } from '@/hooks/useAuth'
import { cn } from '@/lib/utils'

const STORE_TABS = [
  { id: 'home', label: 'Trang chủ' },
  { id: 'products', label: 'Sản phẩm' },
  { id: 'reviews', label: 'Đánh giá' },
  { id: 'info', label: 'Thông tin Shop' },
]

function StoreBanner({ coverUrl, storeName }) {
  const [imgError, setImgError] = useState(false)
  const hasCover = Boolean(coverUrl) && !imgError

  return (
    <div className="relative h-36 w-full overflow-hidden bg-gradient-to-r from-[#060B18] via-slate-900 to-blue-950 sm:h-48 lg:h-56">
      {hasCover ? (
        <img
          src={coverUrl}
          alt={`Ảnh bìa ${storeName}`}
          onError={() => setImgError(true)}
          className="h-full w-full object-cover"
        />
      ) : (
        <>
          <div className="auth-grid-bg absolute inset-0 opacity-60 pointer-events-none" />
          <div
            className="absolute -top-16 -right-12 h-56 w-56 rounded-full bg-blue-600/30 blur-3xl pointer-events-none"
            aria-hidden="true"
          />
        </>
      )}
      <div className="pointer-events-none absolute inset-0 bg-gradient-to-t from-black/55 via-black/15 to-transparent" />
    </div>
  )
}

function StoreAvatar({ url, name }) {
  const [imgError, setImgError] = useState(false)

  if (!url || imgError) {
    return (
      <div className="flex size-20 shrink-0 items-center justify-center rounded-2xl border-4 border-card bg-secondary text-primary shadow-md sm:size-24">
        <Store className="size-9 sm:size-10" aria-hidden="true" />
      </div>
    )
  }

  return (
    <img
      src={url}
      alt={`Logo ${name}`}
      onError={() => setImgError(true)}
      className="size-20 shrink-0 rounded-2xl border-4 border-card bg-white object-cover shadow-md sm:size-24"
    />
  )
}

export function StoreDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const [searchParams, setSearchParams] = useSearchParams()
  const { isAuthenticated, user } = useAuth()

  const rawTab = searchParams.get('tab') || 'home'
  const activeTab = STORE_TABS.some((t) => t.id === rawTab) ? rawTab : 'home'
  const [productsPage, setProductsPage] = useState(0)
  const [chatError, setChatError] = useState(null)

  const isCustomer = (user?.roles || []).includes('CUSTOMER')
  const openConversationMutation = useOpenConversationMutation()

  const storeQuery = usePublicStoreQuery(id)
  const store = storeQuery.data
  const isStoreReady = Boolean(store?.id)

  const reviewSummaryQuery = usePublicReviewSummary({
    targetType: 'STORE',
    targetId: store?.id,
    enabled: isStoreReady,
  })

  const featuredProductsQuery = useQuery({
    queryKey: ['public', 'stores', id, 'featured-products'],
    queryFn: async () => {
      const res = await catalogApi.searchPublicProducts({
        storeId: id,
        sort: 'best_selling',
        page: 0,
        size: 8,
      })
      return res.data
    },
    enabled: isStoreReady,
  })

  const latestProductsQuery = useQuery({
    queryKey: ['public', 'stores', id, 'latest-products'],
    queryFn: async () => {
      const res = await catalogApi.searchPublicProducts({
        storeId: id,
        sort: 'newest',
        page: 0,
        size: 8,
      })
      return res.data
    },
    enabled: isStoreReady,
  })

  const allProductsQuery = useQuery({
    queryKey: ['public', 'stores', id, 'all-products', productsPage],
    queryFn: async () => {
      const res = await catalogApi.searchPublicProducts({
        storeId: id,
        sort: 'newest',
        page: productsPage,
        size: 12,
      })
      return res.data
    },
    enabled: isStoreReady && activeTab === 'products',
  })

  const handleTabChange = (tabId) => {
    setSearchParams(tabId === 'home' ? {} : { tab: tabId }, { replace: true })
  }

  const handleChatWithStore = () => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: location } })
      return
    }
    if (!store?.id || !isCustomer || openConversationMutation.isPending) return
    setChatError(null)
    openConversationMutation.mutate(store.id, {
      onSuccess: (res) => {
        const convId = res?.data?.id
        navigate(convId ? `/messages?conversationId=${convId}` : '/messages', {
          state: { initialConversation: res?.data || null },
        })
      },
      onError: (err) => {
        setChatError(err?.message || 'Không thể mở cuộc trò chuyện với cửa hàng.')
      },
    })
  }

  const reviewSummary = reviewSummaryQuery.data
  const totalReviews = Number(reviewSummary?.totalVisibleReviews ?? 0)
  const averageRating = Number(reviewSummary?.averageRating ?? 0)
  const totalProducts = Number(
    latestProductsQuery.data?.totalElements ??
      featuredProductsQuery.data?.totalElements ??
      0,
  )
  const featuredProducts = featuredProductsQuery.data?.content ?? []
  const latestProducts = latestProductsQuery.data?.content ?? []
  const allProductsPage = allProductsQuery.data
  const allProducts = allProductsPage?.content ?? []
  const allProductsTotalPages = allProductsPage?.totalPages ?? 0

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex items-center justify-between gap-3">
          <Button asChild variant="ghost" size="sm" className="-ml-2">
            <Link to="/products">
              <ArrowLeft className="size-4" aria-hidden="true" />
              Danh sách sản phẩm
            </Link>
          </Button>
        </div>

        {storeQuery.isLoading ? (
          <Card className="overflow-hidden border-border/80">
            <Skeleton className="h-44 w-full" />
            <CardContent className="space-y-4 p-6">
              <div className="flex items-center gap-4">
                <Skeleton className="size-20 rounded-2xl" />
                <div className="flex-1 space-y-2">
                  <Skeleton className="h-6 w-56" />
                  <Skeleton className="h-4 w-40" />
                </div>
              </div>
              <Skeleton className="h-12 w-full" />
            </CardContent>
          </Card>
        ) : storeQuery.isError || !store ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải thông tin cửa hàng</AlertTitle>
            <AlertDescription className="mt-1 flex flex-wrap items-center justify-between gap-2">
              <span>
                {storeQuery.error?.message ||
                  'Cửa hàng không tồn tại hoặc hiện tạm ngừng hoạt động.'}
              </span>
              <Button asChild variant="outline" size="sm" className="bg-card">
                <Link to="/products">Quay lại sản phẩm</Link>
              </Button>
            </AlertDescription>
          </Alert>
        ) : (
          <div className="space-y-6">
            {/* Public Shop Header & Banner */}
            <Card className="overflow-hidden border-border/80 shadow-sm">
              <StoreBanner
                key={store.coverUrl || 'default-banner'}
                coverUrl={store.coverUrl}
                storeName={store.storeName}
              />

              <CardContent className="relative px-4 pb-0 pt-0 sm:px-6">
                <div className="-mt-10 flex flex-col gap-4 pb-5 sm:-mt-12 sm:flex-row sm:items-end sm:justify-between">
                  <div className="flex min-w-0 flex-col gap-3 sm:flex-row sm:items-end sm:gap-4">
                    <StoreAvatar
                      key={store.logoUrl || 'default-logo'}
                      url={store.logoUrl}
                      name={store.storeName}
                    />
                    <div className="min-w-0 space-y-1.5 pt-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <h1 className="truncate text-xl font-bold text-foreground sm:text-2xl">
                          {store.storeName}
                        </h1>
                        <StoreStatusBadge status={store.status} />
                      </div>
                      <p className="text-xs font-mono text-muted-foreground">
                        @{store.slug}
                      </p>
                      {store.description && (
                        <p className="line-clamp-2 max-w-2xl text-sm text-muted-foreground">
                          {store.description}
                        </p>
                      )}
                    </div>
                  </div>

                  {/* Shop Actions */}
                  <div className="flex flex-wrap items-center gap-2 sm:shrink-0">
                    {(!isAuthenticated || isCustomer) && (
                      <Button
                        type="button"
                        size="sm"
                        disabled={openConversationMutation.isPending}
                        onClick={handleChatWithStore}
                        className="cursor-pointer gap-1.5"
                      >
                        {openConversationMutation.isPending ? (
                          <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                        ) : (
                          <MessageSquare className="size-4" aria-hidden="true" />
                        )}
                        Chat với Shop
                      </Button>
                    )}
                  </div>
                </div>

                {/* Store Metrics & Public Contact Strip */}
                <div className="grid grid-cols-2 gap-3 border-t border-border/60 py-4 text-xs sm:grid-cols-4 lg:grid-cols-5">
                  <div className="flex items-center gap-2">
                    <Star
                      className={`size-4 shrink-0 ${
                        totalReviews > 0
                          ? 'fill-amber-400 text-amber-400'
                          : 'text-muted-foreground/50'
                      }`}
                      aria-hidden="true"
                    />
                    <div className="min-w-0">
                      <p className="text-muted-foreground">Đánh giá Shop</p>
                      <p className="truncate font-semibold text-foreground tabular-nums">
                        {totalReviews > 0
                          ? `${averageRating.toFixed(1)}/5 (${formatMetricCount(totalReviews)})`
                          : 'Chưa có đánh giá'}
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center gap-2">
                    <Package className="size-4 shrink-0 text-primary" aria-hidden="true" />
                    <div className="min-w-0">
                      <p className="text-muted-foreground">Sản phẩm</p>
                      <p className="truncate font-semibold text-foreground tabular-nums">
                        {formatMetricCount(totalProducts)}
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center gap-2">
                    <Calendar className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
                    <div className="min-w-0">
                      <p className="text-muted-foreground">Tham gia</p>
                      <p className="truncate font-semibold text-foreground">
                        {formatDateTime(store.createdAt)}
                      </p>
                    </div>
                  </div>

                  {store.contactEmail && (
                    <div className="flex items-center gap-2">
                      <Mail className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
                      <div className="min-w-0">
                        <p className="text-muted-foreground">Email liên hệ</p>
                        <p className="truncate font-medium text-foreground">
                          {store.contactEmail}
                        </p>
                      </div>
                    </div>
                  )}

                  {store.contactPhone && (
                    <div className="flex items-center gap-2">
                      <Phone className="size-4 shrink-0 text-muted-foreground" aria-hidden="true" />
                      <div className="min-w-0">
                        <p className="text-muted-foreground">Số điện thoại</p>
                        <p className="truncate font-medium text-foreground">
                          {store.contactPhone}
                        </p>
                      </div>
                    </div>
                  )}
                </div>

                {chatError && (
                  <Alert variant="destructive" className="mb-4">
                    <AlertCircle className="size-4" aria-hidden="true" />
                    <AlertDescription>{chatError}</AlertDescription>
                  </Alert>
                )}

                {/* Shop Navigation Tabs */}
                <nav
                  aria-label="Điều hướng cửa hàng"
                  className="-mx-4 flex items-center gap-1 overflow-x-auto border-t border-border/60 px-4 sm:-mx-6 sm:px-6"
                >
                  {STORE_TABS.map((tab) => {
                    const isActive = activeTab === tab.id
                    return (
                      <button
                        key={tab.id}
                        type="button"
                        onClick={() => handleTabChange(tab.id)}
                        aria-current={isActive ? 'page' : undefined}
                        className={cn(
                          'relative shrink-0 cursor-pointer border-b-2 px-3.5 py-3 text-sm font-medium transition-colors',
                          isActive
                            ? 'border-primary text-primary'
                            : 'border-transparent text-muted-foreground hover:text-foreground',
                        )}
                      >
                        {tab.label}
                      </button>
                    )
                  })}
                </nav>
              </CardContent>
            </Card>

            {/* Tab 1: Trang chủ Shop */}
            {activeTab === 'home' && (
              <div className="space-y-6">
                {store.description && (
                  <Card className="border-border/80 shadow-xs">
                    <CardContent className="space-y-1.5 p-5">
                      <h2 className="text-sm font-bold text-foreground">
                        Giới thiệu cửa hàng
                      </h2>
                      <p className="whitespace-pre-line text-sm leading-relaxed text-muted-foreground">
                        {store.description}
                      </p>
                    </CardContent>
                  </Card>
                )}

                {/* Sản phẩm nổi bật (soldCount cao) */}
                <section aria-labelledby="featured-products-heading" className="space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <Flame className="size-5 text-amber-500" aria-hidden="true" />
                      <h2
                        id="featured-products-heading"
                        className="text-lg font-bold tracking-tight text-foreground"
                      >
                        Sản phẩm nổi bật
                      </h2>
                    </div>
                    {totalProducts > 0 && (
                      <Button
                        type="button"
                        variant="ghost"
                        size="sm"
                        onClick={() => handleTabChange('products')}
                        className="cursor-pointer text-primary"
                      >
                        Xem tất cả
                        <ArrowRight className="size-4" aria-hidden="true" />
                      </Button>
                    )}
                  </div>

                  {featuredProductsQuery.isLoading ? (
                    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                      {Array.from({ length: 4 }).map((_, idx) => (
                        <Skeleton key={idx} className="h-72 rounded-xl" />
                      ))}
                    </div>
                  ) : featuredProductsQuery.isError ? (
                    <Alert variant="destructive">
                      <AlertCircle className="size-4" aria-hidden="true" />
                      <AlertDescription>
                        {featuredProductsQuery.error?.message ||
                          'Không thể tải sản phẩm nổi bật của cửa hàng.'}
                      </AlertDescription>
                    </Alert>
                  ) : featuredProducts.length === 0 ? (
                    <Card className="border-dashed border-border/80">
                      <CardContent className="flex flex-col items-center justify-center gap-2 py-12 text-center">
                        <Package className="size-8 text-muted-foreground/50" aria-hidden="true" />
                        <p className="text-sm font-medium text-foreground">
                          Cửa hàng chưa có sản phẩm nào đang mở bán
                        </p>
                      </CardContent>
                    </Card>
                  ) : (
                    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                      {featuredProducts.map((product) => (
                        <ProductCard key={product.id} product={product} />
                      ))}
                    </div>
                  )}
                </section>

                {/* Sản phẩm mới nhất */}
                <section aria-labelledby="latest-products-heading" className="space-y-3">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <Sparkles className="size-5 text-primary" aria-hidden="true" />
                      <h2
                        id="latest-products-heading"
                        className="text-lg font-bold tracking-tight text-foreground"
                      >
                        Sản phẩm mới nhất
                      </h2>
                    </div>
                    {totalProducts > latestProducts.length && (
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={() => handleTabChange('products')}
                        className="cursor-pointer"
                      >
                        Xem tất cả ({formatMetricCount(totalProducts)})
                      </Button>
                    )}
                  </div>

                  {latestProductsQuery.isLoading ? (
                    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                      {Array.from({ length: 4 }).map((_, idx) => (
                        <Skeleton key={idx} className="h-72 rounded-xl" />
                      ))}
                    </div>
                  ) : latestProducts.length > 0 ? (
                    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                      {latestProducts.map((product) => (
                        <ProductCard key={product.id} product={product} />
                      ))}
                    </div>
                  ) : null}
                </section>
              </div>
            )}

            {/* Tab 2: Danh sách sản phẩm Shop */}
            {activeTab === 'products' && (
              <section aria-label="Danh sách sản phẩm của cửa hàng" className="space-y-4">
                {allProductsQuery.isLoading ? (
                  <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
                    {Array.from({ length: 8 }).map((_, idx) => (
                      <Skeleton key={idx} className="h-72 rounded-xl" />
                    ))}
                  </div>
                ) : allProductsQuery.isError ? (
                  <Alert variant="destructive">
                    <AlertCircle className="size-4" aria-hidden="true" />
                    <AlertDescription>
                      {allProductsQuery.error?.message ||
                        'Không thể tải danh sách sản phẩm của cửa hàng.'}
                    </AlertDescription>
                  </Alert>
                ) : allProducts.length === 0 ? (
                  <Card className="border-dashed border-border/80">
                    <CardContent className="flex flex-col items-center justify-center gap-2 py-14 text-center">
                      <Package className="size-9 text-muted-foreground/50" aria-hidden="true" />
                      <p className="font-medium text-foreground">
                        Cửa hàng chưa có sản phẩm nào đang mở bán
                      </p>
                      <p className="text-xs text-muted-foreground">
                        Vui lòng quay lại sau hoặc khám phá thêm các cửa hàng khác trên SmartShop.
                      </p>
                    </CardContent>
                  </Card>
                ) : (
                  <>
                    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-4">
                      {allProducts.map((product) => (
                        <ProductCard key={product.id} product={product} />
                      ))}
                    </div>

                    {allProductsTotalPages > 1 && (
                      <div className="flex items-center justify-between border-t border-border/60 pt-4">
                        <span className="text-xs text-muted-foreground tabular-nums">
                          Trang {productsPage + 1} / {allProductsTotalPages}
                        </span>
                        <div className="flex items-center gap-2">
                          <Button
                            type="button"
                            variant="outline"
                            size="sm"
                            disabled={productsPage <= 0}
                            onClick={() => setProductsPage((p) => Math.max(0, p - 1))}
                            className="cursor-pointer"
                          >
                            <ChevronLeft className="size-4" aria-hidden="true" />
                            Trước
                          </Button>
                          <Button
                            type="button"
                            variant="outline"
                            size="sm"
                            disabled={productsPage + 1 >= allProductsTotalPages}
                            onClick={() => setProductsPage((p) => p + 1)}
                            className="cursor-pointer"
                          >
                            Sau
                            <ChevronRight className="size-4" aria-hidden="true" />
                          </Button>
                        </div>
                      </div>
                    )}
                  </>
                )}
              </section>
            )}

            {/* Tab 3: Đánh giá cửa hàng */}
            {activeTab === 'reviews' && (
              <ReviewSection
                targetType="STORE"
                targetId={store.id}
                title="Đánh giá cửa hàng"
              />
            )}

            {/* Tab 4: Thông tin Shop */}
            {activeTab === 'info' && (
              <Card className="border-border/80 shadow-xs">
                <CardContent className="space-y-5 p-6">
                  <div className="flex items-center gap-2 border-b border-border/60 pb-3">
                    <Info className="size-4 text-primary" aria-hidden="true" />
                    <h2 className="text-base font-bold text-foreground">
                      Thông tin cửa hàng
                    </h2>
                  </div>

                  <div className="space-y-1.5">
                    <p className="text-xs font-medium text-muted-foreground">Mô tả</p>
                    <p className="whitespace-pre-line text-sm leading-relaxed text-foreground">
                      {store.description || 'Cửa hàng chưa cập nhật mô tả.'}
                    </p>
                  </div>

                  <div className="grid gap-4 border-t border-border/60 pt-4 sm:grid-cols-2 lg:grid-cols-3">
                    <div>
                      <p className="text-xs text-muted-foreground">Định danh cửa hàng</p>
                      <p className="mt-0.5 font-mono text-sm font-medium text-foreground">
                        @{store.slug}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Ngày tham gia</p>
                      <p className="mt-0.5 text-sm font-medium text-foreground">
                        {formatDateTime(store.createdAt)}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Email liên hệ</p>
                      <p className="mt-0.5 text-sm font-medium text-foreground">
                        {store.contactEmail || 'Chưa cập nhật'}
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-muted-foreground">Số điện thoại liên hệ</p>
                      <p className="mt-0.5 text-sm font-medium text-foreground">
                        {store.contactPhone || 'Chưa cập nhật'}
                      </p>
                    </div>
                  </div>
                </CardContent>
              </Card>
            )}
          </div>
        )}
      </div>
    </AppShell>
  )
}
