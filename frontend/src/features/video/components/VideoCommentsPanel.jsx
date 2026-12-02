import { useEffect, useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import {
  ChevronLeft,
  ChevronRight,
  Loader2,
  LogIn,
  MessageCircle,
  RefreshCw,
  Send,
  Trash2,
  X,
} from 'lucide-react'
import { useLocation, useNavigate } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import {
  useCreateCommentMutation,
  useDeleteCommentMutation,
  useVideoCommentsQuery,
} from '@/features/video/hooks/useVideos'
import {
  formatCompactCount,
  formatRelativeTime,
  getPublisherInitials,
} from '@/features/video/utils/videoFormatters'
import { useAuth } from '@/hooks/useAuth'

const MAX_COMMENT_LENGTH = 1000

function CommentsContent({ videoId, commentCount, onClose, showCloseButton }) {
  const { isAuthenticated, user } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()

  const [page, setPage] = useState(0)
  const [content, setContent] = useState('')
  const [submitError, setSubmitError] = useState(null)
  const [deletingCommentId, setDeletingCommentId] = useState(null)

  const commentsQuery = useVideoCommentsQuery(videoId, { page, size: 20, enabled: Boolean(videoId) })
  const createMutation = useCreateCommentMutation(videoId)
  const deleteMutation = useDeleteCommentMutation(videoId)

  const commentsPage = commentsQuery.data
  const comments = commentsPage?.content ?? []
  const totalPages = commentsPage?.totalPages ?? 0
  const totalElements = commentsPage?.totalElements ?? commentCount ?? 0

  const canComment = isAuthenticated && (user?.roles?.includes('CUSTOMER') || user?.roles?.includes('SELLER'))

  const handleSubmit = async (e) => {
    e.preventDefault()
    const trimmed = content.trim()
    if (!trimmed) {
      setSubmitError('Vui lòng nhập nội dung bình luận.')
      return
    }
    if (trimmed.length > MAX_COMMENT_LENGTH) {
      setSubmitError(`Bình luận tối đa ${MAX_COMMENT_LENGTH} ký tự.`)
      return
    }
    setSubmitError(null)
    try {
      await createMutation.mutateAsync(trimmed)
      setContent('')
    } catch (err) {
      setSubmitError(err?.message || 'Không thể gửi bình luận. Vui lòng thử lại.')
    }
  }

  const handleDelete = async (commentId) => {
    setDeletingCommentId(commentId)
    try {
      await deleteMutation.mutateAsync(commentId)
    } finally {
      setDeletingCommentId(null)
    }
  }

  return (
    <div className="flex h-full flex-col">
      <div className="flex items-center justify-between border-b border-border px-4 py-3.5">
        <div className="flex items-center gap-2">
          <MessageCircle className="size-4 text-primary" aria-hidden="true" />
          <h2 className="text-sm font-bold tracking-tight text-foreground">
            Bình luận{' '}
            <span className="font-semibold text-muted-foreground tabular-nums">
              ({formatCompactCount(totalElements)})
            </span>
          </h2>
        </div>
        {showCloseButton && (
          <Button
            type="button"
            variant="ghost"
            size="icon"
            aria-label="Đóng bình luận"
            onClick={onClose}
            className="size-9 rounded-full"
          >
            <X className="size-4" aria-hidden="true" />
          </Button>
        )}
      </div>

      <div className="flex-1 overflow-y-auto px-4 py-3">
        {commentsQuery.isLoading ? (
          <div className="space-y-4">
            {Array.from({ length: 4 }).map((_, idx) => (
              <div key={idx} className="flex gap-3">
                <Skeleton className="size-8 shrink-0 rounded-full" />
                <div className="flex-1 space-y-1.5">
                  <Skeleton className="h-3.5 w-24" />
                  <Skeleton className="h-4 w-full" />
                </div>
              </div>
            ))}
          </div>
        ) : commentsQuery.isError ? (
          <div className="flex flex-col items-center justify-center py-10 text-center">
            <p className="text-sm text-muted-foreground">
              {commentsQuery.error?.message || 'Không thể tải bình luận.'}
            </p>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => commentsQuery.refetch()}
              className="mt-3 cursor-pointer"
            >
              <RefreshCw className="size-3.5" aria-hidden="true" />
              Thử lại
            </Button>
          </div>
        ) : comments.length === 0 ? (
          <div className="flex flex-col items-center justify-center py-12 text-center">
            <div className="mb-2.5 flex size-10 items-center justify-center rounded-full bg-muted text-muted-foreground">
              <MessageCircle className="size-5" aria-hidden="true" />
            </div>
            <p className="text-sm font-medium text-foreground">Chưa có bình luận nào</p>
            <p className="mt-1 text-xs text-muted-foreground">
              Hãy là người đầu tiên chia sẻ cảm nhận về video này.
            </p>
          </div>
        ) : (
          <ul className="space-y-4">
            {comments.map((comment) => {
              const isOwnComment = user?.id != null && comment.author?.id === user.id
              return (
                <li key={comment.id} className="group flex items-start gap-2.5">
                  {comment.author?.avatarUrl ? (
                    <img
                      src={comment.author.avatarUrl}
                      alt={comment.author.fullName || 'Người dùng'}
                      className="size-8 shrink-0 rounded-full border border-border object-cover"
                    />
                  ) : (
                    <span className="flex size-8 shrink-0 items-center justify-center rounded-full bg-secondary text-xs font-bold text-secondary-foreground">
                      {getPublisherInitials(comment.author?.fullName)}
                    </span>
                  )}

                  <div className="min-w-0 flex-1">
                    <div className="flex items-baseline justify-between gap-2">
                      <span className="truncate text-xs font-semibold text-foreground">
                        {comment.author?.fullName || 'Người dùng SmartShop'}
                      </span>
                      <span className="shrink-0 text-[11px] text-muted-foreground">
                        {formatRelativeTime(comment.createdAt)}
                      </span>
                    </div>
                    <p className="mt-0.5 break-words whitespace-pre-wrap text-sm leading-relaxed text-foreground/90">
                      {comment.content}
                    </p>
                  </div>

                  {isOwnComment && (
                    <Button
                      type="button"
                      variant="ghost"
                      size="icon"
                      aria-label="Xóa bình luận"
                      disabled={deletingCommentId === comment.id}
                      onClick={() => handleDelete(comment.id)}
                      className="size-8 shrink-0 rounded-full text-muted-foreground hover:bg-destructive/10 hover:text-destructive"
                    >
                      {deletingCommentId === comment.id ? (
                        <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                      ) : (
                        <Trash2 className="size-3.5" aria-hidden="true" />
                      )}
                    </Button>
                  )}
                </li>
              )
            })}
          </ul>
        )}

        {totalPages > 1 && (
          <div className="mt-4 flex items-center justify-between border-t border-border/60 pt-3">
            <Button
              type="button"
              variant="outline"
              size="sm"
              disabled={page <= 0}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
              className="cursor-pointer"
            >
              <ChevronLeft className="size-3.5" aria-hidden="true" />
              Trước
            </Button>
            <span className="text-xs font-medium text-muted-foreground tabular-nums">
              Trang {page + 1} / {totalPages}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              disabled={page + 1 >= totalPages}
              onClick={() => setPage((p) => p + 1)}
              className="cursor-pointer"
            >
              Sau
              <ChevronRight className="size-3.5" aria-hidden="true" />
            </Button>
          </div>
        )}
      </div>

      <div className="border-t border-border bg-card p-3">
        {!isAuthenticated ? (
          <div className="flex items-center justify-between gap-3 rounded-xl bg-muted/70 px-3.5 py-2.5">
            <p className="text-xs text-muted-foreground">Đăng nhập để tham gia bình luận</p>
            <Button
              type="button"
              size="sm"
              onClick={() => navigate('/login', { state: { from: location } })}
              className="shrink-0 cursor-pointer"
            >
              <LogIn className="size-3.5" aria-hidden="true" />
              Đăng nhập
            </Button>
          </div>
        ) : !canComment ? (
          <p className="text-center text-xs text-muted-foreground">
            Tài khoản hiện tại không hỗ trợ bình luận.
          </p>
        ) : (
          <form onSubmit={handleSubmit} className="space-y-1.5">
            {submitError && (
              <p role="alert" className="text-xs text-destructive">
                {submitError}
              </p>
            )}
            <div className="flex items-end gap-2">
              <div className="relative flex-1">
                <textarea
                  rows={1}
                  value={content}
                  maxLength={MAX_COMMENT_LENGTH}
                  onChange={(e) => setContent(e.target.value)}
                  placeholder="Viết bình luận..."
                  aria-label="Nội dung bình luận"
                  className="max-h-24 min-h-[40px] w-full resize-none rounded-xl border border-input bg-background px-3 py-2 text-sm text-foreground placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                />
              </div>
              <Button
                type="submit"
                size="icon"
                aria-label="Gửi bình luận"
                disabled={createMutation.isPending || !content.trim()}
                className="size-10 shrink-0 cursor-pointer rounded-xl"
              >
                {createMutation.isPending ? (
                  <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                ) : (
                  <Send className="size-4" aria-hidden="true" />
                )}
              </Button>
            </div>
            <div className="flex justify-end">
              <span className="text-[11px] text-muted-foreground tabular-nums">
                {content.length}/{MAX_COMMENT_LENGTH}
              </span>
            </div>
          </form>
        )}
      </div>
    </div>
  )
}

export function VideoCommentsPanel({
  videoId,
  commentCount = 0,
  mobileOpen = false,
  onCloseMobile,
}) {
  useEffect(() => {
    if (!mobileOpen) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        onCloseMobile?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [mobileOpen, onCloseMobile])

  return (
    <>
      {/* Desktop docked panel */}
      <aside
        aria-label="Bảng bình luận video"
        className="hidden h-[calc(100dvh-9rem)] max-h-[760px] w-[380px] shrink-0 overflow-hidden rounded-2xl border border-border bg-card shadow-lg lg:flex lg:flex-col"
      >
        {videoId ? (
          <CommentsContent
            key={videoId}
            videoId={videoId}
            commentCount={commentCount}
            showCloseButton={false}
          />
        ) : (
          <div className="flex flex-1 items-center justify-center p-6 text-sm text-muted-foreground">
            Chọn một video để xem bình luận
          </div>
        )}
      </aside>

      {/* Mobile / Tablet bottom sheet */}
      <AnimatePresence>
        {mobileOpen && videoId && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.16 }}
            role="dialog"
            aria-modal="true"
            aria-label="Bình luận video"
            className="fixed inset-0 z-50 flex items-end justify-center bg-foreground/65 backdrop-blur-xs lg:hidden"
            onClick={onCloseMobile}
          >
            <motion.div
              initial={{ y: '100%' }}
              animate={{ y: 0 }}
              exit={{ y: '100%' }}
              transition={{ duration: 0.22, ease: 'easeOut' }}
              className="h-[72dvh] w-full max-w-lg overflow-hidden rounded-t-2xl border-t border-border bg-card shadow-2xl"
              onClick={(e) => e.stopPropagation()}
            >
              <div className="mx-auto mt-2 h-1 w-10 rounded-full bg-muted-foreground/30" />
              <div className="h-[calc(72dvh-14px)]">
                <CommentsContent
                  key={videoId}
                  videoId={videoId}
                  commentCount={commentCount}
                  showCloseButton
                  onClose={onCloseMobile}
                />
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </>
  )
}
