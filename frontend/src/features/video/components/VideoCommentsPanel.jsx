import { useEffect, useRef, useState } from 'react'
import { AnimatePresence, motion } from 'framer-motion'
import {
  ChevronLeft,
  ChevronRight,
  Film,
  ImagePlus,
  Loader2,
  LogIn,
  MessageCircle,
  RefreshCw,
  Send,
  X,
} from 'lucide-react'
import { useLocation, useNavigate } from 'react-router-dom'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import { useMediaUpload } from '@/features/media/hooks/useMediaUpload'
import {
  formatMediaFileSize,
  getDefaultAcceptForPurpose,
} from '@/features/media/utils/mediaValidation'
import { VideoCommentItem } from '@/features/video/components/VideoCommentItem'
import {
  useCreateCommentMutation,
  useDeleteCommentMutation,
  useToggleVideoCommentLikeMutation,
  useVideoCommentsQuery,
} from '@/features/video/hooks/useVideos'
import { formatCompactCount } from '@/features/video/utils/videoFormatters'
import { useAuth } from '@/hooks/useAuth'

const MAX_COMMENT_LENGTH = 1000

function CommentsContent({
  videoId,
  commentCount,
  onClose,
  showCloseButton,
  isMobile = false,
  onPreviewImage,
}) {
  const { isAuthenticated, user } = useAuth()
  const navigate = useNavigate()
  const location = useLocation()

  const [page, setPage] = useState(0)
  const [content, setContent] = useState('')
  const [replyTarget, setReplyTarget] = useState(null)
  const [submitError, setSubmitError] = useState(null)
  const [actionError, setActionError] = useState(null)
  const [localPreviewUrl, setLocalPreviewUrl] = useState(null)
  const [deletingCommentId, setDeletingCommentId] = useState(null)
  const [likingCommentId, setLikingCommentId] = useState(null)
  const fileInputRef = useRef(null)
  const inputRef = useRef(null)
  const previewUrlRef = useRef(null)

  const revokeLocalPreview = () => {
    if (previewUrlRef.current) {
      URL.revokeObjectURL(previewUrlRef.current)
      previewUrlRef.current = null
    }
  }

  useEffect(() => {
    return () => {
      revokeLocalPreview()
    }
  }, [])

  const commentsQuery = useVideoCommentsQuery(videoId, {
    page,
    size: 20,
    replyLimit: 2,
    enabled: Boolean(videoId),
  })
  const createMutation = useCreateCommentMutation(videoId)
  const deleteMutation = useDeleteCommentMutation(videoId)
  const likeMutation = useToggleVideoCommentLikeMutation(videoId)
  const mediaUpload = useMediaUpload({ purpose: 'VIDEO_COMMENT', maxFiles: 1 })

  const activeMediaItem = mediaUpload.items[0] || null
  const uploadedMediaId =
    activeMediaItem?.status === 'success' ? activeMediaItem.result?.mediaId ?? null : null
  const activePreviewUrl =
    activeMediaItem?.result?.url || (activeMediaItem?.file ? localPreviewUrl : null)

  const commentsPage = commentsQuery.data
  const comments = commentsPage?.content ?? []
  const totalPages = commentsPage?.totalPages ?? 0
  const totalElements = commentsPage?.totalElements ?? commentCount ?? 0

  const canComment =
    isAuthenticated && (user?.roles?.includes('CUSTOMER') || user?.roles?.includes('SELLER'))

  const handleSelectReply = (comment) => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: location } })
      return
    }
    setReplyTarget({
      id: comment.id,
      authorName: comment.author?.fullName || 'Người dùng SmartShop',
    })
    setSubmitError(null)
    inputRef.current?.focus()
  }

  const handleFileChange = (event) => {
    const fileList = event.target.files
    if (!fileList || fileList.length === 0) return
    const selectedFile = fileList[0]
    event.target.value = ''
    revokeLocalPreview()
    const objectUrl = URL.createObjectURL(selectedFile)
    previewUrlRef.current = objectUrl
    setLocalPreviewUrl(objectUrl)
    setSubmitError(null)
    mediaUpload.reset()
    mediaUpload.uploadFiles([selectedFile])
  }

  const handleRemoveMedia = (itemId) => {
    mediaUpload.removeItem(itemId)
    revokeLocalPreview()
    setLocalPreviewUrl(null)
    setSubmitError(null)
  }

  const handleToggleLike = async (comment) => {
    if (!isAuthenticated) {
      navigate('/login', { state: { from: location } })
      return
    }
    if (!comment?.id || String(likingCommentId) === String(comment.id)) return
    setActionError(null)
    setLikingCommentId(comment.id)
    try {
      await likeMutation.mutateAsync({
        commentId: comment.id,
        currentlyLiked: Boolean(comment.likedByMe),
      })
    } catch (err) {
      setActionError(err?.message || 'Không thể cập nhật lượt thích bình luận. Vui lòng thử lại.')
    } finally {
      setLikingCommentId(null)
    }
  }

  const handleSubmit = async (e) => {
    e.preventDefault()
    const trimmed = content.trim()
    if (mediaUpload.isUploading) {
      setSubmitError('Vui lòng chờ tệp phương tiện tải lên hoàn tất.')
      return
    }
    if (activeMediaItem?.status === 'error') {
      setSubmitError('Tệp đính kèm tải lên thất bại. Vui lòng thử lại hoặc gỡ tệp trước khi gửi.')
      return
    }
    if (!trimmed && !uploadedMediaId) {
      setSubmitError('Vui lòng nhập nội dung hoặc đính kèm 1 ảnh/video.')
      return
    }
    if (trimmed.length > MAX_COMMENT_LENGTH) {
      setSubmitError(`Bình luận tối đa ${MAX_COMMENT_LENGTH} ký tự.`)
      return
    }
    setSubmitError(null)
    try {
      await createMutation.mutateAsync({
        content: trimmed,
        parentCommentId: replyTarget?.id ?? null,
        mediaId: uploadedMediaId,
      })
      setContent('')
      setReplyTarget(null)
      mediaUpload.reset()
      revokeLocalPreview()
      setLocalPreviewUrl(null)
    } catch (err) {
      setSubmitError(err?.message || 'Không thể gửi bình luận. Vui lòng thử lại.')
    }
  }

  const handleDelete = async (comment) => {
    const commentId = comment?.id
    if (!commentId || String(deletingCommentId) === String(commentId)) return
    const deletedCount =
      comment.parentCommentId == null ? 1 + Number(comment.replyCount ?? 0) : 1
    setActionError(null)
    setDeletingCommentId(commentId)
    try {
      await deleteMutation.mutateAsync({
        commentId,
        parentCommentId: comment.parentCommentId ?? null,
        deletedCount,
      })
    } catch (err) {
      setActionError(err?.message || 'Không thể xóa bình luận. Vui lòng thử lại.')
    } finally {
      setDeletingCommentId(null)
    }
  }

  return (
    <div className="flex h-full min-h-0 flex-col bg-card">
      {/* Thanh kéo trên Mobile Bottom Sheet */}
      {isMobile && (
        <div className="flex shrink-0 justify-center pt-2.5 pb-1">
          <div className="h-1 w-10 rounded-full bg-muted-foreground/30" />
        </div>
      )}

      {/* Header khung bình luận */}
      <div className="flex shrink-0 items-center justify-between border-b border-border/70 px-4 py-3">
        <div className="flex items-center gap-2">
          <MessageCircle className="h-4 w-4 text-primary" aria-hidden="true" />
          <h3 className="text-sm font-semibold text-foreground">
            Bình luận{' '}
            <span className="font-normal text-muted-foreground tabular-nums">
              ({formatCompactCount(totalElements)})
            </span>
          </h3>
        </div>
        {showCloseButton && (
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng bình luận"
            className="cursor-pointer rounded-lg p-1.5 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
          >
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        )}
      </div>

      {/* Danh sách bình luận — CHỈ VÙNG NÀY ĐƯỢC CUỘN */}
      <div className="min-h-0 flex-1 overflow-y-auto px-4 py-3">
        {actionError && (
          <div
            role="alert"
            className="mb-3 flex items-center justify-between gap-2 rounded-lg border border-destructive/30 bg-destructive/10 px-3 py-2 text-xs text-destructive"
          >
            <span>{actionError}</span>
            <button
              type="button"
              onClick={() => setActionError(null)}
              aria-label="Đóng thông báo lỗi"
              className="shrink-0 cursor-pointer rounded-full p-0.5 hover:bg-destructive/15"
            >
              <X className="size-3.5" aria-hidden="true" />
            </button>
          </div>
        )}

        {commentsQuery.isLoading ? (
          <div className="space-y-4">
            {Array.from({ length: 4 }).map((_, idx) => (
              <div key={idx} className="flex gap-3">
                <Skeleton className="h-8 w-8 shrink-0 rounded-full" />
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
          <div className="flex h-full flex-col items-center justify-center py-10 text-center text-muted-foreground">
            <MessageCircle className="mb-2 h-8 w-8 opacity-40" aria-hidden="true" />
            <p className="text-sm">Chưa có bình luận nào. Hãy mở lời trước!</p>
          </div>
        ) : (
          <ul className="space-y-4">
            {comments.map((comment) => (
              <VideoCommentItem
                key={comment.id}
                videoId={videoId}
                comment={comment}
                currentUserId={user?.id ?? null}
                likingCommentId={likingCommentId}
                deletingCommentId={deletingCommentId}
                onToggleLike={handleToggleLike}
                onReply={handleSelectReply}
                onDelete={handleDelete}
                onPreviewImage={onPreviewImage}
              />
            ))}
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

      {/* Khu vực viết bình luận gọn gàng */}
      <div className="shrink-0 border-t border-border/70 bg-card px-3 py-2.5">
        {!isAuthenticated ? (
          <div className="flex items-center justify-between gap-3 rounded-xl bg-muted/70 px-3 py-2">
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
          <div className="space-y-1.5">
            {replyTarget && (
              <div className="flex items-center justify-between rounded-lg bg-blue-50 px-2.5 py-1 text-xs text-blue-700 dark:bg-primary/15 dark:text-primary">
                <span className="truncate">
                  Đang trả lời <strong>{replyTarget.authorName}</strong>
                </span>
                <button
                  type="button"
                  onClick={() => setReplyTarget(null)}
                  aria-label="Hủy trả lời"
                  className="cursor-pointer rounded p-0.5 hover:bg-blue-100 dark:hover:bg-primary/20"
                >
                  <X className="h-3.5 w-3.5" aria-hidden="true" />
                </button>
              </div>
            )}

            {mediaUpload.validationError && (
              <p role="alert" className="text-xs text-destructive">
                {mediaUpload.validationError}
              </p>
            )}

            {activeMediaItem && (
              <div className="flex items-center gap-2 rounded-xl border border-border bg-muted/40 p-1.5">
                {activeMediaItem.mediaType === 'IMAGE' && activePreviewUrl ? (
                  <img
                    src={activePreviewUrl}
                    alt={activeMediaItem.filename}
                    className="size-10 shrink-0 rounded-lg border border-border bg-background object-contain"
                  />
                ) : activeMediaItem.mediaType === 'VIDEO' && activePreviewUrl ? (
                  <video
                    src={activePreviewUrl}
                    muted
                    playsInline
                    preload="metadata"
                    className="size-10 shrink-0 rounded-lg border border-border bg-black object-cover"
                  />
                ) : (
                  <div className="flex size-10 shrink-0 items-center justify-center rounded-lg border border-border bg-background text-primary">
                    <Film className="size-4" aria-hidden="true" />
                  </div>
                )}

                <div className="min-w-0 flex-1">
                  <p className="truncate text-xs font-medium text-foreground">
                    {activeMediaItem.filename}
                  </p>
                  <p className="text-[11px] text-muted-foreground">
                    {formatMediaFileSize(activeMediaItem.sizeBytes)}
                    {activeMediaItem.status === 'uploading' && ` · ${activeMediaItem.progress}%`}
                  </p>
                  {activeMediaItem.status === 'uploading' && (
                    <div className="mt-1 h-1 w-full overflow-hidden rounded-full bg-muted">
                      <div
                        className="h-full bg-primary transition-all"
                        style={{ width: `${activeMediaItem.progress}%` }}
                      />
                    </div>
                  )}
                  {activeMediaItem.status === 'error' && (
                    <div className="mt-0.5 flex items-center gap-2 text-[11px] text-destructive">
                      <span className="truncate">{activeMediaItem.error}</span>
                      <button
                        type="button"
                        onClick={() => mediaUpload.retryItem(activeMediaItem.id)}
                        className="shrink-0 cursor-pointer font-semibold underline"
                      >
                        Thử lại
                      </button>
                    </div>
                  )}
                </div>

                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  aria-label="Gỡ tệp đính kèm"
                  disabled={activeMediaItem.status === 'uploading'}
                  onClick={() => handleRemoveMedia(activeMediaItem.id)}
                  className="size-7 shrink-0 cursor-pointer rounded-full text-muted-foreground hover:text-destructive"
                >
                  <X className="size-3.5" aria-hidden="true" />
                </Button>
              </div>
            )}

            {submitError && (
              <p role="alert" className="text-xs text-destructive">
                {submitError}
              </p>
            )}

            <input
              ref={fileInputRef}
              type="file"
              accept={getDefaultAcceptForPurpose('VIDEO_COMMENT')}
              onChange={handleFileChange}
              className="hidden"
            />

            <form onSubmit={handleSubmit} className="flex items-center gap-2">
              <button
                type="button"
                title="Đính kèm tối đa 1 ảnh hoặc 1 video"
                aria-label="Đính kèm tối đa 1 ảnh hoặc 1 video"
                disabled={mediaUpload.isUploading || createMutation.isPending}
                onClick={() => fileInputRef.current?.click()}
                className="flex h-9 w-9 shrink-0 cursor-pointer items-center justify-center rounded-full border border-border text-muted-foreground transition-colors hover:border-blue-300 hover:bg-blue-50 hover:text-blue-600 disabled:cursor-not-allowed disabled:opacity-50"
              >
                <ImagePlus className="h-4 w-4" aria-hidden="true" />
              </button>

              <div className="relative flex-1">
                <input
                  ref={inputRef}
                  type="text"
                  value={content}
                  maxLength={MAX_COMMENT_LENGTH}
                  onChange={(e) => {
                    setContent(e.target.value)
                    if (submitError) setSubmitError(null)
                  }}
                  placeholder={
                    replyTarget
                      ? `Trả lời ${replyTarget.authorName}...`
                      : 'Viết bình luận...'
                  }
                  aria-label="Nội dung bình luận"
                  className="h-9 w-full rounded-full border border-border bg-muted/40 px-3.5 pr-12 text-sm text-foreground placeholder:text-muted-foreground focus:border-blue-500 focus:bg-background focus:outline-none focus:ring-2 focus:ring-blue-500/15"
                />
                {content.length > 0 && (
                  <span className="pointer-events-none absolute top-1/2 right-3 -translate-y-1/2 text-[10px] text-muted-foreground tabular-nums">
                    {content.length}/{MAX_COMMENT_LENGTH}
                  </span>
                )}
              </div>

              <button
                type="submit"
                disabled={
                  createMutation.isPending ||
                  mediaUpload.isUploading ||
                  (!content.trim() && !uploadedMediaId)
                }
                aria-label="Gửi bình luận"
                className="flex h-9 w-9 shrink-0 cursor-pointer items-center justify-center rounded-full bg-blue-600 text-white transition-colors hover:bg-blue-700 disabled:cursor-not-allowed disabled:bg-blue-300"
              >
                {createMutation.isPending ? (
                  <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
                ) : (
                  <Send className="h-4 w-4" aria-hidden="true" />
                )}
              </button>
            </form>
          </div>
        )}
      </div>
    </div>
  )
}

export function VideoCommentsPanel({
  videoId,
  commentCount = 0,
  desktopOpen = true,
  onCloseDesktop,
  mobileOpen = false,
  onCloseMobile,
}) {
  const [lightboxImageUrl, setLightboxImageUrl] = useState(null)

  useEffect(() => {
    if (!mobileOpen && !lightboxImageUrl) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        if (lightboxImageUrl) {
          setLightboxImageUrl(null)
        } else if (mobileOpen) {
          onCloseMobile?.()
        }
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [mobileOpen, lightboxImageUrl, onCloseMobile])

  return (
    <>
      {/* 3. DESKTOP COMMENT TOGGLE PANEL */}
      <AnimatePresence initial={false}>
        {desktopOpen && (
          <motion.aside
            initial={{ width: 0, opacity: 0 }}
            animate={{ width: 'auto', opacity: 1 }}
            exit={{ width: 0, opacity: 0 }}
            transition={{ duration: 0.2, ease: 'easeOut' }}
            aria-label="Bảng bình luận video"
            className="hidden h-full max-h-[760px] shrink-0 overflow-hidden rounded-2xl border border-border bg-card shadow-xs md:flex md:flex-col"
          >
            <div className="flex h-full w-[320px] flex-col lg:w-[370px] xl:w-[390px]">
              {videoId ? (
                <CommentsContent
                  key={videoId}
                  videoId={videoId}
                  commentCount={commentCount}
                  showCloseButton={Boolean(onCloseDesktop)}
                  onClose={onCloseDesktop}
                  onPreviewImage={setLightboxImageUrl}
                />
              ) : (
                <div className="flex flex-1 items-center justify-center p-6 text-sm text-muted-foreground">
                  Chọn một video để xem bình luận
                </div>
              )}
            </div>
          </motion.aside>
        )}
      </AnimatePresence>

      {/* 4. MOBILE COMMENT BOTTOM SHEET */}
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
            className="fixed inset-0 z-50 flex flex-col justify-end bg-black/50 backdrop-blur-[2px] md:hidden"
            onClick={onCloseMobile}
          >
            <motion.div
              initial={{ y: '100%' }}
              animate={{ y: 0 }}
              exit={{ y: '100%' }}
              transition={{ duration: 0.22, ease: 'easeOut' }}
              className="h-[75dvh] max-h-[75dvh] w-full overflow-hidden rounded-t-2xl bg-card shadow-2xl"
              onClick={(e) => e.stopPropagation()}
            >
              <CommentsContent
                key={videoId}
                videoId={videoId}
                commentCount={commentCount}
                showCloseButton
                isMobile
                onClose={onCloseMobile}
                onPreviewImage={setLightboxImageUrl}
              />
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* 5. LIGHTBOX PHÓNG TO ẢNH BÌNH LUẬN */}
      <AnimatePresence>
        {lightboxImageUrl && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            transition={{ duration: 0.15 }}
            role="dialog"
            aria-modal="true"
            aria-label="Phóng to ảnh bình luận"
            className="fixed inset-0 z-[60] flex items-center justify-center bg-black/85 p-4 backdrop-blur-xs"
            onClick={() => setLightboxImageUrl(null)}
          >
            <button
              type="button"
              onClick={() => setLightboxImageUrl(null)}
              aria-label="Đóng ảnh"
              className="absolute top-4 right-4 cursor-pointer rounded-full bg-white/15 p-2 text-white transition-colors hover:bg-white/25"
            >
              <X className="h-5 w-5" aria-hidden="true" />
            </button>
            <img
              src={lightboxImageUrl}
              alt="Phóng to ảnh bình luận"
              onClick={(e) => e.stopPropagation()}
              className="max-h-[85dvh] max-w-[92vw] rounded-xl object-contain shadow-2xl"
            />
          </motion.div>
        )}
      </AnimatePresence>
    </>
  )
}
