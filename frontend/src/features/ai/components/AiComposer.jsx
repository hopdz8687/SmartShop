import { useEffect, useRef } from 'react'
import { Loader2, Send } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { AI_MAX_MESSAGE_LENGTH } from '@/features/ai/data/aiSuggestions'

export function AiComposer({
  value,
  onChange,
  onSubmit,
  isLoading,
  validationError,
}) {
  const textareaRef = useRef(null)
  const trimmedLength = value.trim().length
  const canSend = trimmedLength > 0 && value.length <= AI_MAX_MESSAGE_LENGTH && !isLoading

  useEffect(() => {
    const el = textareaRef.current
    if (!el) return
    el.style.height = 'auto'
    const nextHeight = Math.min(el.scrollHeight, 128)
    el.style.height = `${Math.max(44, nextHeight)}px`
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
      className="border-t border-border/80 bg-card/95 px-3 py-3 backdrop-blur-xs sm:px-5 sm:py-3.5"
    >
      <div className="mx-auto max-w-3xl space-y-2">
        {validationError && (
          <p role="alert" className="text-xs font-medium text-destructive">
            {validationError}
          </p>
        )}

        <div className="flex items-end gap-2 rounded-2xl border border-input bg-background p-2 shadow-2xs transition-colors focus-within:border-ring focus-within:ring-3 focus-within:ring-ring/25">
          <label htmlFor="ai-assistant-input" className="sr-only">
            Nhập câu hỏi tìm kiếm hoặc tư vấn sản phẩm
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
            placeholder="Hỏi tìm sản phẩm, ngân sách hoặc nhờ so sánh (VD: Tai nghe bluetooth dưới 500k)..."
            className="min-h-[44px] max-h-32 flex-1 resize-none bg-transparent px-2.5 py-2.5 text-sm leading-relaxed text-foreground placeholder:text-muted-foreground focus:outline-none disabled:cursor-not-allowed disabled:opacity-60"
          />

          <Button
            type="submit"
            disabled={!canSend}
            aria-label={isLoading ? 'Đang gửi câu hỏi' : 'Gửi câu hỏi'}
            className="h-10 min-w-[44px] shrink-0 cursor-pointer rounded-xl px-3.5 transition-all"
          >
            {isLoading ? (
              <Loader2 className="size-4 animate-spin" aria-hidden="true" />
            ) : (
              <Send className="size-4" aria-hidden="true" />
            )}
            <span className="hidden sm:inline">Gửi</span>
          </Button>
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 px-1 text-[11px] text-muted-foreground">
          <span>Nhấn Enter để gửi • Shift + Enter để xuống dòng</span>
          <span className="tabular-nums">
            {value.length}/{AI_MAX_MESSAGE_LENGTH} ký tự
          </span>
        </div>
      </div>
    </form>
  )
}
