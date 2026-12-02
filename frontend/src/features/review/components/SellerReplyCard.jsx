import { Store } from 'lucide-react'
import { formatReviewDate } from '@/features/review/utils/reviewFormatters'

export function SellerReplyCard({ reply }) {
  if (!reply || !reply.replyText) return null

  const replyDate = formatReviewDate(reply.updatedAt || reply.createdAt)

  return (
    <div className="mt-3 rounded-lg border border-border/70 bg-muted/60 p-3.5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="inline-flex items-center gap-1.5 text-xs font-semibold text-foreground">
          <Store className="size-3.5 text-primary" aria-hidden="true" />
          <span>Phản hồi từ {reply.storeName || 'Người bán'}</span>
        </div>
        {replyDate && (
          <span className="text-xs text-muted-foreground tabular-nums">{replyDate}</span>
        )}
      </div>
      <p className="mt-1.5 whitespace-pre-line text-sm leading-relaxed text-foreground/90">
        {reply.replyText}
      </p>
    </div>
  )
}
