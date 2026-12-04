import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { AlertCircle, ArrowLeft, MessageCircle, RefreshCw } from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { SocialFeedSkeleton } from '@/features/social/components/SocialFeedSkeleton'
import { SocialPostCard } from '@/features/social/components/SocialPostCard'
import {
  useShareSocialPostMutation,
  useSocialPostDetailQuery,
  useToggleSocialReactionMutation,
} from '@/features/social/hooks/useSocialFeed'
import { mapSocialErrorMessage } from '@/features/social/utils/socialFormatters'
import { GuestLoginPromptDialog } from '@/features/video/components/GuestLoginPromptDialog'
import { useAuth } from '@/hooks/useAuth'

export function SocialPostDetailPage() {
  const { postId } = useParams()
  const { isAuthenticated, user } = useAuth()
  const [guestPromptAction, setGuestPromptAction] = useState(null)

  const detailQuery = useSocialPostDetailQuery(postId)
  const reactionMutation = useToggleSocialReactionMutation()
  const shareMutation = useShareSocialPostMutation()

  const isNotFound =
    detailQuery.isError &&
    (detailQuery.error?.status === 404 || detailQuery.error?.errorCode === 'POST_NOT_FOUND')

  return (
    <AppShell>
      <div className="mx-auto max-w-2xl">
        <div className="mb-4">
          <Button asChild variant="ghost" size="sm" className="-ml-2 text-muted-foreground">
            <Link to="/feed">
              <ArrowLeft className="size-4" aria-hidden="true" />
              Quay lại bảng tin
            </Link>
          </Button>
        </div>

        {detailQuery.isLoading ? (
          <SocialFeedSkeleton count={1} />
        ) : isNotFound ? (
          <div className="flex flex-col items-center justify-center rounded-2xl border border-border bg-card px-6 py-14 text-center shadow-xs">
            <div className="mb-4 flex size-12 items-center justify-center rounded-2xl bg-muted text-muted-foreground">
              <AlertCircle className="size-6" aria-hidden="true" />
            </div>
            <h1 className="text-lg font-bold text-foreground">
              Không tìm thấy bài viết
            </h1>
            <p className="mt-1.5 max-w-md text-sm text-muted-foreground">
              Bài viết này không tồn tại, đã bị tác giả xóa hoặc đang tạm ẩn bởi quản trị viên.
            </p>
            <Button asChild className="mt-6">
              <Link to="/feed">Quay lại bảng tin</Link>
            </Button>
          </div>
        ) : detailQuery.isError ? (
          <Alert variant="destructive" className="rounded-2xl">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải bài viết</AlertTitle>
            <AlertDescription className="mt-1 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <span>{mapSocialErrorMessage(detailQuery.error)}</span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => detailQuery.refetch()}
                className="w-fit cursor-pointer bg-card"
              >
                <RefreshCw className="size-3.5" aria-hidden="true" />
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : detailQuery.data ? (
          <div className="space-y-4">
            <SocialPostCard
              post={detailQuery.data}
              currentUserId={user?.id}
              isAuthenticated={isAuthenticated}
              expandContentByDefault
              isReacting={reactionMutation.isPending}
              isSharing={shareMutation.isPending}
              onRequireAuth={(actionLabel) => setGuestPromptAction(actionLabel)}
              onReact={(vars) => reactionMutation.mutateAsync(vars)}
              onShare={(vars) => shareMutation.mutateAsync(vars)}
              onCommentClick={() => {
                document.getElementById('social-comments-placeholder')?.scrollIntoView({
                  behavior: 'smooth',
                })
              }}
            />

            <section
              id="social-comments-placeholder"
              aria-label="Khu vực bình luận"
              className="rounded-2xl border border-border bg-card p-5 shadow-xs"
            >
              <div className="flex items-center gap-2 text-sm font-semibold text-foreground">
                <MessageCircle className="size-4 text-primary" aria-hidden="true" />
                <span>Bình luận ({detailQuery.data.commentCount ?? 0})</span>
              </div>
              <p className="mt-2 text-sm text-muted-foreground">
                Khu vực bình luận và phản hồi nhiều cấp đang được hoàn thiện ở giai đoạn tiếp theo.
              </p>
            </section>
          </div>
        ) : null}
      </div>

      <GuestLoginPromptDialog
        open={Boolean(guestPromptAction)}
        actionLabel={guestPromptAction || 'tương tác với bài viết'}
        onClose={() => setGuestPromptAction(null)}
      />
    </AppShell>
  )
}
