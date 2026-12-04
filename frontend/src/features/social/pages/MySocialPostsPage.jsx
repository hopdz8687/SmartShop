import { useMemo, useState } from 'react'
import { Link } from 'react-router-dom'
import { AlertCircle, ChevronLeft, ChevronRight, PenSquare, RefreshCw } from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { SocialEmptyState } from '@/features/social/components/SocialEmptyState'
import { SocialFeedSkeleton } from '@/features/social/components/SocialFeedSkeleton'
import { SocialPostCard } from '@/features/social/components/SocialPostCard'
import {
  useMySocialPostsQuery,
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
  const [page, setPage] = useState(0)
  const [statusFilter, setStatusFilter] = useState('ALL')
  const size = 10

  const myPostsQuery = useMySocialPostsQuery({ page, size })
  const reactionMutation = useToggleSocialReactionMutation()
  const shareMutation = useShareSocialPostMutation()

  const pageData = myPostsQuery.data
  const allPosts = useMemo(() => pageData?.content || [], [pageData])
  const filteredPosts = useMemo(() => {
    if (statusFilter === 'ALL') return allPosts
    return allPosts.filter((p) => p.status === statusFilter)
  }, [allPosts, statusFilter])

  const reactingPostId = reactionMutation.isPending ? reactionMutation.variables?.postId : null
  const sharingPostId = shareMutation.isPending ? shareMutation.variables?.postId : null

  return (
    <AppShell>
      <div className="mx-auto max-w-2xl">
        <div className="mb-5 rounded-2xl border border-border bg-card p-4 shadow-xs sm:p-5">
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

        {myPostsQuery.isLoading ? (
          <SocialFeedSkeleton count={3} />
        ) : myPostsQuery.isError ? (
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
        ) : filteredPosts.length === 0 ? (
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
        ) : (
          <div className="space-y-4">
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
              />
            ))}

            {pageData && pageData.totalPages > 1 && (
              <div className="flex items-center justify-between rounded-2xl border border-border bg-card px-4 py-3 shadow-xs">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={pageData.first || myPostsQuery.isFetching}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="cursor-pointer"
                >
                  <ChevronLeft className="size-4" aria-hidden="true" />
                  Trang trước
                </Button>
                <span className="text-xs font-medium text-muted-foreground">
                  Trang {Number(pageData.number ?? 0) + 1} / {pageData.totalPages}
                </span>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={pageData.last || myPostsQuery.isFetching}
                  onClick={() => setPage((p) => p + 1)}
                  className="cursor-pointer"
                >
                  Trang sau
                  <ChevronRight className="size-4" aria-hidden="true" />
                </Button>
              </div>
            )}
          </div>
        )}
      </div>
    </AppShell>
  )
}
