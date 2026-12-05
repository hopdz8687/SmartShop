import { useCallback, useMemo, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import {
  AlertCircle,
  CheckCircle2,
  Clock,
  FileText,
  Flame,
  Loader2,
  PenSquare,
  RefreshCw,
  ShoppingBag,
  Sparkles,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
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

export function SocialFeedPage() {
  const { isAuthenticated, user } = useAuth()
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

  const handleAuthorFilter = (targetAuthorId) => {
    const next = new URLSearchParams(searchParams)
    next.set('authorUserId', String(targetAuthorId))
    setSearchParams(next)
  }

  const handleClearAuthorFilter = () => {
    const next = new URLSearchParams(searchParams)
    next.delete('authorUserId')
    setSearchParams(next)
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
    <AppShell>
      <div className="mx-auto max-w-6xl">
        <div className="flex flex-col gap-6 lg:flex-row lg:items-start">
          <div className="min-w-0 flex-1 lg:max-w-2xl lg:mx-auto">
            <div className="mb-5 rounded-2xl border border-border bg-card p-4 shadow-xs sm:p-5">
              <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
                <div>
                  <h1 className="text-xl font-bold tracking-tight text-foreground sm:text-2xl">
                    Bảng tin SmartShop
                  </h1>
                  <p className="mt-1 text-sm text-muted-foreground">
                    Khám phá chia sẻ mua sắm, đánh giá thực tế và sản phẩm nổi bật từ cộng đồng.
                  </p>
                </div>

                {isAuthenticated ? (
                  <Button asChild className="shrink-0">
                    <Link to="/feed/create">
                      <PenSquare className="size-4" aria-hidden="true" />
                      Đăng bài viết
                    </Link>
                  </Button>
                ) : (
                  <Button
                    type="button"
                    onClick={() => setGuestPromptAction('đăng bài viết mới')}
                    className="shrink-0 cursor-pointer"
                  >
                    <PenSquare className="size-4" aria-hidden="true" />
                    Đăng bài viết
                  </Button>
                )}
              </div>

              <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-border pt-3.5">
                <div
                  role="tablist"
                  aria-label="Chế độ sắp xếp bảng tin"
                  className="inline-flex rounded-xl bg-muted p-1"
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
                        className={`inline-flex cursor-pointer items-center gap-1.5 rounded-lg px-3.5 py-1.5 text-sm font-semibold transition-all ${
                          isActive
                            ? 'bg-card text-primary shadow-xs'
                            : 'text-muted-foreground hover:text-foreground'
                        }`}
                      >
                        <Icon className="size-4" aria-hidden="true" />
                        {option.label}
                      </button>
                    )
                  })}
                </div>

                {authorUserId && (
                  <Badge variant="secondary" className="gap-1.5 py-1 pr-1.5 pl-2.5">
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
            </div>

            {deleteSuccessMessage && (
              <Alert className="mb-4 border-emerald-200 bg-emerald-50 text-emerald-900">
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
            )}

            {feedQuery.isLoading ? (
              <SocialFeedSkeleton count={3} />
            ) : feedQuery.isError ? (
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
            ) : posts.length === 0 ? (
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
            ) : (
              <div className="space-y-4">
                {posts.map((post) => (
                  <SocialPostCard
                    key={post.id}
                    post={post}
                    currentUserId={user?.id}
                    isAuthenticated={isAuthenticated}
                    isReacting={String(reactingPostId) === String(post.id)}
                    isSharing={String(sharingPostId) === String(post.id)}
                    onAuthorClick={(id) => handleAuthorFilter(id)}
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

          <aside className="hidden w-80 shrink-0 space-y-4 lg:block">
            <Card className="rounded-2xl shadow-xs">
              <CardHeader className="pb-2">
                <CardTitle className="flex items-center gap-2 text-base">
                  <Sparkles className="size-4 text-primary" aria-hidden="true" />
                  Cộng đồng SmartShop
                </CardTitle>
              </CardHeader>
              <CardContent className="space-y-3 text-sm text-muted-foreground">
                <p className="leading-relaxed">
                  Nơi người mua và người bán chia sẻ trải nghiệm sản phẩm thực tế, mẹo mua sắm và đánh giá chân thực.
                </p>
                <div className="flex flex-col gap-2 pt-1">
                  {isAuthenticated && (
                    <Button asChild variant="outline" className="w-full justify-start">
                      <Link to="/feed/me">
                        <FileText className="size-4 text-primary" aria-hidden="true" />
                        Bài viết của tôi
                      </Link>
                    </Button>
                  )}
                  <Button asChild variant="outline" className="w-full justify-start">
                    <Link to="/products">
                      <ShoppingBag className="size-4 text-primary" aria-hidden="true" />
                      Khám phá sản phẩm
                    </Link>
                  </Button>
                </div>
              </CardContent>
            </Card>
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
