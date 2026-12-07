import { useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  ChevronDown,
  ChevronUp,
  CornerDownRight,
  Flag,
  Loader2,
  MoreHorizontal,
  Pencil,
  RefreshCw,
  Trash2,
  X,
} from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { SocialCommentComposer } from '@/features/social/components/SocialCommentComposer'
import { SocialReactionPicker } from '@/features/social/components/SocialReactionPicker'
import {
  flattenCommentPages,
  useCommentRepliesInfiniteQuery,
  useToggleSocialCommentReactionMutation,
  useUpdateSocialCommentMutation,
} from '@/features/social/hooks/useSocialComments'
import {
  SOCIAL_REACTION_META,
  formatRelativeTime,
  getSocialReactionMeta,
  mapSocialErrorMessage,
} from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const MAX_COMMENT_LENGTH = 2000

function getTopCommentReactions(breakdown) {
  if (!breakdown || typeof breakdown !== 'object') return []
  return Object.entries(breakdown)
    .filter(([, count]) => Number(count) > 0)
    .sort((a, b) => Number(b[1]) - Number(a[1]))
    .slice(0, 3)
    .map(([type]) => SOCIAL_REACTION_META[type])
    .filter(Boolean)
}

function CommentMediaGallery({ media = [] }) {
  const [failedIds, setFailedIds] = useState(() => new Set())
  const [lightboxImage, setLightboxImage] = useState(null)

  useEffect(() => {
    if (!lightboxImage) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setLightboxImage(null)
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [lightboxImage])

  if (!Array.isArray(media) || media.length === 0) return null

  const markFailed = (mediaId) => {
    setFailedIds((prev) => {
      const next = new Set(prev)
      next.add(String(mediaId))
      return next
    })
  }

  return (
    <>
      <div className="mt-2 flex flex-wrap gap-2">
        {media.map((item, idx) => {
          const key = String(item.mediaId ?? idx)
          const isFailed = failedIds.has(key) || !item.url

          if (isFailed) {
            return (
              <div
                key={key}
                className="flex h-24 w-40 items-center justify-center rounded-xl border border-border bg-muted/40 px-3 text-center text-xs text-muted-foreground"
              >
                Không thể tải tệp đính kèm
              </div>
            )
          }

          if (item.mediaType === 'VIDEO') {
            return (
              <div
                key={key}
                className="w-fit overflow-hidden rounded-xl border border-border bg-black"
              >
                <video
                  src={item.url}
                  controls
                  playsInline
                  preload="metadata"
                  onError={() => markFailed(key)}
                  className="max-h-40 w-auto max-w-[240px] object-contain"
                />
              </div>
            )
          }

          return (
            <button
              key={key}
              type="button"
              onClick={() => setLightboxImage(item)}
              aria-label="Xem ảnh bình luận kích thước lớn"
              className="group relative block cursor-zoom-in overflow-hidden rounded-xl border border-border bg-muted/30"
            >
              <img
                src={item.url}
                alt="Ảnh đính kèm bình luận"
                loading="lazy"
                onError={() => markFailed(key)}
                className="max-h-40 w-auto max-w-[220px] rounded-xl object-cover transition-opacity group-hover:opacity-90"
              />
            </button>
          )
        })}
      </div>

      {lightboxImage && (
        <div
          role="dialog"
          aria-modal="true"
          aria-label="Xem ảnh bình luận"
          onClick={() => setLightboxImage(null)}
          className="fixed inset-0 z-50 flex items-center justify-center bg-black/85 p-4"
        >
          <button
            type="button"
            onClick={() => setLightboxImage(null)}
            aria-label="Đóng xem ảnh"
            className="absolute top-4 right-4 cursor-pointer rounded-full bg-white/15 p-2 text-white hover:bg-white/25"
          >
            <X className="size-5" aria-hidden="true" />
          </button>
          <img
            src={lightboxImage.url}
            alt="Ảnh bình luận phóng to"
            onClick={(e) => e.stopPropagation()}
            className="max-h-[88dvh] max-w-[94vw] rounded-xl object-contain"
          />
        </div>
      )}
    </>
  )
}

function getInitials(fullName) {
  if (!fullName || typeof fullName !== 'string') return 'U'
  const parts = fullName.trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return 'U'
  if (parts.length === 1) return parts[0].slice(0, 1).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

export function SocialCommentNode({
  comment,
  postId,
  depth = 0,
  isAuthenticated = false,
  currentUserId = null,
  onRequireAuth,
  onCreateReply,
  isCreatingReply = false,
  onRequestDelete,
  onReportComment,
}) {
  const rawReplies = comment?.replies
  const previewReplies = useMemo(
    () => (Array.isArray(rawReplies) ? rawReplies : []),
    [rawReplies],
  )

  const [avatarFailed, setAvatarFailed] = useState(false)
  const [isReplying, setIsReplying] = useState(false)
  const [isEditing, setIsEditing] = useState(false)
  const [editValue, setEditValue] = useState(comment?.content || '')
  const [editError, setEditError] = useState(null)
  const [reactionError, setReactionError] = useState(null)
  const [pickerOpen, setPickerOpen] = useState(false)
  const [isExpanded, setIsExpanded] = useState(() => previewReplies.length > 0)
  const [repliesLoaded, setRepliesLoaded] = useState(false)
  const closeTimerRef = useRef(null)
  const longPressTimerRef = useRef(null)
  const longPressTriggeredRef = useRef(false)
  const reactionContainerRef = useRef(null)

  const updateMutation = useUpdateSocialCommentMutation()
  const reactionMutation = useToggleSocialCommentReactionMutation()
  const repliesQuery = useCommentRepliesInfiniteQuery(comment?.id, {
    size: 10,
    enabled: repliesLoaded,
  })

  useEffect(() => {
    return () => {
      if (closeTimerRef.current) clearTimeout(closeTimerRef.current)
      if (longPressTimerRef.current) clearTimeout(longPressTimerRef.current)
    }
  }, [])

  useEffect(() => {
    if (!pickerOpen) return undefined
    const handleOutside = (event) => {
      if (reactionContainerRef.current && !reactionContainerRef.current.contains(event.target)) {
        setPickerOpen(false)
      }
    }
    document.addEventListener('pointerdown', handleOutside)
    return () => document.removeEventListener('pointerdown', handleOutside)
  }, [pickerOpen])

  const commentMedia = Array.isArray(comment?.media) ? comment.media : []
  const hasAttachedMedia = commentMedia.length > 0
  const myReaction = comment?.myReaction || null
  const activeReactionMeta = getSocialReactionMeta(myReaction)
  const reactionCount = Number(comment?.reactionCount ?? 0)
  const topReactions = getTopCommentReactions(comment?.reactionBreakdown)

  const author = comment?.author
  const authorId = author?.id
  const authorProfileTo = authorId != null && authorId !== '' ? `/users/${authorId}` : null
  const authorName = author?.fullName || 'Người dùng SmartShop'
  const showAvatarImage = Boolean(author?.avatarUrl) && !avatarFailed
  const isOwner =
    currentUserId != null &&
    author?.id != null &&
    String(author.id) === String(currentUserId)
  const canReport = Boolean(isAuthenticated && !isOwner && onReportComment)
  const showMenu = (isOwner && !isEditing) || canReport

  const directReplyCount = Number(comment?.directReplyCount ?? 0)
  const relativeTime = formatRelativeTime(comment?.createdAt)
  const isEdited = Boolean(comment?.editedAt)

  const displayedReplies = useMemo(() => {
    const paginated = flattenCommentPages(repliesQuery.data)
    if (!repliesLoaded || paginated.length === 0) {
      return previewReplies
    }
    const seen = new Set()
    const merged = []
    for (const item of paginated) {
      const key = String(item.id)
      if (!seen.has(key)) {
        seen.add(key)
        merged.push(item)
      }
    }
    return merged
  }, [previewReplies, repliesLoaded, repliesQuery.data])

  const handleReplyClick = () => {
    if (!isAuthenticated) {
      onRequireAuth?.('trả lời bình luận')
      return
    }
    setIsEditing(false)
    setIsReplying((prev) => !prev)
  }

  const handleEditClick = () => {
    setIsReplying(false)
    setEditValue(comment?.content || '')
    setEditError(null)
    setIsEditing(true)
  }

  const handleEditCancel = () => {
    setIsEditing(false)
    setEditValue(comment?.content || '')
    setEditError(null)
  }

  const openPicker = () => {
    if (closeTimerRef.current) {
      clearTimeout(closeTimerRef.current)
      closeTimerRef.current = null
    }
    if (isAuthenticated && !reactionMutation.isPending) {
      setPickerOpen(true)
    }
  }

  const scheduleClosePicker = () => {
    if (closeTimerRef.current) {
      clearTimeout(closeTimerRef.current)
    }
    closeTimerRef.current = setTimeout(() => {
      setPickerOpen(false)
    }, 180)
  }

  const handleTouchStart = () => {
    longPressTriggeredRef.current = false
    if (longPressTimerRef.current) clearTimeout(longPressTimerRef.current)
    if (!isAuthenticated || reactionMutation.isPending) return
    longPressTimerRef.current = setTimeout(() => {
      longPressTriggeredRef.current = true
      setPickerOpen(true)
    }, 380)
  }

  const handleTouchEnd = () => {
    if (longPressTimerRef.current) {
      clearTimeout(longPressTimerRef.current)
      longPressTimerRef.current = null
    }
  }

  const handleSelectReaction = async (reactionType) => {
    setPickerOpen(false)
    if (!isAuthenticated) {
      onRequireAuth?.('thả cảm xúc cho bình luận')
      return
    }
    if (!comment?.id || reactionMutation.isPending) return
    setReactionError(null)
    try {
      await reactionMutation.mutateAsync({
        commentId: comment.id,
        reactionType,
        currentReaction: myReaction,
      })
    } catch (err) {
      setReactionError(
        mapSocialErrorMessage(err, 'Không thể cập nhật cảm xúc. Vui lòng thử lại.'),
      )
    }
  }

  const handlePrimaryReactionClick = () => {
    if (longPressTriggeredRef.current) {
      longPressTriggeredRef.current = false
      return
    }
    if (!isAuthenticated) {
      onRequireAuth?.('thả cảm xúc cho bình luận')
      return
    }
    handleSelectReaction(myReaction || 'LIKE')
  }

  const handleEditSubmit = async (event) => {
    event.preventDefault()
    setEditError(null)

    const trimmed = editValue.trim()
    if (!trimmed && !hasAttachedMedia) {
      setEditError('Nội dung bình luận không được để trống.')
      return
    }
    if (trimmed.length > MAX_COMMENT_LENGTH) {
      setEditError(
        `Nội dung bình luận không được vượt quá ${MAX_COMMENT_LENGTH.toLocaleString('vi-VN')} ký tự.`,
      )
      return
    }
    if (trimmed === (comment?.content || '').trim()) {
      setIsEditing(false)
      return
    }

    try {
      await updateMutation.mutateAsync({
        commentId: comment.id,
        postId,
        parentCommentId: comment.parentCommentId ?? null,
        content: trimmed,
      })
      setIsEditing(false)
    } catch (err) {
      setEditError(
        mapSocialErrorMessage(err, 'Không thể cập nhật bình luận. Vui lòng thử lại.'),
      )
    }
  }

  const handleReplySubmit = async (payload) => {
    const normalized =
      typeof payload === 'string'
        ? { content: payload, mediaIds: [] }
        : payload || { content: '', mediaIds: [] }
    await onCreateReply?.({
      parentCommentId: comment.id,
      content: normalized.content,
      mediaIds: normalized.mediaIds || [],
    })
    setIsReplying(false)
    setIsExpanded(true)
    setRepliesLoaded(true)
  }

  const handleExpandOrLoadMore = () => {
    if (!isExpanded) {
      setIsExpanded(true)
      if (directReplyCount > previewReplies.length || previewReplies.length === 0) {
        setRepliesLoaded(true)
      }
      return
    }

    if (!repliesLoaded) {
      setRepliesLoaded(true)
      return
    }

    if (repliesQuery.hasNextPage && !repliesQuery.isFetchingNextPage) {
      repliesQuery.fetchNextPage()
    }
  }

  const remainingUnloadedCount = Math.max(
    0,
    directReplyCount - displayedReplies.length,
  )
  const canLoadMoreReplies =
    (!repliesLoaded && remainingUnloadedCount > 0) ||
    (repliesLoaded && Boolean(repliesQuery.hasNextPage))

  const containerIndentClass =
    depth === 0
      ? ''
      : depth <= 2
        ? 'ml-4 border-l-2 border-border/70 pl-3 sm:ml-8'
        : 'ml-2 border-l-2 border-border/50 pl-2.5 sm:ml-4'

  return (
    <article
      className={cn('space-y-2', containerIndentClass)}
      aria-label={`Bình luận của ${authorName}`}
    >
      <div className="group flex items-start gap-2.5">
        {authorProfileTo ? (
          <Link
            to={authorProfileTo}
            aria-label={`Xem trang cá nhân của ${authorName}`}
            className={cn(
              'relative mt-0.5 flex shrink-0 items-center justify-center overflow-hidden rounded-full bg-primary/10 text-xs font-semibold text-primary ring-1 ring-border transition-opacity hover:opacity-90 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary',
              depth === 0 ? 'h-8 w-8' : 'h-7 w-7',
            )}
          >
            {showAvatarImage ? (
              <img
                src={author.avatarUrl}
                alt={authorName}
                className="h-full w-full object-cover"
                onError={() => setAvatarFailed(true)}
              />
            ) : (
              <span>{getInitials(authorName)}</span>
            )}
          </Link>
        ) : (
          <div
            className={cn(
              'relative mt-0.5 flex shrink-0 items-center justify-center overflow-hidden rounded-full bg-primary/10 text-xs font-semibold text-primary ring-1 ring-border',
              depth === 0 ? 'h-8 w-8' : 'h-7 w-7',
            )}
          >
            {showAvatarImage ? (
              <img
                src={author.avatarUrl}
                alt={authorName}
                className="h-full w-full object-cover"
                onError={() => setAvatarFailed(true)}
              />
            ) : (
              <span>{getInitials(authorName)}</span>
            )}
          </div>
        )}

        <div className="min-w-0 flex-1">
          {/* Bong bóng + nút ⋯ ngang hàng */}
          <div className="flex items-center gap-1.5">
            <div className="relative max-w-full rounded-2xl bg-muted/60 px-3.5 py-2">
              <div className="flex flex-wrap items-baseline gap-2">
                {authorProfileTo ? (
                  <Link
                    to={authorProfileTo}
                    aria-label={`Xem trang cá nhân của ${authorName}`}
                    className="rounded-sm text-xs font-semibold text-foreground hover:text-primary hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
                  >
                    {authorName}
                  </Link>
                ) : (
                  <span className="text-xs font-semibold text-foreground">
                    {authorName}
                  </span>
                )}
                {relativeTime && (
                  <time
                    dateTime={comment?.createdAt}
                    title={comment?.createdAt || undefined}
                    className="text-[11px] text-muted-foreground"
                  >
                    {relativeTime}
                  </time>
                )}
                {isEdited && (
                  <Badge
                    variant="outline"
                    title={comment?.editedAt || undefined}
                    className="h-4 px-1.5 text-[10px] font-normal text-muted-foreground"
                  >
                    Đã chỉnh sửa
                  </Badge>
                )}
              </div>

              {isEditing ? (
                <form onSubmit={handleEditSubmit} className="mt-2 space-y-2" noValidate>
                  <textarea
                    rows={2}
                    maxLength={MAX_COMMENT_LENGTH}
                    disabled={updateMutation.isPending}
                    value={editValue}
                    onChange={(event) => {
                      setEditValue(event.target.value)
                      if (editError) setEditError(null)
                    }}
                    aria-label="Chỉnh sửa nội dung bình luận"
                    className={cn(
                      'flex min-h-[64px] w-full resize-none rounded-xl border border-input bg-background px-3 py-2 text-sm leading-relaxed text-foreground focus-visible:border-ring focus-visible:ring-2 focus-visible:ring-ring/40 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-60',
                      editError && 'border-destructive focus-visible:ring-destructive/30',
                    )}
                  />
                  {editError && (
                    <p role="alert" className="text-xs text-destructive">
                      {editError}
                    </p>
                  )}
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="text-[11px] text-muted-foreground tabular-nums">
                      {editValue.length}/{MAX_COMMENT_LENGTH}
                    </span>
                    <div className="flex items-center gap-2">
                      <Button
                        type="button"
                        variant="ghost"
                        size="xs"
                        disabled={updateMutation.isPending}
                        onClick={handleEditCancel}
                        className="cursor-pointer"
                      >
                        Hủy
                      </Button>
                      <Button
                        type="submit"
                        size="xs"
                        disabled={updateMutation.isPending || (!editValue.trim() && !hasAttachedMedia)}
                        className="cursor-pointer"
                      >
                        {updateMutation.isPending ? (
                          <>
                            <Loader2 className="size-3 animate-spin" aria-hidden="true" />
                            Đang lưu...
                          </>
                        ) : (
                          'Lưu'
                        )}
                      </Button>
                    </div>
                  </div>
                </form>
              ) : (
                comment?.content && (
                  <p className="mt-0.5 break-words whitespace-pre-wrap text-sm leading-snug text-foreground">
                    {comment.content}
                  </p>
                )
              )}

              <CommentMediaGallery media={commentMedia} />

              {/* Badge tổng cảm xúc nổi gọn góc dưới phải bong bóng */}
              {reactionCount > 0 && (
                <span
                  aria-label={`${reactionCount} cảm xúc`}
                  className="absolute right-2 -bottom-2 inline-flex items-center gap-0.5 rounded-full border border-border bg-card px-1.5 py-0.5 text-[11px] font-medium text-foreground shadow-xs tabular-nums"
                >
                  {topReactions.length > 0 ? (
                    <span aria-hidden="true">{topReactions[0].emoji}</span>
                  ) : (
                    <span aria-hidden="true">👍</span>
                  )}
                  <span>{reactionCount.toLocaleString('vi-VN')}</span>
                </span>
              )}
            </div>

            {/* Menu ⋯ chứa Sửa / Xóa / Báo cáo (gọn gàng, không làm rớt dòng thao tác) */}
            {showMenu && (
              <DropdownMenu>
                <DropdownMenuTrigger asChild>
                  <button
                    type="button"
                    aria-label="Tùy chọn bình luận"
                    className="shrink-0 cursor-pointer rounded-full p-1 text-muted-foreground transition-opacity hover:bg-muted hover:text-foreground md:opacity-0 md:group-hover:opacity-100"
                  >
                    <MoreHorizontal className="h-4 w-4" aria-hidden="true" />
                  </button>
                </DropdownMenuTrigger>
                <DropdownMenuContent align="end">
                  {isOwner && (
                    <DropdownMenuItem onSelect={handleEditClick}>
                      <Pencil aria-hidden="true" />
                      <span>Sửa</span>
                    </DropdownMenuItem>
                  )}
                  {isOwner && (
                    <DropdownMenuItem
                      variant="destructive"
                      onSelect={() => onRequestDelete?.(comment)}
                    >
                      <Trash2 aria-hidden="true" />
                      <span>Xóa</span>
                    </DropdownMenuItem>
                  )}
                  {canReport && (
                    <DropdownMenuItem
                      variant="destructive"
                      onSelect={() => onReportComment(comment)}
                    >
                      <Flag aria-hidden="true" />
                      <span>Báo cáo</span>
                    </DropdownMenuItem>
                  )}
                </DropdownMenuContent>
              </DropdownMenu>
            )}
          </div>

          {/* ĐÚNG 1 DÒNG THAO TÁC DUY NHẤT: Thích · Trả lời */}
          <div className="mt-1.5 flex items-center gap-4 pl-2 text-xs text-muted-foreground">
            <div
              ref={reactionContainerRef}
              className="relative"
              onMouseEnter={openPicker}
              onMouseLeave={scheduleClosePicker}
            >
              <SocialReactionPicker
                open={pickerOpen}
                currentReaction={myReaction}
                disabled={reactionMutation.isPending}
                onSelect={handleSelectReaction}
              />

              <button
                type="button"
                disabled={reactionMutation.isPending}
                onTouchStart={handleTouchStart}
                onTouchEnd={handleTouchEnd}
                onTouchCancel={handleTouchEnd}
                onClick={handlePrimaryReactionClick}
                aria-pressed={Boolean(activeReactionMeta)}
                className={cn(
                  'cursor-pointer font-semibold transition-colors',
                  activeReactionMeta ? 'text-primary' : 'hover:text-primary',
                )}
              >
                {activeReactionMeta ? activeReactionMeta.label : 'Thích'}
              </button>
            </div>

            <button
              type="button"
              onClick={handleReplyClick}
              className="cursor-pointer font-semibold transition-colors hover:text-primary"
            >
              Trả lời
            </button>
          </div>

          {reactionError && (
            <p role="alert" className="px-2 pt-1 text-xs text-destructive">
              {reactionError}
            </p>
          )}

          {isReplying && (
            <div className="pt-2">
              <SocialCommentComposer
                mode="reply"
                isAuthenticated={isAuthenticated}
                isSubmitting={isCreatingReply}
                replyToName={authorName}
                autoFocus
                onRequireAuth={onRequireAuth}
                onSubmit={handleReplySubmit}
                onCancel={() => setIsReplying(false)}
              />
            </div>
          )}

          {isExpanded && displayedReplies.length > 0 && (
            <div className="space-y-2.5 pt-2">
              {displayedReplies.map((reply) => (
                <SocialCommentNode
                  key={reply.id}
                  comment={reply}
                  postId={postId}
                  depth={depth + 1}
                  isAuthenticated={isAuthenticated}
                  currentUserId={currentUserId}
                  onRequireAuth={onRequireAuth}
                  onCreateReply={onCreateReply}
                  isCreatingReply={isCreatingReply}
                  onRequestDelete={onRequestDelete}
                  onReportComment={onReportComment}
                />
              ))}
            </div>
          )}

          {isExpanded && repliesLoaded && repliesQuery.isLoading && (
            <div className="flex items-center gap-2 px-1 py-1 text-xs text-muted-foreground">
              <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
              Đang tải phản hồi...
            </div>
          )}

          {isExpanded && repliesLoaded && repliesQuery.isError && (
            <div className="flex flex-wrap items-center gap-2 px-1 py-1 text-xs text-destructive">
              <span>{mapSocialErrorMessage(repliesQuery.error, 'Không thể tải phản hồi.')}</span>
              <Button
                type="button"
                variant="outline"
                size="xs"
                onClick={() => repliesQuery.refetch()}
                className="cursor-pointer"
              >
                <RefreshCw className="size-3" aria-hidden="true" />
                Thử lại
              </Button>
            </div>
          )}

          {(directReplyCount > 0 || displayedReplies.length > 0) && (
            <div className="flex flex-wrap items-center gap-2 px-1 pt-1">
              {!isExpanded && directReplyCount > 0 && (
                <button
                  type="button"
                  onClick={handleExpandOrLoadMore}
                  className="inline-flex cursor-pointer items-center gap-1 text-xs font-semibold text-primary hover:underline"
                >
                  <CornerDownRight className="h-3.5 w-3.5" aria-hidden="true" />
                  Xem {directReplyCount} phản hồi
                </button>
              )}

              {isExpanded && canLoadMoreReplies && (
                <button
                  type="button"
                  disabled={repliesQuery.isFetchingNextPage}
                  onClick={handleExpandOrLoadMore}
                  className="inline-flex cursor-pointer items-center gap-1 text-xs font-semibold text-primary hover:underline disabled:opacity-60"
                >
                  {repliesQuery.isFetchingNextPage ? (
                    <>
                      <Loader2 className="size-3 animate-spin" aria-hidden="true" />
                      Đang tải thêm...
                    </>
                  ) : (
                    <>
                      <ChevronDown className="size-3.5" aria-hidden="true" />
                      {!repliesLoaded && remainingUnloadedCount > 0
                        ? `Xem thêm ${remainingUnloadedCount} phản hồi`
                        : 'Xem thêm phản hồi'}
                    </>
                  )}
                </button>
              )}

              {isExpanded && displayedReplies.length > 0 && (
                <button
                  type="button"
                  onClick={() => setIsExpanded(false)}
                  className="inline-flex cursor-pointer items-center gap-1 text-xs font-medium text-muted-foreground hover:text-foreground"
                >
                  <ChevronUp className="size-3.5" aria-hidden="true" />
                  Thu gọn phản hồi
                </button>
              )}
            </div>
          )}
        </div>
      </div>
    </article>
  )
}
