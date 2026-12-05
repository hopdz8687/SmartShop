import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { EyeOff, Flag, MoreHorizontal, Pencil, Trash2 } from 'lucide-react'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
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
  onAuthorClick,
  onReportPost,
  onDeletePost,
}) {
  const [avatarFailed, setAvatarFailed] = useState(false)
  const [menuOpen, setMenuOpen] = useState(false)

  const canDelete = Boolean(isOwner && typeof onDeletePost === 'function')
  const canReport = Boolean(isAuthenticated && !isOwner && typeof onReportPost === 'function')
  const showOptionsMenu = isOwner || canReport

  useEffect(() => {
    if (!menuOpen) return undefined
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setMenuOpen(false)
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [menuOpen])

  const author = post?.author
  const authorName = author?.fullName || 'Người dùng SmartShop'
  const authorId = author?.id
  const showAvatarImage = Boolean(author?.avatarUrl) && !avatarFailed

  const handleAuthorSelect = () => {
    if (onAuthorClick && authorId) {
      onAuthorClick(authorId, authorName)
    }
  }

  return (
    <div className="flex items-start justify-between gap-3">
      <div className="flex min-w-0 items-center gap-3">
        {onAuthorClick && authorId ? (
          <button
            type="button"
            onClick={handleAuthorSelect}
            className="relative flex size-10 shrink-0 cursor-pointer items-center justify-center overflow-hidden rounded-full bg-primary/10 text-sm font-semibold text-primary ring-1 ring-border transition-opacity hover:opacity-90"
            aria-label={`Xem bài viết của ${authorName}`}
          >
            {showAvatarImage ? (
              <img
                src={author.avatarUrl}
                alt={authorName}
                className="size-full object-cover"
                onError={() => setAvatarFailed(true)}
              />
            ) : (
              <span>{getInitials(authorName)}</span>
            )}
          </button>
        ) : (
          <Link
            to={authorId ? `/feed?authorUserId=${authorId}` : '/feed'}
            className="relative flex size-10 shrink-0 items-center justify-center overflow-hidden rounded-full bg-primary/10 text-sm font-semibold text-primary ring-1 ring-border transition-opacity hover:opacity-90"
          >
            {showAvatarImage ? (
              <img
                src={author.avatarUrl}
                alt={authorName}
                className="size-full object-cover"
                onError={() => setAvatarFailed(true)}
              />
            ) : (
              <span>{getInitials(authorName)}</span>
            )}
          </Link>
        )}

        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            {onAuthorClick && authorId ? (
              <button
                type="button"
                onClick={handleAuthorSelect}
                className="cursor-pointer truncate text-sm font-semibold text-foreground hover:text-primary hover:underline"
              >
                {authorName}
              </button>
            ) : (
              <Link
                to={authorId ? `/feed?authorUserId=${authorId}` : '/feed'}
                className="truncate text-sm font-semibold text-foreground hover:text-primary hover:underline"
              >
                {authorName}
              </Link>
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

          <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-muted-foreground">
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
        <div className="relative shrink-0">
          <Button
            type="button"
            variant="ghost"
            size="icon"
            aria-label="Tùy chọn bài viết"
            aria-haspopup="menu"
            aria-expanded={menuOpen}
            onClick={() => setMenuOpen((prev) => !prev)}
            className="size-8 cursor-pointer rounded-full text-muted-foreground hover:text-foreground"
          >
            <MoreHorizontal className="size-4" aria-hidden="true" />
          </Button>

          {menuOpen && (
            <>
              <div
                className="fixed inset-0 z-20"
                aria-hidden="true"
                onClick={() => setMenuOpen(false)}
              />
              <div
                role="menu"
                className="absolute right-0 z-30 mt-1 w-48 rounded-xl border border-border bg-popover p-1.5 text-popover-foreground shadow-lg"
              >
                {isOwner && (
                  <Link
                    role="menuitem"
                    to={`/feed/posts/${post.id}/edit`}
                    onClick={() => setMenuOpen(false)}
                    className="flex w-full items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium text-foreground transition-colors hover:bg-muted focus-visible:bg-muted focus-visible:outline-none"
                  >
                    <Pencil className="size-4 text-muted-foreground" aria-hidden="true" />
                    Chỉnh sửa bài viết
                  </Link>
                )}
                {canDelete && (
                  <button
                    type="button"
                    role="menuitem"
                    onClick={() => {
                      setMenuOpen(false)
                      onDeletePost(post)
                    }}
                    className="flex w-full cursor-pointer items-center gap-2 rounded-lg px-3 py-2 text-left text-sm font-medium text-destructive transition-colors hover:bg-destructive/10 focus-visible:bg-destructive/10 focus-visible:outline-none"
                  >
                    <Trash2 className="size-4" aria-hidden="true" />
                    Xóa bài viết
                  </button>
                )}
                {canReport && (
                  <button
                    type="button"
                    role="menuitem"
                    onClick={() => {
                      setMenuOpen(false)
                      onReportPost(post)
                    }}
                    className="flex w-full cursor-pointer items-center gap-2 rounded-lg px-3 py-2 text-left text-sm font-medium text-foreground transition-colors hover:bg-muted hover:text-destructive focus-visible:bg-muted focus-visible:text-destructive focus-visible:outline-none"
                  >
                    <Flag className="size-4 text-muted-foreground" aria-hidden="true" />
                    Báo cáo bài viết
                  </button>
                )}
              </div>
            </>
          )}
        </div>
      )}
    </div>
  )
}
