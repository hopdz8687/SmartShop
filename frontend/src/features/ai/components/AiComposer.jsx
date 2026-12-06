import { useEffect, useRef, useState } from 'react'
import { Loader2, Send } from 'lucide-react'
import { AI_MAX_MESSAGE_LENGTH } from '@/features/ai/data/aiSuggestions'
import { cn } from '@/lib/utils'

export function AiComposer({
  value,
  onChange,
  onSubmit,
  isLoading,
  validationError,
}) {
  const textareaRef = useRef(null)
  const [isScrollable, setIsScrollable] = useState(false)
  const trimmedLength = value.trim().length
  const canSend =
    trimmedLength > 0 && value.length <= AI_MAX_MESSAGE_LENGTH && !isLoading

  useEffect(() => {
    const el = textareaRef.current
    if (!el) return
    el.style.height = 'auto'
    const nextHeight = Math.min(el.scrollHeight, 128)
    el.style.height = `${Math.max(40, nextHeight)}px`
    setIsScrollable(el.scrollHeight > 128)
  }, [value])

  const handleKeyDown = (event) => {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault()
      if (canSend) {
        onSubmit()
      }
    }
  }

  const handleFormSubmit = (event) => {
    event.preventDefault()
    if (canSend) {
      onSubmit()
    }
  }

  return (
    <form
      onSubmit={handleFormSubmit}
      className="shrink-0 bg-background px-3 pt-2 pb-3 sm:px-6 sm:pb-5"
    >
      <div className="mx-auto w-full max-w-3xl space-y-1.5">
        {validationError && (
          <p role="alert" className="px-2 text-xs font-medium text-destructive">
            {validationError}
          </p>
        )}

        <div className="flex items-end gap-2 rounded-2xl border border-border/90 bg-card p-1.5 pl-3 shadow-sm transition-all focus-within:border-blue-500 focus-within:ring-2 focus-within:ring-blue-500/15 sm:rounded-3xl sm:p-2 sm:pl-4">
          <label htmlFor="ai-assistant-input" className="sr-only">
            Nhắn tin với Hợp AI
          </label>
          <textarea
            id="ai-assistant-input"
            ref={textareaRef}
            rows={1}
            value={value}
            maxLength={AI_MAX_MESSAGE_LENGTH}
            onChange={(e) => onChange(e.target.value)}
            onKeyDown={handleKeyDown}
            disabled={isLoading}
            placeholder="Hỏi Hợp AI hoặc tìm sản phẩm..."
            className={cn(
              'min-h-[40px] max-h-32 flex-1 resize-none bg-transparent py-2 text-sm leading-relaxed text-foreground placeholder:text-muted-foreground focus:outline-none disabled:cursor-not-allowed disabled:opacity-60',
              isScrollable ? 'overflow-y-auto' : 'overflow-hidden',
            )}
          />

          <button
            type="submit"
            disabled={!canSend}
            aria-label={isLoading ? 'Đang gửi câu hỏi' : 'Gửi câu hỏi'}
            className={cn(
              'flex size-9 shrink-0 items-center justify-center rounded-xl transition-all sm:size-10 sm:rounded-2xl',
              canSend
                ? 'cursor-pointer bg-blue-600 text-white shadow-xs hover:bg-blue-700 active:scale-95'
                : 'cursor-not-allowed bg-muted text-muted-foreground/60',
            )}
          >
            {isLoading ? (
              <Loader2 className="size-4 animate-spin" aria-hidden="true" />
            ) : (
              <Send className="size-4" aria-hidden="true" />
            )}
          </button>
        </div>

        <div className="flex items-center justify-between px-2 text-[11px] text-muted-foreground/80">
          <span className="hidden sm:inline">
            Nhấn Enter để gửi • Shift + Enter để xuống dòng
          </span>
          <span className="ml-auto tabular-nums">
            {value.length > 0 ? `${value.length}/${AI_MAX_MESSAGE_LENGTH}` : ''}
          </span>
        </div>
      </div>
    </form>
  )
}
