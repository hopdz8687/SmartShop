import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { Check, MessageCircle, Share2, ThumbsUp } from 'lucide-react'
import { SocialReactionPicker } from '@/features/social/components/SocialReactionPicker'
import {
  formatSocialCount,
  getSocialReactionMeta,
  mapSocialErrorMessage,
  SOCIAL_REACTION_META,
} from '@/features/social/utils/socialFormatters'

export function SocialReactionBar({
  post,
  isAuthenticated,
  isReacting = false,
  isSharing = false,
  onRequireAuth,
  onReact,
  onShare,
  commentLinkTo,
  onCommentClick,
}) {
  const [pickerOpen, setPickerOpen] = useState(false)
  const [shareFeedback, setShareFeedback] = useState(null)
  const [actionError, setActionError] = useState(null)
  const closeTimerRef = useRef(null)
  const feedbackTimerRef = useRef(null)
  const longPressTimerRef = useRef(null)
  const longPressTriggeredRef = useRef(false)
  const reactionContainerRef = useRef(null)

  useEffect(() => {
    return () => {
      if (closeTimerRef.current) clearTimeout(closeTimerRef.current)
      if (feedbackTimerRef.current) clearTimeout(feedbackTimerRef.current)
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

  const myReactionMeta = getSocialReactionMeta(post.myReaction)

  const breakdownEntries = Object.entries(post.reactionBreakdown || {})
    .filter(([, count]) => Number(count) > 0)
    .sort((a, b) => Number(b[1]) - Number(a[1]))

  const handleOpenPicker = () => {
    if (closeTimerRef.current) clearTimeout(closeTimerRef.current)
    setPickerOpen(true)
  }

  const handleScheduleClosePicker = () => {
    if (closeTimerRef.current) clearTimeout(closeTimerRef.current)
    closeTimerRef.current = setTimeout(() => {
      setPickerOpen(false)
    }, 180)
  }

  const handleTouchStart = () => {
    longPressTriggeredRef.current = false
    if (longPressTimerRef.current) clearTimeout(longPressTimerRef.current)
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

  const handleTriggerReaction = async (reactionType) => {
    setActionError(null)
    if (!isAuthenticated) {
      setPickerOpen(false)
      onRequireAuth?.('bày tỏ cảm xúc với bài viết')
      return
    }
    if (isReacting) return
    setPickerOpen(false)
    try {
      await onReact?.({
        postId: post.id,
        reactionType,
        currentReaction: post.myReaction || null,
      })
    } catch (error) {
      setActionError(mapSocialErrorMessage(error))
    }
  }

  const handlePrimaryReactionClick = () => {
    if (longPressTriggeredRef.current) {
      longPressTriggeredRef.current = false
      return
    }
    if (post.myReaction) {
      handleTriggerReaction(post.myReaction)
    } else {
      handleTriggerReaction('LIKE')
    }
  }

  const handleShareClick = async () => {
    setActionError(null)
    setShareFeedback(null)
    if (!isAuthenticated) {
      onRequireAuth?.('chia sẻ bài viết')
      return
    }
    if (isSharing) return
    try {
      const response = await onShare?.({ postId: post.id })
      const sharePath = response?.data?.sharePath
      if (!sharePath) {
        setActionError('Không nhận được đường dẫn chia sẻ từ máy chủ.')
        return
      }
      const fullUrl = `${window.location.origin}${sharePath}`
      if (!navigator?.clipboard?.writeText) {
        setActionError(`Trình duyệt không hỗ trợ tự động sao chép. Liên kết bài viết: ${fullUrl}`)
        return
      }
      try {
        await navigator.clipboard.writeText(fullUrl)
        setShareFeedback('Đã sao chép liên kết')
        if (feedbackTimerRef.current) clearTimeout(feedbackTimerRef.current)
        feedbackTimerRef.current = setTimeout(() => setShareFeedback(null), 2500)
      } catch {
        setActionError(`Không thể sao chép vào bộ nhớ tạm. Liên kết bài viết: ${fullUrl}`)
      }
    } catch (error) {
      setActionError(mapSocialErrorMessage(error))
    }
  }

  return (
    <div className="mt-3">
      {(Number(post.reactionCount) > 0 ||
        Number(post.commentCount) > 0 ||
        Number(post.shareCount) > 0) && (
        <div className="mb-2 flex items-center justify-between gap-2 px-3.5 text-xs text-muted-foreground md:px-4">
          <div className="flex items-center gap-1.5">
            {breakdownEntries.length > 0 && (
              <span className="flex -space-x-1">
                {breakdownEntries.slice(0, 3).map(([type]) => (
                  <span
                    key={type}
                    title={SOCIAL_REACTION_META[type]?.label || type}
                    className="flex h-4.5 w-4.5 items-center justify-center rounded-full bg-card text-xs ring-1 ring-card"
                  >
                    {SOCIAL_REACTION_META[type]?.emoji || '👍'}
                  </span>
                ))}
              </span>
            )}
            {Number(post.reactionCount) > 0 && (
              <span className="font-medium text-foreground/85 tabular-nums">
                {formatSocialCount(post.reactionCount)} cảm xúc
              </span>
            )}
          </div>

          <div className="flex items-center gap-3">
            {Number(post.commentCount) > 0 && (
              <span className="tabular-nums">{formatSocialCount(post.commentCount)} bình luận</span>
            )}
            {Number(post.shareCount) > 0 && (
              <span className="tabular-nums">{formatSocialCount(post.shareCount)} lượt chia sẻ</span>
            )}
          </div>
        </div>
      )}

      <div className="grid grid-cols-3 gap-1 border-t border-border/60 px-2 py-1.5 md:px-3">
        {/* Cột 1: Thích / Cảm xúc (hover Desktop / nhấn giữ Mobile) */}
        <div
          ref={reactionContainerRef}
          className="relative"
          onMouseEnter={handleOpenPicker}
          onMouseLeave={handleScheduleClosePicker}
        >
          <SocialReactionPicker
            open={pickerOpen}
            currentReaction={post.myReaction}
            disabled={isReacting}
            onSelect={handleTriggerReaction}
          />
          <button
            type="button"
            disabled={isReacting}
            onTouchStart={handleTouchStart}
            onTouchEnd={handleTouchEnd}
            onTouchCancel={handleTouchEnd}
            onClick={handlePrimaryReactionClick}
            className={`flex w-full cursor-pointer items-center justify-center gap-1.5 rounded-xl py-2 text-xs font-medium transition-colors sm:text-sm ${
              myReactionMeta
                ? 'bg-primary/10 text-primary'
                : 'text-muted-foreground hover:bg-muted hover:text-foreground'
            }`}
          >
            {myReactionMeta ? (
              <span className="text-base leading-none" aria-hidden="true">
                {myReactionMeta.emoji}
              </span>
            ) : (
              <ThumbsUp className="h-4 w-4 shrink-0" aria-hidden="true" />
            )}
            <span className="truncate">{myReactionMeta ? myReactionMeta.label : 'Thích'}</span>
          </button>
        </div>

        {/* Cột 2: Bình luận */}
        {onCommentClick ? (
          <button
            type="button"
            onClick={onCommentClick}
            className="flex w-full cursor-pointer items-center justify-center gap-1.5 rounded-xl py-2 text-xs font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground sm:text-sm"
          >
            <MessageCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>Bình luận</span>
          </button>
        ) : (
          <Link
            to={commentLinkTo || `/feed/posts/${post.id}`}
            state={{ scrollToComments: true }}
            className="flex w-full items-center justify-center gap-1.5 rounded-xl py-2 text-xs font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground sm:text-sm"
          >
            <MessageCircle className="h-4 w-4 shrink-0" aria-hidden="true" />
            <span>Bình luận</span>
          </Link>
        )}

        {/* Cột 3: Chia sẻ */}
        <button
          type="button"
          disabled={isSharing}
          onClick={handleShareClick}
          className="flex w-full cursor-pointer items-center justify-center gap-1.5 rounded-xl py-2 text-xs font-medium text-muted-foreground transition-colors hover:bg-muted hover:text-foreground sm:text-sm"
        >
          {shareFeedback ? (
            <>
              <Check className="h-4 w-4 shrink-0 text-emerald-600" aria-hidden="true" />
              <span className="truncate text-emerald-700">{shareFeedback}</span>
            </>
          ) : (
            <>
              <Share2 className="h-4 w-4 shrink-0" aria-hidden="true" />
              <span>Chia sẻ</span>
            </>
          )}
        </button>
      </div>

      {actionError && (
        <p role="alert" className="px-3.5 pb-2 text-xs font-medium text-destructive md:px-4">
          {actionError}
        </p>
      )}
    </div>
  )
}
