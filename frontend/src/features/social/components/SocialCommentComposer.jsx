import { useState } from 'react'
import { Loader2, Send } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { mapSocialErrorMessage } from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const MAX_COMMENT_LENGTH = 2000

export function SocialCommentComposer({
  mode = 'root',
  isAuthenticated = false,
  isSubmitting = false,
  placeholder,
  replyToName = null,
  autoFocus = false,
  inputRef = null,
  onRequireAuth,
  onSubmit,
  onCancel,
}) {
  const [content, setContent] = useState('')
  const [localError, setLocalError] = useState(null)

  const isReplyMode = mode === 'reply'
  const trimmed = content.trim()
  const canSubmit = Boolean(trimmed) && content.length <= MAX_COMMENT_LENGTH && !isSubmitting

  const effectivePlaceholder =
    placeholder ||
    (isReplyMode
      ? replyToName
        ? `Phản hồi ${replyToName}...`
        : 'Viết phản hồi của bạn...'
      : isAuthenticated
        ? 'Viết bình luận của bạn...'
        : 'Đăng nhập để viết bình luận...')

  const handleGuestInteraction = (event) => {
    if (isAuthenticated) return false
    event?.preventDefault?.()
    event?.target?.blur?.()
    onRequireAuth?.(isReplyMode ? 'trả lời bình luận' : 'bình luận bài viết')
    return true
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (handleGuestInteraction(event)) return

    setLocalError(null)
    if (!trimmed) {
      setLocalError('Nội dung bình luận không được để trống.')
      return
    }
    if (trimmed.length > MAX_COMMENT_LENGTH) {
      setLocalError(`Nội dung bình luận không được vượt quá ${MAX_COMMENT_LENGTH.toLocaleString('vi-VN')} ký tự.`)
      return
    }

    try {
      await onSubmit?.(trimmed)
      setContent('')
      setLocalError(null)
    } catch (err) {
      setLocalError(
        mapSocialErrorMessage(err, 'Không thể gửi bình luận. Vui lòng thử lại.'),
      )
    }
  }

  return (
    <form onSubmit={handleSubmit} className="space-y-2" noValidate>
      <div className="relative">
        <textarea
          ref={inputRef}
          rows={isReplyMode ? 2 : 3}
          maxLength={MAX_COMMENT_LENGTH}
          autoFocus={autoFocus}
          disabled={isSubmitting}
          readOnly={!isAuthenticated}
          value={content}
          onFocus={(event) => {
            handleGuestInteraction(event)
          }}
          onChange={(event) => {
            if (!isAuthenticated) return
            setContent(event.target.value)
            if (localError) setLocalError(null)
          }}
          placeholder={effectivePlaceholder}
          aria-label={isReplyMode ? 'Nội dung phản hồi' : 'Nội dung bình luận'}
          className={cn(
            'flex w-full resize-y rounded-xl border border-input bg-background px-3 py-2 text-sm leading-relaxed text-foreground shadow-xs transition-[color,box-shadow] placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-60',
            isReplyMode ? 'min-h-[68px]' : 'min-h-[84px]',
            localError && 'border-destructive focus-visible:ring-destructive/30',
          )}
        />
      </div>

      {localError && (
        <p role="alert" className="text-xs text-destructive">
          {localError}
        </p>
      )}

      <div className="flex flex-wrap items-center justify-between gap-2">
        <span
          className={cn(
            'text-[11px] tabular-nums',
            content.length > MAX_COMMENT_LENGTH * 0.9
              ? 'font-medium text-amber-600 dark:text-amber-400'
              : 'text-muted-foreground',
          )}
        >
          {content.length.toLocaleString('vi-VN')}/{MAX_COMMENT_LENGTH.toLocaleString('vi-VN')} ký tự
        </span>

        <div className="flex items-center gap-2">
          {isReplyMode && onCancel && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={isSubmitting}
              onClick={onCancel}
              className="cursor-pointer"
            >
              Hủy
            </Button>
          )}
          <Button
            type="submit"
            size="sm"
            disabled={isAuthenticated ? !canSubmit : isSubmitting}
            className="cursor-pointer"
          >
            {isSubmitting ? (
              <>
                <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                Đang gửi...
              </>
            ) : (
              <>
                <Send className="size-3.5" aria-hidden="true" />
                {isReplyMode ? 'Gửi phản hồi' : 'Gửi bình luận'}
              </>
            )}
          </Button>
        </div>
      </div>
    </form>
  )
}
