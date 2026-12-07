import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { EyeOff, Flag, MoreHorizontal, Pencil, Trash2 } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
import { formatRelativeTime } from '@/features/social/utils/socialFormatters'

function getInitials(fullName) {
  if (!fullName || typeof fullName !== 'string') return 'U'
  const parts = fullName.trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return 'U'
  if (parts.length === 1) return parts[0].slice(0, 1).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

export function SocialPostHeader({
  post,
  showStatusBadge = false,
  isOwner = false,
  isAuthenticated = false,
  onReportPost,
  onDeletePost,
}) {
  const navigate = useNavigate()
  const [avatarFailed, setAvatarFailed] = useState(false)

  const canDelete = Boolean(isOwner && typeof onDeletePost === 'function')
  const canReport = Boolean(isAuthenticated && !isOwner && typeof onReportPost === 'function')
  const showOptionsMenu = isOwner || canReport

  const author = post?.author
  const authorName = author?.fullName || 'Người dùng SmartShop'
  const authorId = author?.id
  const hasValidAuthorId = authorId != null && authorId !== ''
  const profileTo = hasValidAuthorId ? `/users/${authorId}` : null
  const showAvatarImage = Boolean(author?.avatarUrl) && !avatarFailed

  return (
    <div className="flex items-start justify-between gap-3">
      <div className="flex min-w-0 items-center gap-2.5">
        {profileTo ? (
          <Link
            to={profileTo}
            aria-label={`Xem trang cá nhân của ${authorName}`}
            className="relative flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded-full border border-border/60 bg-primary/10 text-sm font-semibold text-primary transition-opacity hover:opacity-90 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
          >
            {showAvatarImage ? (
              <img
                src={author.avatarUrl}
                alt={authorName}
                className="h-full w-full object-cover"
                onError={() => setAvatarFailed(true)}
              />
            ) : (
              <span>{getInitials(authorName)}</span>
            )}
          </Link>
        ) : (
          <div className="relative flex h-10 w-10 shrink-0 items-center justify-center overflow-hidden rounded-full border border-border/60 bg-primary/10 text-sm font-semibold text-primary">
            {showAvatarImage ? (
              <img
                src={author.avatarUrl}
                alt={authorName}
                className="h-full w-full object-cover"
                onError={() => setAvatarFailed(true)}
              />
            ) : (
              <span>{getInitials(authorName)}</span>
            )}
          </div>
        )}

        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-1.5">
            {profileTo ? (
              <Link
                to={profileTo}
                aria-label={`Xem trang cá nhân của ${authorName}`}
                className="truncate rounded-sm text-sm font-semibold text-foreground hover:text-primary hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary"
              >
                {authorName}
              </Link>
            ) : (
              <span className="truncate text-sm font-semibold text-foreground">
                {authorName}
              </span>
            )}

            {isOwner && !showStatusBadge && (
              <span className="rounded-full bg-secondary px-2 py-0.5 text-[10px] font-semibold text-primary">
                Bạn
              </span>
            )}

            {showStatusBadge && post?.status === 'HIDDEN' && (
              <Badge variant="secondary" className="gap-1 bg-amber-100 text-amber-800">
                <EyeOff className="size-3" aria-hidden="true" />
                Đã ẩn
              </Badge>
            )}
            {showStatusBadge && post?.status === 'PUBLISHED' && (
              <Badge variant="secondary" className="bg-emerald-50 text-emerald-700">
                Đang hiển thị
              </Badge>
            )}
          </div>

          <div className="flex flex-wrap items-center gap-1 text-xs text-muted-foreground">
            <Link
              to={`/feed/posts/${post.id}`}
              className="hover:underline"
              title={post.createdAt || ''}
            >
              {formatRelativeTime(post.createdAt)}
            </Link>
            {post.editedAt && (
              <>
                <span aria-hidden="true">·</span>
                <span>Đã chỉnh sửa</span>
              </>
            )}
          </div>
        </div>
      </div>

      {showOptionsMenu && (
        <DropdownMenu>
          <DropdownMenuTrigger asChild>
            <button
              type="button"
              aria-label="Tùy chọn bài viết"
              className="shrink-0 cursor-pointer rounded-full p-1.5 text-muted-foreground transition-colors hover:bg-muted hover:text-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
            >
              <MoreHorizontal className="h-5 w-5" aria-hidden="true" />
            </button>
          </DropdownMenuTrigger>
          <DropdownMenuContent align="end">
            {isOwner && (
              <DropdownMenuItem onSelect={() => navigate(`/feed/posts/${post.id}/edit`)}>
                <Pencil aria-hidden="true" />
                <span>Chỉnh sửa bài viết</span>
              </DropdownMenuItem>
            )}
            {canDelete && (
              <DropdownMenuItem
                variant="destructive"
                onSelect={() => onDeletePost(post)}
              >
                <Trash2 aria-hidden="true" />
                <span>Xóa bài viết</span>
              </DropdownMenuItem>
            )}
            {canReport && (
              <DropdownMenuItem
                variant="destructive"
                onSelect={() => onReportPost(post)}
              >
                <Flag aria-hidden="true" />
                <span>Báo cáo bài viết</span>
              </DropdownMenuItem>
            )}
          </DropdownMenuContent>
        </DropdownMenu>
      )}
    </div>
  )
}
