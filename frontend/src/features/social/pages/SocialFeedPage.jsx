import { useCallback, useMemo, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import {
  AlertCircle,
  CheckCircle2,
  Clock,
  FileText,
  Flame,
  Image as ImageIcon,
  Loader2,
  RefreshCw,
  ShoppingBag,
  Sparkles,
  Tag,
  User,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { SocialDeletePostDialog } from '@/features/social/components/SocialDeletePostDialog'
import { SocialEmptyState } from '@/features/social/components/SocialEmptyState'
import { SocialFeedSkeleton } from '@/features/social/components/SocialFeedSkeleton'
import { SocialPostCard } from '@/features/social/components/SocialPostCard'
import { SocialReportDialog } from '@/features/social/components/SocialReportDialog'
import {
  flattenSocialFeedPages,
  useDeleteSocialPostMutation,
  useShareSocialPostMutation,
  useSocialFeedInfiniteQuery,
  useToggleSocialReactionMutation,
} from '@/features/social/hooks/useSocialFeed'
import { mapSocialErrorMessage } from '@/features/social/utils/socialFormatters'
import { GuestLoginPromptDialog } from '@/features/video/components/GuestLoginPromptDialog'
import { useAuth } from '@/hooks/useAuth'

const SORT_OPTIONS = [
  { value: 'RANKED', label: 'Nổi bật', icon: Flame },
  { value: 'LATEST', label: 'Mới nhất', icon: Clock },
]

function getUserInitials(fullName) {
  if (!fullName || typeof fullName !== 'string') return 'U'
  const parts = fullName.trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return 'U'
  if (parts.length === 1) return parts[0].slice(0, 1).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

export function SocialFeedPage() {
  const { isAuthenticated, user } = useAuth()
  const navigate = useNavigate()
  const [searchParams, setSearchParams] = useSearchParams()

  const rawSort = (searchParams.get('sort') || 'RANKED').toUpperCase()
  const sort = rawSort === 'LATEST' ? 'LATEST' : 'RANKED'
  const authorUserIdParam = searchParams.get('authorUserId')
  const authorUserId =
    authorUserIdParam && /^\d+$/.test(authorUserIdParam) ? Number(authorUserIdParam) : null

  const [guestPromptAction, setGuestPromptAction] = useState(null)
  const [reportTarget, setReportTarget] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)
  const [deleteSuccessMessage, setDeleteSuccessMessage] = useState(null)

  const feedQuery = useSocialFeedInfiniteQuery({
    sort,
    size: 10,
    authorUserId,
  })
  const reactionMutation = useToggleSocialReactionMutation()
  const shareMutation = useShareSocialPostMutation()
  const deleteMutation = useDeleteSocialPostMutation()

  const posts = useMemo(() => flattenSocialFeedPages(feedQuery.data), [feedQuery.data])

  const filteredAuthorName = useMemo(() => {
    if (!authorUserId || posts.length === 0) return null
    return posts[0]?.author?.fullName || null
  }, [authorUserId, posts])

  const handleSortChange = (nextSort) => {
    if (nextSort === sort) return
    const next = new URLSearchParams(searchParams)
    next.set('sort', nextSort)
    setSearchParams(next, { replace: true })
  }

  const handleClearAuthorFilter = () => {
    const next = new URLSearchParams(searchParams)
    next.delete('authorUserId')
    setSearchParams(next)
  }

  const handleCreatePostClick = () => {
    if (!isAuthenticated) {
      setGuestPromptAction('đăng bài viết mới')
      return
    }
    navigate('/feed/create')
  }

  const handleMyPostsClick = () => {
    if (!isAuthenticated) {
      setGuestPromptAction('xem bài viết của bạn')
      return
    }
    navigate('/feed/me')
  }

  const handleReact = (vars) => reactionMutation.mutateAsync(vars)
  const handleShare = (vars) => shareMutation.mutateAsync(vars)

  const handleReportPost = useCallback((post) => {
    if (!post?.id) return
    setReportTarget({
      targetType: 'POST',
      targetId: post.id,
      authorName: post.author?.fullName || 'Người dùng SmartShop',
      contentPreview: post.content || '',
    })
  }, [])

  const handleRequestDeletePost = useCallback((post) => {
    if (!post?.id) return
    setDeleteError(null)
    setDeleteTarget(post)
  }, [])

  const handleConfirmDeletePost = useCallback(async () => {
    if (!deleteTarget?.id) return
    setDeleteError(null)
    try {
      await deleteMutation.mutateAsync(deleteTarget.id)
      setDeleteTarget(null)
      setDeleteSuccessMessage('Đã xóa bài viết thành công.')
    } catch (err) {
      setDeleteError(
        mapSocialErrorMessage(err, 'Không thể xóa bài viết. Vui lòng thử lại.'),
      )
    }
  }, [deleteMutation, deleteTarget])

  const reactingPostId = reactionMutation.isPending ? reactionMutation.variables?.postId : null
  const sharingPostId = shareMutation.isPending ? shareMutation.variables?.postId : null

  return (
    <AppShell bleedMobile>
      <div className="min-h-[calc(100dvh-56px)] bg-slate-100 pb-6 md:bg-transparent">
        <div className="mx-auto max-w-[980px] md:px-4 md:py-5 lg:grid lg:grid-cols-[minmax(0,1fr)_280px] lg:items-start lg:gap-5">
          {/* CỘT CHÍNH (FEED) */}
          <div className="min-w-0 space-y-2 md:space-y-4">
            {/* 1. QUICK COMPOSER */}
            <section
              aria-label="Tạo bài viết nhanh"
              className="border-b border-border/80 bg-card px-3.5 py-3 md:rounded-2xl md:border md:p-4 md:shadow-xs"
            >
              <div className="flex items-center gap-2.5">
                {user?.avatarUrl ? (
                  <img
                    src={user.avatarUrl}
                    alt={user.fullName || 'Tài khoản'}
                    className="h-9 w-9 shrink-0 rounded-full border border-border bg-muted object-cover"
                  />
                ) : (
                  <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-primary/10 text-xs font-bold text-primary">
                    {getUserInitials(user?.fullName)}
                  </span>
                )}
                <button
                  type="button"
                  onClick={handleCreatePostClick}
                  className="flex-1 cursor-pointer rounded-full bg-muted/70 px-4 py-2 text-left text-sm text-muted-foreground transition-colors hover:bg-muted"
                >
                  Chia sẻ đánh giá hoặc sản phẩm hay...
                </button>
              </div>

              <div className="mt-3 flex items-center justify-between border-t border-border/60 pt-2.5">
                <div className="flex items-center gap-1 sm:gap-2">
                  <button
                    type="button"
                    onClick={handleCreatePostClick}
                    className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
                  >
                    <ImageIcon className="h-4 w-4 text-emerald-600" aria-hidden="true" />
                    Ảnh
                  </button>
                  <button
                    type="button"
                    onClick={handleCreatePostClick}
                    className="inline-flex cursor-pointer items-center gap-1.5 rounded-lg px-2.5 py-1.5 text-xs font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
                  >
                    <Tag className="h-4 w-4 text-primary" aria-hidden="true" />
                    Gắn sản phẩm
                  </button>
                </div>

                <button
                  type="button"
                  onClick={handleCreatePostClick}
                  className="cursor-pointer rounded-xl bg-primary px-4 py-1.5 text-xs font-semibold text-primary-foreground transition-colors hover:bg-[var(--primary-hover)]"
                >
                  Đăng bài
                </button>
              </div>
            </section>

            {/* 2. THANH TAB LỌC PILL GỌN (cuộn ngang 1 dòng) */}
            <div className="flex items-center justify-between gap-2 overflow-x-auto border-y border-border/80 bg-card px-3.5 py-2.5 [scrollbar-width:none] md:border-0 md:bg-transparent md:px-0 md:py-0 [&::-webkit-scrollbar]:hidden">
              <div
                role="tablist"
                aria-label="Chế độ sắp xếp bảng tin"
                className="flex items-center gap-2"
              >
                {SORT_OPTIONS.map((option) => {
                  const Icon = option.icon
                  const isActive = sort === option.value
                  return (
                    <button
                      key={option.value}
                      type="button"
                      role="tab"
                      aria-selected={isActive}
                      onClick={() => handleSortChange(option.value)}
                      className={`inline-flex shrink-0 cursor-pointer items-center gap-1.5 rounded-full px-3.5 py-1.5 text-xs font-semibold transition-all ${
                        isActive
                          ? 'bg-primary text-primary-foreground shadow-xs'
                          : 'border border-border bg-card text-muted-foreground hover:bg-muted hover:text-foreground'
                      }`}
                    >
                      <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                      {option.label}
                    </button>
                  )
                })}

                <button
                  type="button"
                  onClick={handleMyPostsClick}
                  className="inline-flex shrink-0 cursor-pointer items-center gap-1.5 rounded-full border border-border bg-card px-3.5 py-1.5 text-xs font-semibold text-muted-foreground transition-all hover:bg-muted hover:text-foreground"
                >
                  <User className="h-3.5 w-3.5" aria-hidden="true" />
                  Bài viết của tôi
                </button>
              </div>

              {authorUserId && (
                <Badge variant="secondary" className="shrink-0 gap-1.5 py-1 pr-1.5 pl-2.5">
                  <span>
                    Đang lọc: {filteredAuthorName || `Tác giả #${authorUserId}`}
                  </span>
                  <button
                    type="button"
                    onClick={handleClearAuthorFilter}
                    aria-label="Xóa bộ lọc tác giả"
                    className="cursor-pointer rounded-full p-0.5 hover:bg-background"
                  >
                    <X className="size-3.5" aria-hidden="true" />
                  </button>
                </Badge>
              )}
            </div>

            {deleteSuccessMessage && (
              <div className="px-3.5 md:px-0">
                <Alert className="border-emerald-200 bg-emerald-50 text-emerald-900">
                  <CheckCircle2 className="size-4 text-emerald-600" aria-hidden="true" />
                  <AlertDescription className="flex items-center justify-between gap-2">
                    <span>{deleteSuccessMessage}</span>
                    <button
                      type="button"
                      onClick={() => setDeleteSuccessMessage(null)}
                      aria-label="Đóng thông báo"
                      className="cursor-pointer rounded-full p-0.5 text-emerald-700 hover:bg-emerald-100"
                    >
                      <X className="size-3.5" aria-hidden="true" />
                    </button>
                  </AlertDescription>
                </Alert>
              </div>
            )}

            {/* 3. DANH SÁCH BÀI VIẾT */}
            {feedQuery.isLoading ? (
              <SocialFeedSkeleton count={3} />
            ) : feedQuery.isError ? (
              <div className="px-3.5 md:px-0">
                <Alert variant="destructive" className="rounded-2xl">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertTitle>Không thể tải bảng tin</AlertTitle>
                  <AlertDescription className="mt-1 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                    <span>{mapSocialErrorMessage(feedQuery.error)}</span>
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={() => feedQuery.refetch()}
                      className="w-fit cursor-pointer bg-card"
                    >
                      <RefreshCw className="size-3.5" aria-hidden="true" />
                      Thử lại
                    </Button>
                  </AlertDescription>
                </Alert>
              </div>
            ) : posts.length === 0 ? (
              <div className="px-3.5 md:px-0">
                <SocialEmptyState
                  title={authorUserId ? 'Tác giả chưa có bài viết công khai' : 'Chưa có bài viết nào'}
                  description={
                    authorUserId
                      ? 'Người dùng này chưa có bài viết công khai nào phù hợp với bộ lọc hiện tại.'
                      : 'Hãy trở thành người đầu tiên chia sẻ trải nghiệm mua sắm trên SmartShop.'
                  }
                  actionLabel={authorUserId ? 'Xem tất cả bài viết' : isAuthenticated ? 'Đăng bài viết' : null}
                  actionTo={!authorUserId && isAuthenticated ? '/feed/create' : null}
                  onAction={authorUserId ? handleClearAuthorFilter : null}
                />
              </div>
            ) : (
              <div className="space-y-2 md:space-y-4">
                {posts.map((post) => (
                  <SocialPostCard
                    key={post.id}
                    post={post}
                    currentUserId={user?.id}
                    isAuthenticated={isAuthenticated}
                    isReacting={String(reactingPostId) === String(post.id)}
                    isSharing={String(sharingPostId) === String(post.id)}
                    onRequireAuth={(actionLabel) => setGuestPromptAction(actionLabel)}
                    onReact={handleReact}
                    onShare={handleShare}
                    onReportPost={handleReportPost}
                    onDeletePost={handleRequestDeletePost}
                  />
                ))}

                {feedQuery.hasNextPage && (
                  <div className="flex justify-center pt-2">
                    <Button
                      type="button"
                      variant="outline"
                      disabled={feedQuery.isFetchingNextPage}
                      onClick={() => {
                        if (!feedQuery.isFetchingNextPage) {
                          feedQuery.fetchNextPage()
                        }
                      }}
                      className="min-w-44 cursor-pointer rounded-xl bg-card"
                    >
                      {feedQuery.isFetchingNextPage ? (
                        <>
                          <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                          Đang tải thêm...
                        </>
                      ) : (
                        'Xem thêm bài viết'
                      )}
                    </Button>
                  </div>
                )}
              </div>
            )}
          </div>

          {/* CỘT PHẢI STICKY TRÊN DESKTOP */}
          <aside className="sticky top-20 hidden space-y-4 lg:block">
            <div className="rounded-2xl border border-border bg-card p-4 shadow-xs">
              <div className="flex items-center gap-2">
                <Sparkles className="h-4 w-4 text-primary" aria-hidden="true" />
                <h2 className="text-sm font-bold text-foreground">
                  Cộng đồng SmartShop
                </h2>
              </div>
              <p className="mt-2 text-xs leading-relaxed text-muted-foreground">
                Nơi người mua và người bán chia sẻ trải nghiệm sản phẩm thực tế, mẹo mua sắm và đánh giá chân thực.
              </p>

              <div className="mt-4 space-y-2">
                <button
                  type="button"
                  onClick={handleMyPostsClick}
                  className="flex w-full cursor-pointer items-center gap-2 rounded-xl border border-border bg-muted/40 px-3 py-2 text-xs font-medium text-foreground/85 transition-colors hover:border-primary/40 hover:bg-secondary/50 hover:text-primary"
                >
                  <FileText className="h-4 w-4 text-primary" aria-hidden="true" />
                  Bài viết của tôi
                </button>
                <Link
                  to="/products"
                  className="flex w-full items-center gap-2 rounded-xl border border-border bg-muted/40 px-3 py-2 text-xs font-medium text-foreground/85 transition-colors hover:border-primary/40 hover:bg-secondary/50 hover:text-primary"
                >
                  <ShoppingBag className="h-4 w-4 text-primary" aria-hidden="true" />
                  Khám phá sản phẩm
                </Link>
              </div>
            </div>
          </aside>
        </div>
      </div>

      <GuestLoginPromptDialog
        open={Boolean(guestPromptAction)}
        actionLabel={guestPromptAction || 'tương tác với bài viết'}
        onClose={() => setGuestPromptAction(null)}
      />

      <SocialReportDialog
        open={Boolean(reportTarget)}
        target={reportTarget}
        onClose={() => setReportTarget(null)}
      />

      <SocialDeletePostDialog
        open={Boolean(deleteTarget)}
        isDeleting={deleteMutation.isPending}
        errorMessage={deleteError}
        onConfirm={handleConfirmDeletePost}
        onClose={() => {
          if (!deleteMutation.isPending) {
            setDeleteTarget(null)
            setDeleteError(null)
          }
        }}
      />
    </AppShell>
  )
}
