import { useState } from 'react'
import { Link } from 'react-router-dom'
import { ChevronDown, ChevronUp, Flag } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { ReviewMediaGallery } from '@/features/review/components/ReviewMediaGallery'
import { SellerReplyCard } from '@/features/review/components/SellerReplyCard'
import { StarRating } from '@/features/review/components/StarRating'
import {
  formatReviewDate,
  getAuthorInitials,
} from '@/features/review/utils/reviewFormatters'

const COMMENT_COLLAPSE_THRESHOLD = 260

export function ReviewCard({
  review,
  targetType = 'PRODUCT',
  canReport = false,
  isReported = false,
  onReport,
  footer = null,
}) {
  const [expanded, setExpanded] = useState(false)
  const [failedAvatarUrl, setFailedAvatarUrl] = useState(null)

  if (!review) return null

  const authorName = review.authorName || 'Khách hàng SmartShop'
  const parsedAuthorUserId = Number(review.authorUserId)
  const authorProfilePath =
    Number.isInteger(parsedAuthorUserId) && parsedAuthorUserId > 0
      ? `/users/${parsedAuthorUserId}`
      : null
  const showAvatarImage = Boolean(review.authorAvatarUrl && failedAvatarUrl !== review.authorAvatarUrl)
  const createdLabel = formatReviewDate(review.createdAt)
  const commentText = review.comment?.trim() || ''
  const isLongComment = commentText.length > COMMENT_COLLAPSE_THRESHOLD
  const displayedComment =
    isLongComment && !expanded
      ? `${commentText.slice(0, COMMENT_COLLAPSE_THRESHOLD).trimEnd()}…`
      : commentText

  const avatarContent = (
    <div className="flex size-10 shrink-0 items-center justify-center overflow-hidden rounded-full border border-border bg-secondary text-xs font-semibold text-secondary-foreground">
      {showAvatarImage ? (
        <img
          src={review.authorAvatarUrl}
          alt={`Ảnh đại diện của ${authorName}`}
          className="h-full w-full object-cover"
          onError={() => setFailedAvatarUrl(review.authorAvatarUrl)}
        />
      ) : (
        <span aria-hidden="true">{getAuthorInitials(authorName)}</span>
      )}
    </div>
  )

  return (
    <Card className="border-border/80 bg-card shadow-xs transition-colors hover:border-border">
      <CardContent className="p-4 sm:p-5">
        <div className="flex items-start gap-3">
          {authorProfilePath ? (
            <Link
              to={authorProfilePath}
              aria-label={`Xem trang cá nhân của ${authorName}`}
              className="shrink-0 rounded-full transition-opacity hover:opacity-90 focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              {avatarContent}
            </Link>
          ) : (
            avatarContent
          )}

          <div className="min-w-0 flex-1">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="min-w-0">
                <p className="truncate text-sm font-semibold text-foreground">
                  {authorProfilePath ? (
                    <Link
                      to={authorProfilePath}
                      className="rounded-xs transition-colors hover:text-primary hover:underline focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
                    >
                      {authorName}
                    </Link>
                  ) : (
                    authorName
                  )}
                </p>
                <div className="mt-1 flex flex-wrap items-center gap-2">
                  <StarRating rating={review.rating} size="sm" />
                  {createdLabel && (
                    <span className="text-xs text-muted-foreground tabular-nums">
                      {createdLabel}
                    </span>
                  )}
                  {review.edited && (
                    <Badge variant="muted" className="text-[11px]">
                      Đã chỉnh sửa
                    </Badge>
                  )}
                </div>
              </div>

              <div className="flex flex-wrap items-center gap-2">
                {targetType === 'PRODUCT' && review.variantDescription && (
                  <Badge variant="outline" className="text-xs text-muted-foreground">
                    Phân loại: {review.variantDescription}
                  </Badge>
                )}

                {canReport && (
                  <Button
                    type="button"
                    variant="ghost"
                    size="sm"
                    disabled={isReported}
                    onClick={() => onReport?.(review)}
                    aria-label={
                      isReported
                        ? 'Bạn đã báo cáo đánh giá này'
                        : `Báo cáo đánh giá của ${authorName}`
                    }
                    className="min-h-11 gap-1 px-2.5 text-xs text-muted-foreground hover:text-destructive sm:min-h-9"
                  >
                    <Flag className="size-3.5" aria-hidden="true" />
                    <span>{isReported ? 'Đã báo cáo' : 'Báo cáo'}</span>
                  </Button>
                )}
              </div>
            </div>

            {commentText ? (
              <div className="mt-3">
                <p className="whitespace-pre-line text-sm leading-relaxed text-foreground/90">
                  {displayedComment}
                </p>
                {isLongComment && (
                  <button
                    type="button"
                    onClick={() => setExpanded((prev) => !prev)}
                    aria-expanded={expanded}
                    className="mt-1 inline-flex min-h-11 items-center gap-1 text-xs font-medium text-primary hover:underline focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
                  >
                    {expanded ? (
                      <>
                        Thu gọn <ChevronUp className="size-3.5" aria-hidden="true" />
                      </>
                    ) : (
                      <>
                        Xem thêm <ChevronDown className="size-3.5" aria-hidden="true" />
                      </>
                    )}
                  </button>
                )}
              </div>
            ) : (
              <p className="mt-2.5 text-xs italic text-muted-foreground">
                Người mua không để lại nhận xét bằng chữ.
              </p>
            )}

            <ReviewMediaGallery media={review.media} authorName={authorName} />
            <SellerReplyCard reply={review.sellerReply} />
            {footer}
          </div>
        </div>
      </CardContent>
    </Card>
  )
}
