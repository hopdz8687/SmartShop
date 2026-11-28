import { useCallback, useEffect, useRef, useState } from 'react'
import { RotateCcw, Sparkles } from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Button } from '@/components/ui/button'
import { AiComposer } from '@/features/ai/components/AiComposer'
import { AiMessageBubble } from '@/features/ai/components/AiMessageBubble'
import { AiThinkingIndicator } from '@/features/ai/components/AiThinkingIndicator'
import { AiWelcomeScreen } from '@/features/ai/components/AiWelcomeScreen'
import {
  AI_MAX_MESSAGE_LENGTH,
  buildPreviewAssistantReply,
} from '@/features/ai/data/aiSuggestions'
import { useAuth } from '@/hooks/useAuth'

export function AiAssistantPage() {
  const { user } = useAuth()
  const [messages, setMessages] = useState([])
  const [draft, setDraft] = useState('')
  const [isLoading, setIsLoading] = useState(false)
  const [validationError, setValidationError] = useState(null)

  const bottomAnchorRef = useRef(null)
  const previewTimerRef = useRef(null)

  useEffect(() => {
    return () => {
      if (previewTimerRef.current) {
        clearTimeout(previewTimerRef.current)
      }
    }
  }, [])

  useEffect(() => {
    bottomAnchorRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages.length, isLoading])

  const submitPrompt = useCallback(
    (rawText) => {
      const trimmed = rawText.trim()
      if (!trimmed) {
        setValidationError('Vui lòng nhập nội dung câu hỏi trước khi gửi.')
        return
      }
      if (trimmed.length > AI_MAX_MESSAGE_LENGTH) {
        setValidationError(
          `Câu hỏi không được vượt quá ${AI_MAX_MESSAGE_LENGTH} ký tự.`,
        )
        return
      }
      if (isLoading) return

      setValidationError(null)
      setDraft('')

      const userMessage = {
        id: `user-${Date.now()}`,
        role: 'user',
        content: trimmed,
        createdAt: new Date().toISOString(),
      }

      setMessages((prev) => [...prev, userMessage])
      setIsLoading(true)

      // Task 10.3.1: UI-only local preview state; Task 10.3.2 will integrate /api/v1/ai/chat.
      if (previewTimerRef.current) {
        clearTimeout(previewTimerRef.current)
      }
      previewTimerRef.current = setTimeout(() => {
        const preview = buildPreviewAssistantReply(trimmed)
        const assistantMessage = {
          id: `assistant-${Date.now()}`,
          role: 'assistant',
          content: preview.reply,
          products: preview.products,
          isPreview: preview.isPreview,
          createdAt: new Date().toISOString(),
        }
        setMessages((prev) => [...prev, assistantMessage])
        setIsLoading(false)
        previewTimerRef.current = null
      }, 650)
    },
    [isLoading],
  )

  const handleComposerChange = (nextValue) => {
    setDraft(nextValue)
    if (validationError) {
      setValidationError(null)
    }
  }

  const handleResetConversation = () => {
    if (previewTimerRef.current) {
      clearTimeout(previewTimerRef.current)
      previewTimerRef.current = null
    }
    setIsLoading(false)
    setValidationError(null)
    setDraft('')
    setMessages([])
  }

  const hasConversation = messages.length > 0 || isLoading

  return (
    <AppShell>
      <div className="flex h-[calc(100vh-9.5rem)] min-h-[540px] flex-col overflow-hidden rounded-2xl border border-border/80 bg-card shadow-sm">
        <header className="flex flex-wrap items-center justify-between gap-3 border-b border-border/80 bg-card px-4 py-3.5 sm:px-6">
          <div className="flex min-w-0 items-center gap-3">
            <span className="flex size-10 shrink-0 items-center justify-center rounded-xl bg-primary text-primary-foreground shadow-xs">
              <Sparkles className="size-5" aria-hidden="true" />
            </span>
            <div className="min-w-0">
              <div className="flex flex-wrap items-center gap-2">
                <h1 className="truncate text-base font-bold tracking-tight text-foreground sm:text-lg">
                  Trợ lý AI SmartShop
                </h1>
                <span className="inline-flex items-center gap-1 rounded-full bg-secondary px-2.5 py-0.5 text-[11px] font-semibold text-primary">
                  <span
                    className={`size-1.5 rounded-full ${
                      isLoading ? 'bg-amber-500 motion-safe:animate-pulse' : 'bg-emerald-500'
                    }`}
                    aria-hidden="true"
                  />
                  {isLoading ? 'Đang xử lý' : 'Sẵn sàng'}
                </span>
              </div>
              <p className="truncate text-xs text-muted-foreground">
                Tìm kiếm tự nhiên, tư vấn theo ngân sách và so sánh sản phẩm trong catalog
              </p>
            </div>
          </div>

          {hasConversation && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={handleResetConversation}
              className="cursor-pointer gap-1.5"
            >
              <RotateCcw className="size-3.5" aria-hidden="true" />
              <span>Cuộc trò chuyện mới</span>
            </Button>
          )}
        </header>

        <div
          aria-live="polite"
          className="flex-1 overflow-y-auto bg-background/45 px-3 py-4 sm:px-6 sm:py-6"
        >
          {!hasConversation ? (
            <AiWelcomeScreen
              userName={user?.fullName}
              onSelectPrompt={submitPrompt}
              disabled={isLoading}
            />
          ) : (
            <div className="mx-auto flex w-full max-w-3xl flex-col gap-5">
              {messages.map((msg) => (
                <AiMessageBubble key={msg.id} message={msg} />
              ))}
              {isLoading && <AiThinkingIndicator />}
              <div ref={bottomAnchorRef} />
            </div>
          )}
        </div>

        <AiComposer
          value={draft}
          onChange={handleComposerChange}
          onSubmit={() => submitPrompt(draft)}
          isLoading={isLoading}
          validationError={validationError}
        />
      </div>
    </AppShell>
  )
}
