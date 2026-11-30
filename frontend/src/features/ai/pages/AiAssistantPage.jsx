import { useCallback, useEffect, useRef, useState } from 'react'
import { AlertCircle, RefreshCw, RotateCcw, Sparkles } from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { AiComposer } from '@/features/ai/components/AiComposer'
import { AiMessageBubble } from '@/features/ai/components/AiMessageBubble'
import { AiThinkingIndicator } from '@/features/ai/components/AiThinkingIndicator'
import { AiWelcomeScreen } from '@/features/ai/components/AiWelcomeScreen'
import { AI_MAX_MESSAGE_LENGTH } from '@/features/ai/data/aiSuggestions'
import { useAiChatMutation } from '@/features/ai/hooks/useAiAssistant'
import { useAuth } from '@/hooks/useAuth'

const MAX_SESSION_HISTORY_ITEMS = 10
const MAX_HISTORY_ITEM_CHARS = 1000

function buildSessionHistory(messages) {
  if (!Array.isArray(messages) || messages.length === 0) {
    return []
  }

  return messages
    .filter((msg) => {
      if (!msg?.content?.trim()) return false
      if (msg.role === 'assistant' && msg.fallbackUsed && !msg.isShopping) {
        return false
      }
      return msg.role === 'user' || msg.role === 'assistant'
    })
    .slice(-MAX_SESSION_HISTORY_ITEMS)
    .map((msg) => ({
      role: msg.role,
      content: msg.content.trim().slice(0, MAX_HISTORY_ITEM_CHARS),
    }))
}

export function AiAssistantPage() {
  const { user } = useAuth()
  const [messages, setMessages] = useState([])
  const [draft, setDraft] = useState('')
  const [validationError, setValidationError] = useState(null)
  const [requestError, setRequestError] = useState(null)

  const chatMutation = useAiChatMutation()
  const isLoading = chatMutation.isPending

  const bottomAnchorRef = useRef(null)
  const sessionIdRef = useRef(0)

  useEffect(() => {
    bottomAnchorRef.current?.scrollIntoView({ behavior: 'smooth' })
  }, [messages.length, isLoading, requestError])

  const executeRequest = useCallback(
    async (trimmedText, appendUserBubble, historySnapshot) => {
      if (isLoading) return

      const currentSessionId = sessionIdRef.current
      setValidationError(null)
      setRequestError(null)

      if (appendUserBubble) {
        setDraft('')
        const userMessage = {
          id: `user-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
          role: 'user',
          content: trimmedText,
          createdAt: new Date().toISOString(),
        }
        setMessages((prev) => [...prev, userMessage])
      }

      try {
        const res = await chatMutation.mutateAsync({
          message: trimmedText,
          history: historySnapshot,
        })

        // Ignore stale response if user started a new conversation while awaiting
        if (sessionIdRef.current !== currentSessionId) return

        const payload = res?.data || {}
        const products = Array.isArray(payload.products) ? payload.products : []
        const isShopping =
          Boolean(payload.appliedFilters) || products.length > 0

        const assistantMessage = {
          id: `assistant-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
          role: 'assistant',
          isShopping,
          content:
            payload.reply ||
            'Hệ thống đã hoàn tất xử lý yêu cầu của bạn.',
          products,
          appliedFilters: payload.appliedFilters || null,
          fallbackUsed: Boolean(payload.fallbackUsed),
          fallbackReason: payload.fallbackReason || null,
          outOfScope: Boolean(payload.outOfScope),
          createdAt: new Date().toISOString(),
        }
        setMessages((prev) => [...prev, assistantMessage])
      } catch (error) {
        if (sessionIdRef.current !== currentSessionId) return
        setRequestError({
          message:
            error?.message ||
            'Không thể kết nối tới Hợp AI. Vui lòng thử lại.',
          prompt: trimmedText,
          history: historySnapshot,
        })
      }
    },
    [isLoading, chatMutation],
  )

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

      const historySnapshot = buildSessionHistory(messages)
      executeRequest(trimmed, true, historySnapshot)
    },
    [isLoading, messages, executeRequest],
  )

  const handleRetry = () => {
    if (!requestError || isLoading) return
    executeRequest(requestError.prompt, false, requestError.history || [])
  }

  const handleComposerChange = (nextValue) => {
    setDraft(nextValue)
    if (validationError) {
      setValidationError(null)
    }
  }

  const handleResetConversation = () => {
    sessionIdRef.current += 1
    chatMutation.reset()
    setValidationError(null)
    setRequestError(null)
    setDraft('')
    setMessages([])
  }

  const hasConversation =
    messages.length > 0 || isLoading || Boolean(requestError)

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
                  Hợp AI • SmartShop
                </h1>
                <span className="inline-flex items-center gap-1 rounded-full bg-secondary px-2.5 py-0.5 text-[11px] font-semibold text-primary">
                  <span
                    className={`size-1.5 rounded-full ${
                      isLoading
                        ? 'bg-amber-500 motion-safe:animate-pulse'
                        : 'bg-emerald-500'
                    }`}
                    aria-hidden="true"
                  />
                  {isLoading ? 'Đang xử lý' : 'Sẵn sàng'}
                </span>
              </div>
              <p className="truncate text-xs text-muted-foreground">
                Trò chuyện tự nhiên, hỏi đáp kiến thức và tìm kiếm, tư vấn, so sánh sản phẩm SmartShop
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

              {requestError && !isLoading && (
                <Alert variant="destructive" className="shadow-xs">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertTitle>Không thể nhận phản hồi từ Hợp AI</AlertTitle>
                  <AlertDescription className="mt-1 flex flex-wrap items-center justify-between gap-3">
                    <span>{requestError.message}</span>
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      onClick={handleRetry}
                      className="cursor-pointer gap-1.5 border-destructive/30 text-destructive hover:bg-destructive/10"
                    >
                      <RefreshCw className="size-3.5" aria-hidden="true" />
                      Thử lại
                    </Button>
                  </AlertDescription>
                </Alert>
              )}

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
