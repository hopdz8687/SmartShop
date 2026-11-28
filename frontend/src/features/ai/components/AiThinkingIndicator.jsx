import { Sparkles } from 'lucide-react'
import { Skeleton } from '@/components/ui/skeleton'

export function AiThinkingIndicator() {
  return (
    <div
      role="status"
      aria-live="polite"
      aria-label="Trợ lý AI đang xử lý câu hỏi"
      className="flex items-start gap-2.5 sm:gap-3"
    >
      <span
        aria-hidden="true"
        className="mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-full bg-primary text-primary-foreground shadow-xs"
      >
        <Sparkles className="size-4 motion-safe:animate-pulse" />
      </span>

      <div className="min-w-0 flex-1 rounded-2xl rounded-tl-sm border border-border/80 bg-card p-4 shadow-xs">
        <div className="flex items-center gap-2.5">
          <span className="text-xs font-semibold text-foreground">
            Trợ lý SmartShop đang phân tích nhu cầu...
          </span>
          <span className="inline-flex items-center gap-1" aria-hidden="true">
            <span className="size-1.5 rounded-full bg-primary/70 motion-safe:animate-bounce" />
            <span
              className="size-1.5 rounded-full bg-primary/70 motion-safe:animate-bounce"
              style={{ animationDelay: '120ms' }}
            />
            <span
              className="size-1.5 rounded-full bg-primary/70 motion-safe:animate-bounce"
              style={{ animationDelay: '240ms' }}
            />
          </span>
        </div>

        <div className="mt-3 space-y-2">
          <Skeleton className="h-3.5 w-3/4" />
          <Skeleton className="h-3.5 w-1/2" />
        </div>

        <div className="mt-3.5 grid grid-cols-1 gap-3 sm:grid-cols-2">
          <Skeleton className="h-28 w-full rounded-xl" />
          <Skeleton className="hidden h-28 w-full rounded-xl sm:block" />
        </div>
      </div>
    </div>
  )
}
