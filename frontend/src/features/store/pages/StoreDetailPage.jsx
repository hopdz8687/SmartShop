import { useState } from 'react'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import {
  AlertCircle,
  ArrowLeft,
  ArrowRight,
  Calendar,
  CheckCircle2,
  ExternalLink,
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
  User as UserIcon,
  UserCheck,
  UserPlus,
  Users,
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
import { StoreProductsTab } from '@/features/store/components/StoreProductsTab'
import {
  formatDateTime,
  StoreStatusBadge,
} from '@/features/store/components/StoreStatusBadge'
import {
  useFollowStoreMutation,
  useMyStoreQuery,
  usePublicStoreQuery,
  useStoreFollowStatusQuery,
  useStoreFollowerCountQuery,
  useUnfollowStoreMutation,
} from '@/features/store/hooks/useStore'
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
    <div className="relative aspect-[4/1] w-full overflow-hidden bg-gradient-to-r from-[#060B18] via-slate-900 to-blue-950 sm:aspect-auto sm:h-48 lg:h-56">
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

function StoreOwnerAvatar({ url, name }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const trimmed = url?.trim()
  const showImage = Boolean(trimmed) && failedUrl !== trimmed

  if (showImage) {
    return (
      <img
        src={trimmed}
        alt={name || 'Chủ cửa hàng'}
        onError={() => setFailedUrl(trimmed)}
        className="size-7 shrink-0 rounded-full border border-slate-200 bg-white object-cover"
      />
    )
  }

  return (
    <span className="flex size-7 shrink-0 items-center justify-center rounded-full bg-blue-50 text-blue-600">
      <UserIcon className="size-3.5" aria-hidden="true" />
    </span>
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
  const [chatError, setChatError] = useState(null)
  const [followFeedback, setFollowFeedback] = useState(null)

  const roles = user?.roles || []
  const isCustomer = roles.includes('CUSTOMER')
  const isSeller = roles.includes('SELLER')
  const openConversationMutation = useOpenConversationMutation()

  const storeQuery = usePublicStoreQuery(id)
  const store = storeQuery.data
  const isStoreReady = Boolean(store?.id)

  const myStoreQuery = useMyStoreQuery(isAuthenticated && isSeller)
  const isOwnStore = Boolean(
    myStoreQuery.data?.id && store?.id && String(myStoreQuery.data.id) === String(store.id),
  )

  const followerCountQuery = useStoreFollowerCountQuery(store?.id, isStoreReady)
  const followStatusQuery = useStoreFollowStatusQuery(store?.id, {
    userId: user?.id,
    enabled: isStoreReady && isAuthenticated && isCustomer && !isOwnStore,
  })
  const followMutation = useFollowStoreMutation(store?.id, user?.id)
  const unfollowMutation = useUnfollowStoreMutation(store?.id, user?.id)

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

  const handleTabChange = (tabId) => {
    setSearchParams(tabId === 'home' ? {} : { tab: tabId }, { replace: true })
  }

  const handleChatWithStore = () => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: location } })
      return
    }
    if (!store?.id || !isCustomer || isOwnStore || openConversationMutation.isPending) return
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

  const isFollowing = Boolean(followStatusQuery.data?.following)
  const isMutatingFollow = followMutation.isPending || unfollowMutation.isPending

  const handleToggleFollow = async () => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: location } })
      return
    }
    if (!store?.id || !isCustomer || isOwnStore || isMutatingFollow) return
    setFollowFeedback(null)
    try {
      if (isFollowing) {
        await unfollowMutation.mutateAsync()
        setFollowFeedback({
          type: 'success',
          message: `Đã bỏ theo dõi ${store.storeName}.`,
        })
      } else {
        await followMutation.mutateAsync()
        setFollowFeedback({
          type: 'success',
          message: `Đã theo dõi ${store.storeName}.`,
        })
      }
    } catch (err) {
      setFollowFeedback({
        type: 'error',
        message: err?.message || 'Không thể cập nhật trạng thái theo dõi. Vui lòng thử lại.',
      })
    }
  }

  const followerCount = Math.max(
    0,
    Number(
      followStatusQuery.data?.followerCount ??
        followerCountQuery.data?.followerCount ??
        0,
    ),
  )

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
            <Card className="overflow-hidden border-border/80 pt-0 shadow-sm">
              <StoreBanner
                key={store.coverUrl || 'default-banner'}
                coverUrl={store.coverUrl}
                storeName={store.storeName}
              />

              <CardContent className="relative px-4 pb-0 pt-0 sm:px-6">
                <div className="flex flex-col gap-4 pb-5 sm:flex-row sm:items-end sm:justify-between">
                  <div className="flex min-w-0 flex-col gap-3 sm:flex-row sm:items-end sm:gap-4">
                    <div className="-mt-10 sm:-mt-12">
                      <StoreAvatar
                        key={store.logoUrl || 'default-logo'}
                        url={store.logoUrl}
                        name={store.storeName}
                      />
                    </div>
                    <div className="min-w-0 space-y-1 pt-1 sm:pt-3">
                      <div className="flex flex-wrap items-center gap-2">
                        <h1 className="break-words text-xl font-bold text-foreground sm:text-2xl">
                          {store.storeName}
                        </h1>
                        <StoreStatusBadge status={store.status} />
                      </div>
                      <p className="truncate text-xs font-mono text-muted-foreground">
                        @{store.slug}
                      </p>

                      {store.owner?.userId != null && (
                        <div className="mt-2 flex flex-wrap items-center gap-2 pt-0.5">
                          <Link
                            to={`/users/${store.owner.userId}`}
                            aria-label={`Xem trang cá nhân chủ cửa hàng ${store.owner.fullName || ''}`}
                            className="shrink-0 rounded-full transition-opacity hover:opacity-90 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500"
                          >
                            <StoreOwnerAvatar
                              url={store.owner.avatarUrl}
                              name={store.owner.fullName}
                            />
                          </Link>

                          <div className="flex min-w-0 flex-wrap items-center gap-x-1.5 gap-y-0.5 text-xs">
                            <Link
                              to={`/users/${store.owner.userId}`}
                              className="max-w-full truncate rounded-sm font-semibold text-slate-800 hover:text-blue-600 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500"
                            >
                              {store.owner.fullName || 'Người dùng SmartShop'}
                            </Link>
                            {store.owner.username && (
                              <Link
                                to={`/users/${store.owner.userId}`}
                                className="max-w-full truncate rounded-sm text-slate-500 hover:text-blue-600 hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500"
                              >
                                @{store.owner.username}
                              </Link>
                            )}
                            <span className="inline-flex shrink-0 items-center rounded-full bg-slate-100 px-2 py-0.5 text-[10.5px] font-medium text-slate-600">
                              Chủ cửa hàng
                            </span>
                          </div>
                        </div>
                      )}
                    </div>
                  </div>

                  {/* Shop Actions */}
                  <div className="flex flex-wrap items-center gap-2 sm:shrink-0 sm:pt-3">
                    {isOwnStore ? (
                      <Button asChild variant="outline" size="sm" className="cursor-pointer gap-1.5">
                        <Link to="/seller/store">
                          <ExternalLink className="size-4" aria-hidden="true" />
                          Quản lý cửa hàng
                        </Link>
                      </Button>
                    ) : (
                      <>
                        {(!isAuthenticated || isCustomer) && (
                          <Button
                            type="button"
                            size="sm"
                            variant={isFollowing ? 'outline' : 'secondary'}
                            disabled={
                              isMutatingFollow ||
                              (isAuthenticated && isCustomer && followStatusQuery.isLoading)
                            }
                            onClick={handleToggleFollow}
                            aria-pressed={isFollowing}
                            className="cursor-pointer gap-1.5"
                          >
                            {isMutatingFollow ? (
                              <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                            ) : isFollowing ? (
                              <UserCheck className="size-4 text-primary" aria-hidden="true" />
                            ) : (
                              <UserPlus className="size-4" aria-hidden="true" />
                            )}
                            {isFollowing ? 'Đang theo dõi' : 'Theo dõi'}
                          </Button>
                        )}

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
                      </>
                    )}
                  </div>
                </div>

                {/* Store Metrics & Public Contact Strip */}
                <div className="grid grid-cols-2 gap-3 border-t border-border/60 py-4 text-xs sm:grid-cols-3 lg:grid-cols-6">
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
                    <Users className="size-4 shrink-0 text-primary" aria-hidden="true" />
                    <div className="min-w-0">
                      <p className="text-muted-foreground">Người theo dõi</p>
                      <p className="truncate font-semibold text-foreground tabular-nums">
                        {formatMetricCount(followerCount)}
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

                {followFeedback && (
                  <Alert
                    variant={followFeedback.type === 'error' ? 'destructive' : 'default'}
                    className={cn(
                      'mb-4',
                      followFeedback.type === 'success' &&
                        'border-emerald-500/40 bg-emerald-500/10 text-emerald-800 dark:text-emerald-300',
                    )}
                  >
                    {followFeedback.type === 'success' ? (
                      <CheckCircle2 className="size-4" aria-hidden="true" />
                    ) : (
                      <AlertCircle className="size-4" aria-hidden="true" />
                    )}
                    <AlertDescription>{followFeedback.message}</AlertDescription>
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
                    <div className="grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-3 lg:grid-cols-4">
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
                    <div className="grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-3 lg:grid-cols-4">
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
                    <div className="grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-3 lg:grid-cols-4">
                      {Array.from({ length: 4 }).map((_, idx) => (
                        <Skeleton key={idx} className="h-72 rounded-xl" />
                      ))}
                    </div>
                  ) : latestProducts.length > 0 ? (
                    <div className="grid grid-cols-2 gap-3 sm:gap-5 md:grid-cols-3 lg:grid-cols-4">
                      {latestProducts.map((product) => (
                        <ProductCard key={product.id} product={product} />
                      ))}
                    </div>
                  ) : null}
                </section>
              </div>
            )}

            {/* Tab 2: Danh sách sản phẩm Shop */}
            {activeTab === 'products' && <StoreProductsTab storeId={store.id} />}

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
