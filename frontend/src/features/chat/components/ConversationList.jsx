import { useState } from 'react'
import { AlertCircle, MessageSquare, MessageSquarePlus, Search, Store, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { formatUnreadBadgeCount } from '@/features/chat/utils/messageActions'
import { resolveParticipantDisplay } from '@/features/chat/utils/participantDisplay'

const FILTER_TABS = [
  { id: 'ALL', label: 'Tất cả' },
  { id: 'STORE', label: 'Cửa hàng' },
  { id: 'USER', label: 'Cá nhân' },
]

function formatCompactTime(value) {
  if (!value) return ''
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return ''
  const now = new Date()
  const sameDay =
    date.getFullYear() === now.getFullYear() &&
    date.getMonth() === now.getMonth() &&
    date.getDate() === now.getDate()

  if (sameDay) {
    return new Intl.DateTimeFormat('vi-VN', {
      hour: '2-digit',
      minute: '2-digit',
    }).format(date)
  }
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
  }).format(date)
}

function getInitials(name) {
  if (!name) return 'S'
  const parts = name.trim().split(/\s+/)
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

function ConversationAvatar({ url, title, isSelected }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const trimmed = url?.trim()
  const showImage = Boolean(trimmed) && failedUrl !== trimmed

  if (showImage) {
    return (
      <img
        src={trimmed}
        alt={title || 'Ảnh đại diện'}
        onError={() => setFailedUrl(trimmed)}
        className="size-10 rounded-full border border-border bg-white object-cover"
      />
    )
  }

  return (
    <span
      className={`flex size-10 items-center justify-center rounded-full text-xs font-bold ${
        isSelected
          ? 'bg-blue-600 text-white'
          : 'bg-blue-50 text-blue-600'
      }`}
    >
      {getInitials(title)}
    </span>
  )
}

export function ConversationList({
  conversations,
  currentUserId,
  selectedId,
  searchQuery,
  onSearchChange,
  onSelect,
  canCreateNew = false,
  onNewConversation,
  isLoading,
  isError,
  errorMessage,
  onRetry,
  hasMore,
  isFetchingMore,
  onLoadMore,
}) {
  const [activeFilter, setActiveFilter] = useState('ALL')
  const normalizedQuery = searchQuery.trim().toLowerCase()

  const filtered = conversations.filter((conv) => {
    const { counterpartyName, isStoreCounterparty } = resolveParticipantDisplay(
      conv,
      currentUserId,
    )
    if (activeFilter === 'STORE' && !isStoreCounterparty) return false
    if (activeFilter === 'USER' && isStoreCounterparty) return false
    if (!normalizedQuery) return true
    return (
      counterpartyName?.toLowerCase().includes(normalizedQuery) ||
      conv.lastMessageContent?.toLowerCase().includes(normalizedQuery)
    )
  })

  return (
    <div className="flex h-full min-h-0 flex-col bg-card">
      <div className="shrink-0 space-y-2.5 border-b border-border/70 px-3.5 py-3">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <h1 className="text-base font-bold tracking-tight text-foreground">
              Hộp thoại
            </h1>
            <span className="rounded-full bg-muted px-2 py-0.5 text-[11px] font-semibold text-muted-foreground tabular-nums">
              {conversations.length}
            </span>
          </div>

          {canCreateNew && (
            <Button
              type="button"
              size="sm"
              variant="outline"
              onClick={onNewConversation}
              className="h-8 cursor-pointer gap-1.5 rounded-lg px-2.5 text-xs"
            >
              <MessageSquarePlus className="size-3.5 text-blue-600" aria-hidden="true" />
              <span>Mới</span>
            </Button>
          )}
        </div>

        <div className="relative">
          <Search
            className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
            aria-hidden="true"
          />
          <Input
            value={searchQuery}
            onChange={(e) => onSearchChange(e.target.value)}
            placeholder="Tìm theo cửa hàng, khách hàng..."
            aria-label="Tìm kiếm hội thoại"
            className="h-9 rounded-xl bg-muted/40 pl-9 pr-8 text-sm"
          />
          {searchQuery && (
            <button
              type="button"
              onClick={() => onSearchChange('')}
              aria-label="Xóa tìm kiếm"
              className="absolute top-1/2 right-2.5 -translate-y-1/2 text-muted-foreground hover:text-foreground"
            >
              <X className="size-3.5" aria-hidden="true" />
            </button>
          )}
        </div>

        <div className="flex items-center gap-1.5" role="tablist" aria-label="Lọc hội thoại">
          {FILTER_TABS.map((tab) => {
            const isTabActive = activeFilter === tab.id
            return (
              <button
                key={tab.id}
                type="button"
                role="tab"
                aria-selected={isTabActive}
                onClick={() => setActiveFilter(tab.id)}
                className={`cursor-pointer rounded-full px-3 py-1 text-xs font-medium transition-colors ${
                  isTabActive
                    ? 'bg-blue-600 text-white shadow-2xs'
                    : 'bg-muted/70 text-muted-foreground hover:bg-muted hover:text-foreground'
                }`}
              >
                {tab.label}
              </button>
            )
          })}
        </div>
      </div>

      <div className="flex-1 overflow-y-auto p-2">
        {isLoading ? (
          <div className="space-y-2 p-1">
            {[1, 2, 3, 4].map((item) => (
              <div
                key={item}
                className="flex items-center gap-3 rounded-xl p-2.5"
              >
                <Skeleton className="size-10 shrink-0 rounded-full" />
                <div className="min-w-0 flex-1 space-y-2">
                  <Skeleton className="h-4 w-32" />
                  <Skeleton className="h-3 w-44" />
                </div>
              </div>
            ))}
          </div>
        ) : isError ? (
          <div className="p-2">
            <Alert
              variant="destructive"
              className="border-red-200 bg-red-50 text-red-800"
            >
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription className="space-y-2 text-xs text-current/90">
                <p>{errorMessage || 'Không thể tải danh sách hội thoại.'}</p>
                <Button
                  type="button"
                  size="sm"
                  variant="outline"
                  onClick={onRetry}
                  className="h-7 cursor-pointer bg-white text-xs"
                >
                  Thử lại
                </Button>
              </AlertDescription>
            </Alert>
          </div>
        ) : filtered.length === 0 ? (
          <div className="flex flex-col items-center justify-center gap-2 px-4 py-12 text-center">
            <span className="flex size-11 items-center justify-center rounded-full bg-blue-50 text-blue-600">
              <MessageSquare className="size-5" aria-hidden="true" />
            </span>
            <p className="text-sm font-medium text-foreground">
              {normalizedQuery || activeFilter !== 'ALL'
                ? 'Không tìm thấy hội thoại phù hợp'
                : 'Chưa có cuộc trò chuyện nào'}
            </p>
            <p className="max-w-xs text-xs text-muted-foreground">
              {normalizedQuery || activeFilter !== 'ALL'
                ? 'Thử nhập từ khóa khác hoặc chuyển bộ lọc.'
                : 'Hãy chọn một cửa hàng ở trang sản phẩm để bắt đầu trao đổi với người bán.'}
            </p>
          </div>
        ) : (
          <div className="space-y-0.5">
            {filtered.map((conv) => {
              const isSelected = String(conv.id) === String(selectedId)
              const {
                counterpartyName: title,
                counterpartyAvatarUrl: avatarUrl,
                counterpartyRoleLabel,
                isStoreCounterparty,
              } = resolveParticipantDisplay(conv, currentUserId)
              const timeLabel = formatCompactTime(conv.lastMessageAt || conv.updatedAt)
              const unreadCount = Number(conv.unreadCount) || 0
              const unreadBadge = formatUnreadBadgeCount(unreadCount)
              const hasUnread = unreadCount > 0
              const isAdminCounterparty =
                !isStoreCounterparty &&
                Boolean(counterpartyRoleLabel?.toLowerCase().includes('admin'))

              return (
                <button
                  key={conv.id}
                  type="button"
                  onClick={() => onSelect(conv)}
                  className={`flex w-full cursor-pointer items-center gap-3 rounded-xl border-l-2 px-3 py-2.5 text-left transition-colors ${
                    isSelected
                      ? 'border-l-blue-600 bg-blue-50/80'
                      : hasUnread
                        ? 'border-l-transparent bg-blue-50/30 hover:bg-muted/60'
                        : 'border-l-transparent bg-transparent hover:bg-muted/60'
                  }`}
                >
                  <div className="relative size-10 shrink-0">
                    <ConversationAvatar
                      url={avatarUrl}
                      title={title}
                      isSelected={isSelected}
                    />
                  </div>

                  <div className="min-w-0 flex-1 space-y-1">
                    <div className="flex items-center justify-between gap-2">
                      <div className="flex min-w-0 items-center gap-1.5">
                        <p
                          className={`truncate text-sm text-foreground ${
                            hasUnread ? 'font-semibold' : 'font-medium'
                          }`}
                        >
                          {title}
                        </p>
                        {isStoreCounterparty && (
                          <span className="inline-flex shrink-0 items-center gap-0.5 rounded bg-amber-50 px-1.5 py-0.5 text-[10px] font-semibold text-amber-700">
                            <Store className="size-2.5" aria-hidden="true" />
                            Shop
                          </span>
                        )}
                        {isAdminCounterparty && (
                          <span className="inline-flex shrink-0 items-center rounded bg-indigo-50 px-1.5 py-0.5 text-[10px] font-semibold text-indigo-700">
                            Admin
                          </span>
                        )}
                      </div>
                      <span
                        className={`shrink-0 text-[11px] tabular-nums ${
                          hasUnread
                            ? 'font-semibold text-blue-600'
                            : 'text-muted-foreground'
                        }`}
                      >
                        {timeLabel}
                      </span>
                    </div>

                    <div className="flex items-center justify-between gap-2">
                      <p
                        className={`min-w-0 flex-1 truncate text-xs ${
                          hasUnread
                            ? 'font-medium text-foreground'
                            : 'text-muted-foreground'
                        }`}
                      >
                        {conv.lastMessageContent || 'Bắt đầu cuộc trò chuyện'}
                      </p>
                      {unreadBadge && (
                        <span
                          aria-label={`${unreadCount} tin nhắn chưa đọc`}
                          className="inline-flex min-w-[1.25rem] shrink-0 items-center justify-center rounded-full bg-blue-600 px-1.5 py-0.5 text-[10px] font-bold leading-none text-white tabular-nums"
                        >
                          {unreadBadge}
                        </span>
                      )}
                    </div>
                  </div>
                </button>
              )
            })}

            {hasMore && !normalizedQuery && activeFilter === 'ALL' && (
              <div className="pt-2 text-center">
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  disabled={isFetchingMore}
                  onClick={onLoadMore}
                  className="w-full cursor-pointer text-xs text-blue-600"
                >
                  {isFetchingMore ? 'Đang tải thêm...' : 'Tải thêm hội thoại'}
                </Button>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  )
}
