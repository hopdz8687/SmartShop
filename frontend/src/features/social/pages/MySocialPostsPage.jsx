import { useEffect, useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { AlertCircle, CheckCircle2, Loader2, PenSquare, RefreshCw, X } from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { SocialDeletePostDialog } from '@/features/social/components/SocialDeletePostDialog'
import { SocialEmptyState } from '@/features/social/components/SocialEmptyState'
import { SocialFeedSkeleton } from '@/features/social/components/SocialFeedSkeleton'
import { SocialPostCard } from '@/features/social/components/SocialPostCard'
import {
  flattenSocialFeedPages,
  useDeleteSocialPostMutation,
  useMySocialPostsInfiniteQuery,
  useShareSocialPostMutation,
  useToggleSocialReactionMutation,
} from '@/features/social/hooks/useSocialFeed'
import { mapSocialErrorMessage } from '@/features/social/utils/socialFormatters'
import { useAuth } from '@/hooks/useAuth'

const STATUS_TABS = [
  { value: 'ALL', label: 'Tất cả' },
  { value: 'PUBLISHED', label: 'Đang hiển thị' },
  { value: 'HIDDEN', label: 'Đã ẩn' },
]

export function MySocialPostsPage() {
  const { isAuthenticated, user } = useAuth()
  const [statusFilter, setStatusFilter] = useState('ALL')
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)
  const [deleteSuccessMessage, setDeleteSuccessMessage] = useState(null)

  const myPostsQuery = useMySocialPostsInfiniteQuery({ size: 20 })
  const reactionMutation = useToggleSocialReactionMutation()
  const shareMutation = useShareSocialPostMutation()
  const deleteMutation = useDeleteSocialPostMutation()

  const allPosts = useMemo(
    () => flattenSocialFeedPages(myPostsQuery.data),
    [myPostsQuery.data],
  )
  const filteredPosts = useMemo(() => {
    if (statusFilter === 'ALL') return allPosts
    return allPosts.filter((p) => p.status === statusFilter)
  }, [allPosts, statusFilter])

  // If filtering by status and current loaded pages have no match while more pages exist, load next page automatically.
  useEffect(() => {
    if (
      statusFilter !== 'ALL' &&
      !myPostsQuery.isLoading &&
      !myPostsQuery.isError &&
      !myPostsQuery.isFetchingNextPage &&
      filteredPosts.length === 0 &&
      myPostsQuery.hasNextPage
    ) {
      myPostsQuery.fetchNextPage()
    }
  }, [
    statusFilter,
    filteredPosts.length,
    myPostsQuery,
  ])

  const reactingPostId = reactionMutation.isPending ? reactionMutation.variables?.postId : null
  const sharingPostId = shareMutation.isPending ? shareMutation.variables?.postId : null

  const handleRequestDeletePost = (post) => {
    if (!post?.id) return
    setDeleteError(null)
    setDeleteTarget(post)
  }

  const handleConfirmDeletePost = async () => {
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
  }
  const isScanningPages =
    statusFilter !== 'ALL' && filteredPosts.length === 0 && myPostsQuery.isFetchingNextPage

  return (
    <AppShell bleedMobile>
      <div className="min-h-[calc(100dvh-56px)] bg-slate-100 pb-6 md:bg-transparent">
        <div className="mx-auto w-full max-w-[680px] space-y-2 md:space-y-4 md:px-4 md:py-5">
          <div className="border-b border-border/80 bg-card px-3.5 py-4 md:rounded-2xl md:border md:p-5 md:shadow-xs">
          <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h1 className="text-xl font-bold tracking-tight text-foreground sm:text-2xl">
                Bài viết của tôi
              </h1>
              <p className="mt-1 text-sm text-muted-foreground">
                Quản lý các bài viết bạn đã đăng và theo dõi trạng thái hiển thị.
              </p>
            </div>
            <Button asChild className="shrink-0">
              <Link to="/feed/create">
                <PenSquare className="size-4" aria-hidden="true" />
                Đăng bài viết
              </Link>
            </Button>
          </div>

          <div
            role="tablist"
            aria-label="Lọc trạng thái bài viết"
            className="mt-4 inline-flex rounded-xl bg-muted p-1"
          >
            {STATUS_TABS.map((tab) => {
              const isActive = statusFilter === tab.value
              return (
                <button
                  key={tab.value}
                  type="button"
                  role="tab"
                  aria-selected={isActive}
                  onClick={() => setStatusFilter(tab.value)}
                  className={`cursor-pointer rounded-lg px-3.5 py-1.5 text-sm font-semibold transition-all ${
                    isActive
                      ? 'bg-card text-primary shadow-xs'
                      : 'text-muted-foreground hover:text-foreground'
                  }`}
                >
                  {tab.label}
                </button>
              )
            })}
          </div>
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

        {myPostsQuery.isLoading || isScanningPages ? (
          <SocialFeedSkeleton count={3} />
        ) : myPostsQuery.isError ? (
          <div className="px-3.5 md:px-0">
            <Alert variant="destructive" className="rounded-2xl">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertTitle>Không thể tải danh sách bài viết</AlertTitle>
              <AlertDescription className="mt-1 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                <span>{mapSocialErrorMessage(myPostsQuery.error)}</span>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => myPostsQuery.refetch()}
                  className="w-fit cursor-pointer bg-card"
                >
                  <RefreshCw className="size-3.5" aria-hidden="true" />
                  Thử lại
                </Button>
              </AlertDescription>
            </Alert>
          </div>
        ) : filteredPosts.length === 0 ? (
          <div className="px-3.5 md:px-0">
            <SocialEmptyState
              title={
                statusFilter === 'ALL'
                  ? 'Bạn chưa đăng bài viết nào'
                  : 'Không có bài viết nào ở trạng thái này'
              }
              description={
                statusFilter === 'ALL'
                  ? 'Hãy chia sẻ sản phẩm yêu thích hoặc đánh giá trải nghiệm của bạn ngay hôm nay.'
                  : 'Chuyển sang tab Tất cả để xem toàn bộ bài viết của bạn.'
              }
              actionLabel={statusFilter === 'ALL' ? 'Đăng bài viết' : 'Xem tất cả'}
              actionTo={statusFilter === 'ALL' ? '/feed/create' : null}
              onAction={statusFilter !== 'ALL' ? () => setStatusFilter('ALL') : null}
            />
          </div>
        ) : (
          <div className="space-y-2 md:space-y-4">
            {filteredPosts.map((post) => (
              <SocialPostCard
                key={post.id}
                post={post}
                currentUserId={user?.id}
                isAuthenticated={isAuthenticated}
                showStatusBadge
                isReacting={String(reactingPostId) === String(post.id)}
                isSharing={String(sharingPostId) === String(post.id)}
                onReact={(vars) => reactionMutation.mutateAsync(vars)}
                onShare={(vars) => shareMutation.mutateAsync(vars)}
                onDeletePost={handleRequestDeletePost}
              />
            ))}

            {myPostsQuery.hasNextPage && (
              <div className="flex justify-center pt-2">
                <Button
                  type="button"
                  variant="outline"
                  disabled={myPostsQuery.isFetchingNextPage}
                  onClick={() => {
                    if (!myPostsQuery.isFetchingNextPage) {
                      myPostsQuery.fetchNextPage()
                    }
                  }}
                  className="min-w-44 cursor-pointer rounded-xl bg-card"
                >
                  {myPostsQuery.isFetchingNextPage ? (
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
      </div>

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
