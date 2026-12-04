import { Link } from 'react-router-dom'
import { Newspaper, PenSquare } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function SocialEmptyState({
  title = 'Chưa có bài viết nào',
  description = 'Hãy quay lại sau hoặc bắt đầu chia sẻ trải nghiệm mua sắm của bạn với cộng đồng SmartShop.',
  actionLabel,
  actionTo,
  onAction,
}) {
  return (
    <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-border bg-card px-6 py-12 text-center shadow-xs">
      <div className="mb-4 flex size-12 items-center justify-center rounded-2xl bg-primary/10 text-primary">
        <Newspaper className="size-6" aria-hidden="true" />
      </div>
      <h2 className="text-lg font-semibold text-foreground">{title}</h2>
      <p className="mt-1.5 max-w-md text-sm leading-relaxed text-muted-foreground">
        {description}
      </p>
      {actionLabel && actionTo && (
        <Button asChild className="mt-5">
          <Link to={actionTo}>
            <PenSquare className="size-4" aria-hidden="true" />
            {actionLabel}
          </Link>
        </Button>
      )}
      {actionLabel && !actionTo && onAction && (
        <Button type="button" onClick={onAction} className="mt-5 cursor-pointer">
          {actionLabel}
        </Button>
      )}
    </div>
  )
}
