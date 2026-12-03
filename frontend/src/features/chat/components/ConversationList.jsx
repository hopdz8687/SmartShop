import { useState } from 'react'
import { AlertCircle, MessageSquare, MessageSquarePlus, Search, Store, User, X } from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'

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
          ? 'bg-primary text-primary-foreground'
          : 'bg-secondary text-primary'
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
  const normalizedQuery = searchQuery.trim().toLowerCase()
  const filtered = conversations.filter((conv) => {
    if (!normalizedQuery) return true
    const isCustomerSide = conv.customerId === currentUserId
    const displayName =
      conv.counterparty?.displayName ||
      (isCustomerSide ? conv.storeName : conv.customerName)
    return (
      displayName?.toLowerCase().includes(normalizedQuery) ||
      conv.storeName?.toLowerCase().includes(normalizedQuery) ||
      conv.lastMessageContent?.toLowerCase().includes(normalizedQuery)
    )
  })

  return (
    <div className="flex h-full flex-col bg-card">
      <div className="space-y-3 border-b border-border/70 p-4">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-2">
            <span className="flex size-8 items-center justify-center rounded-lg bg-secondary text-primary">
              <MessageSquare className="size-4" aria-hidden="true" />
            </span>
            <div>
              <h1 className="text-base font-bold text-foreground">Hộp thoại</h1>
              <p className="text-[11px] text-muted-foreground tabular-nums">
                {conversations.length} cuộc trò chuyện
              </p>
            </div>
          </div>
          {canCreateNew && (
            <Button
              type="button"
              size="sm"
              variant="outline"
              onClick={onNewConversation}
              className="h-8 cursor-pointer gap-1.5 px-2.5 text-xs"
            >
              <MessageSquarePlus className="size-3.5 text-primary" aria-hidden="true" />
              <span className="hidden sm:inline">Cuộc trò chuyện mới</span>
              <span className="sm:hidden">Mới</span>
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
            className="h-9 bg-background pl-9 pr-8 text-sm"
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
      </div>

      <div className="flex-1 overflow-y-auto p-2.5">
        {isLoading ? (
          <div className="space-y-2 p-1">
            {[1, 2, 3, 4].map((item) => (
              <div
                key={item}
                className="flex items-center gap-3 rounded-xl border border-border/50 p-3"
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
            <span className="flex size-11 items-center justify-center rounded-full bg-secondary text-primary">
              <MessageSquare className="size-5" aria-hidden="true" />
            </span>
            <p className="text-sm font-medium text-foreground">
              {normalizedQuery
                ? 'Không tìm thấy hội thoại phù hợp'
                : 'Chưa có cuộc trò chuyện nào'}
            </p>
            <p className="max-w-xs text-xs text-muted-foreground">
              {normalizedQuery
                ? 'Thử nhập từ khóa khác hoặc xóa bộ lọc.'
                : 'Hãy chọn một cửa hàng ở trang sản phẩm để bắt đầu trao đổi với người bán.'}
            </p>
          </div>
        ) : (
          <div className="space-y-1.5">
            {filtered.map((conv) => {
              const isSelected = String(conv.id) === String(selectedId)
              const hasParticipantModel = Boolean(conv.counterparty || conv.myParticipant)
              const isCustomerSide = conv.customerId === currentUserId
              const isStoreCounterparty = conv.counterparty
                ? conv.counterparty.identityType === 'STORE'
                : isCustomerSide
              const title =
                conv.counterparty?.displayName ||
                (!hasParticipantModel
                  ? isCustomerSide
                    ? conv.storeName
                    : conv.customerName
                  : null) ||
                'Cuộc trò chuyện'
              const avatarUrl = conv.counterparty
                ? conv.counterparty.avatarUrl
                : !hasParticipantModel
                  ? isCustomerSide
                    ? conv.storeLogoUrl
                    : conv.customerAvatarUrl
                  : null
              const counterpartyIdentityLabel =
                conv.counterparty?.identityLabel ||
                (isStoreCounterparty ? 'Cửa hàng' : 'Cá nhân')
              const counterpartyRoleLabel = conv.counterparty?.roleLabel || null
              const myIdentityType = conv.myParticipant
                ? conv.myParticipant.identityType
                : isCustomerSide
                  ? 'USER'
                  : 'STORE'
              const myIdentityLabel =
                conv.myParticipant?.identityLabel ||
                (myIdentityType === 'STORE' ? 'Cửa hàng' : 'Cá nhân')
              const timeLabel = formatCompactTime(conv.lastMessageAt || conv.updatedAt)

              return (
                <button
                  key={conv.id}
                  type="button"
                  onClick={() => onSelect(conv)}
                  className={`flex w-full cursor-pointer items-center gap-3 rounded-xl border p-3 text-left transition-all ${
                    isSelected
                      ? 'border-primary/45 bg-secondary/55 shadow-xs'
                      : 'border-transparent bg-transparent hover:border-border/70 hover:bg-muted/50'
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
                    <div className="flex items-baseline justify-between gap-2">
                      <p className="truncate text-sm font-semibold text-foreground">
                        {title}
                      </p>
                      <span className="shrink-0 text-[11px] text-muted-foreground tabular-nums">
                        {timeLabel}
                      </span>
                    </div>

                    <div className="flex flex-wrap items-center gap-1 text-[10px]">
                      <span className="inline-flex shrink-0 items-center gap-0.5 rounded bg-muted px-1.5 py-0.5 font-medium text-foreground/80">
                        {isStoreCounterparty ? (
                          <Store className="size-2.5" aria-hidden="true" />
                        ) : (
                          <User className="size-2.5" aria-hidden="true" />
                        )}
                        {counterpartyIdentityLabel}
                      </span>
                      {counterpartyRoleLabel && (
                        <span className="inline-flex shrink-0 items-center rounded border border-border/70 bg-background px-1.5 py-0.5 font-medium text-muted-foreground">
                          {counterpartyRoleLabel}
                        </span>
                      )}
                      <span
                        className={`inline-flex shrink-0 items-center rounded px-1.5 py-0.5 font-medium ${
                          myIdentityType === 'STORE'
                            ? 'bg-primary/10 text-primary'
                            : 'bg-muted/70 text-muted-foreground'
                        }`}
                      >
                        Bạn: {myIdentityLabel}
                      </span>
                    </div>

                    <p className="truncate text-xs text-muted-foreground">
                      {conv.lastMessageContent || 'Bắt đầu cuộc trò chuyện'}
                    </p>
                  </div>
                </button>
              )
            })}

            {hasMore && !normalizedQuery && (
              <div className="pt-2 text-center">
                <Button
                  type="button"
                  variant="ghost"
                  size="sm"
                  disabled={isFetchingMore}
                  onClick={onLoadMore}
                  className="w-full cursor-pointer text-xs text-primary"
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
