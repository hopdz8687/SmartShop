import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { Check, MessageCircle, Share2, SmilePlus, ThumbsUp } from 'lucide-react'
import { Button } from '@/components/ui/button'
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

  useEffect(() => {
    return () => {
      if (closeTimerRef.current) clearTimeout(closeTimerRef.current)
      if (feedbackTimerRef.current) clearTimeout(feedbackTimerRef.current)
    }
  }, [])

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
    <div className="mt-4">
      {(Number(post.reactionCount) > 0 ||
        Number(post.commentCount) > 0 ||
        Number(post.shareCount) > 0) && (
        <div className="mb-2.5 flex flex-wrap items-center justify-between gap-2 text-xs text-muted-foreground">
          <div className="flex flex-wrap items-center gap-1.5">
            {breakdownEntries.length > 0 && (
              <span className="inline-flex items-center -space-x-1">
                {breakdownEntries.slice(0, 3).map(([type]) => (
                  <span
                    key={type}
                    title={`${SOCIAL_REACTION_META[type]?.label || type}`}
                    className="inline-flex size-5 items-center justify-center rounded-full bg-muted text-xs ring-1 ring-card"
                  >
                    {SOCIAL_REACTION_META[type]?.emoji || '👍'}
                  </span>
                ))}
              </span>
            )}
            {Number(post.reactionCount) > 0 && (
              <span className="font-medium text-foreground">
                {formatSocialCount(post.reactionCount)} cảm xúc
              </span>
            )}
            {breakdownEntries.length > 1 && (
              <span className="hidden sm:inline text-muted-foreground">
                (
                {breakdownEntries
                  .slice(0, 3)
                  .map(
                    ([type, count]) =>
                      `${SOCIAL_REACTION_META[type]?.emoji || type} ${formatSocialCount(count)}`,
                  )
                  .join(' · ')}
                )
              </span>
            )}
          </div>

          <div className="flex items-center gap-3">
            {Number(post.commentCount) > 0 && (
              <span>{formatSocialCount(post.commentCount)} bình luận</span>
            )}
            {Number(post.shareCount) > 0 && (
              <span>{formatSocialCount(post.shareCount)} lượt chia sẻ</span>
            )}
          </div>
        </div>
      )}

      <div className="grid grid-cols-3 gap-1 border-t border-border pt-2">
        <div
          className="relative flex items-center"
          onMouseEnter={handleOpenPicker}
          onMouseLeave={handleScheduleClosePicker}
        >
          <SocialReactionPicker
            open={pickerOpen}
            currentReaction={post.myReaction}
            disabled={isReacting}
            onSelect={handleTriggerReaction}
          />
          <Button
            type="button"
            variant="ghost"
            size="sm"
            disabled={isReacting}
            onClick={handlePrimaryReactionClick}
            className={`h-10 flex-1 cursor-pointer gap-1.5 rounded-xl text-xs font-semibold sm:text-sm ${
              myReactionMeta
                ? 'bg-primary/10 text-primary hover:bg-primary/15 hover:text-primary'
                : 'text-muted-foreground hover:bg-muted hover:text-foreground'
            }`}
          >
            {myReactionMeta ? (
              <span className="text-base leading-none" aria-hidden="true">
                {myReactionMeta.emoji}
              </span>
            ) : (
              <ThumbsUp className="size-4" aria-hidden="true" />
            )}
            <span>{myReactionMeta ? myReactionMeta.label : 'Thích'}</span>
          </Button>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            aria-label="Mở bảng chọn cảm xúc"
            aria-expanded={pickerOpen}
            onClick={() => setPickerOpen((prev) => !prev)}
            className="size-8 shrink-0 cursor-pointer rounded-lg text-muted-foreground hover:bg-muted sm:hidden"
          >
            <SmilePlus className="size-4" aria-hidden="true" />
          </Button>
        </div>

        {onCommentClick ? (
          <Button
            type="button"
            variant="ghost"
            size="sm"
            onClick={onCommentClick}
            className="h-10 w-full cursor-pointer gap-1.5 rounded-xl text-xs font-semibold text-muted-foreground hover:bg-muted hover:text-foreground sm:text-sm"
          >
            <MessageCircle className="size-4" aria-hidden="true" />
            <span>Bình luận</span>
          </Button>
        ) : (
          <Button
            asChild
            variant="ghost"
            size="sm"
            className="h-10 w-full gap-1.5 rounded-xl text-xs font-semibold text-muted-foreground hover:bg-muted hover:text-foreground sm:text-sm"
          >
            <Link
              to={commentLinkTo || `/feed/posts/${post.id}`}
              state={{ scrollToComments: true }}
            >
              <MessageCircle className="size-4" aria-hidden="true" />
              <span>Bình luận</span>
            </Link>
          </Button>
        )}

        <Button
          type="button"
          variant="ghost"
          size="sm"
          disabled={isSharing}
          onClick={handleShareClick}
          className="h-10 w-full cursor-pointer gap-1.5 rounded-xl text-xs font-semibold text-muted-foreground hover:bg-muted hover:text-foreground sm:text-sm"
        >
          {shareFeedback ? (
            <>
              <Check className="size-4 text-emerald-600" aria-hidden="true" />
              <span className="truncate text-emerald-700">{shareFeedback}</span>
            </>
          ) : (
            <>
              <Share2 className="size-4" aria-hidden="true" />
              <span>Chia sẻ</span>
            </>
          )}
        </Button>
      </div>

      {actionError && (
        <p role="alert" className="mt-2 text-xs font-medium text-destructive">
          {actionError}
        </p>
      )}
    </div>
  )
}
