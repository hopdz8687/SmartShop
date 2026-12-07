import { useState } from 'react'
import { Link } from 'react-router-dom'
import { Store } from 'lucide-react'
import { formatReviewDate } from '@/features/review/utils/reviewFormatters'

export function SellerReplyCard({ reply }) {
  const [failedLogoUrl, setFailedLogoUrl] = useState(null)

  if (!reply || !reply.replyText) return null

  const storeName = reply.storeName || 'Người bán'
  const parsedStoreId = Number(reply.storeId)
  const storePath =
    Number.isInteger(parsedStoreId) && parsedStoreId > 0
      ? `/stores/${parsedStoreId}`
      : null
  const showLogoImage = Boolean(reply.storeLogoUrl && failedLogoUrl !== reply.storeLogoUrl)
  const replyDate = formatReviewDate(reply.updatedAt || reply.createdAt)

  const logoContent = (
    <span className="flex size-6 shrink-0 items-center justify-center overflow-hidden rounded-full border border-border bg-card">
      {showLogoImage ? (
        <img
          src={reply.storeLogoUrl}
          alt={`Logo của ${storeName}`}
          className="h-full w-full object-cover"
          onError={() => setFailedLogoUrl(reply.storeLogoUrl)}
        />
      ) : (
        <Store className="size-3.5 text-primary" aria-hidden="true" />
      )}
    </span>
  )

  return (
    <div className="mt-3 rounded-lg border border-border/70 bg-muted/60 p-3.5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex min-w-0 items-center gap-2 text-xs font-semibold text-foreground">
          {storePath ? (
            <Link
              to={storePath}
              aria-label={`Xem cửa hàng ${storeName}`}
              className="shrink-0 rounded-full transition-opacity hover:opacity-90 focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              {logoContent}
            </Link>
          ) : (
            logoContent
          )}
          <span className="min-w-0 truncate">
            Phản hồi từ{' '}
            {storePath ? (
              <Link
                to={storePath}
                className="rounded-xs text-foreground transition-colors hover:text-primary hover:underline focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                {storeName}
              </Link>
            ) : (
              storeName
            )}
          </span>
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
