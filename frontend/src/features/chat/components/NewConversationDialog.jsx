import { useEffect, useRef, useState } from 'react'
import {
  AlertCircle,
  Check,
  Loader2,
  MessageSquarePlus,
  Search,
  Store,
  User,
  X,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import {
  useChatTargetsQuery,
  useOpenConversationMutation,
} from '@/features/chat/hooks/useChat'

const TARGET_TYPE_FILTERS = [
  { value: 'ALL', label: 'Tất cả' },
  { value: 'USER', label: 'Người dùng' },
  { value: 'STORE', label: 'Cửa hàng' },
]

function TargetAvatar({ url, name, isStore }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const trimmed = url?.trim()
  const showImage = Boolean(trimmed) && failedUrl !== trimmed

  if (showImage) {
    return (
      <img
        src={trimmed}
        alt={name || 'Ảnh đại diện'}
        onError={() => setFailedUrl(trimmed)}
        className="size-10 shrink-0 rounded-full border border-border bg-white object-cover"
      />
    )
  }

  return (
    <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-secondary text-primary">
      {isStore ? (
        <Store className="size-4" aria-hidden="true" />
      ) : (
        <User className="size-4" aria-hidden="true" />
      )}
    </span>
  )
}

function NewConversationDialogBody({ onClose, onConversationOpened }) {
  const [keyword, setKeyword] = useState('')
  const [debouncedKeyword, setDebouncedKeyword] = useState('')
  const [targetType, setTargetType] = useState('ALL')
  const [selectedTarget, setSelectedTarget] = useState(null)
  const [submitError, setSubmitError] = useState(null)
  const inFlightRef = useRef(false)

  const openMutation = useOpenConversationMutation()

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedKeyword(keyword.trim())
    }, 250)
    return () => clearTimeout(timer)
  }, [keyword])

  useEffect(() => {
    const handleKeyDown = (event) => {
      if (event.key === 'Escape' && !openMutation.isPending) {
        onClose?.()
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [openMutation.isPending, onClose])

  const targetsQuery = useChatTargetsQuery({
    keyword: debouncedKeyword,
    type: targetType,
    senderIdentityType: 'USER',
    page: 0,
    size: 20,
    enabled: true,
  })

  const targets = targetsQuery.data?.data?.content || []

  const handleStartConversation = () => {
    if (!selectedTarget || inFlightRef.current || openMutation.isPending) return
    inFlightRef.current = true
    setSubmitError(null)

    openMutation.mutate(
      {
        senderIdentityType: 'USER',
        targetIdentityType: selectedTarget.identityType,
        targetId: selectedTarget.targetId,
      },
      {
        onSuccess: (res) => {
          inFlightRef.current = false
          if (res?.data) {
            onConversationOpened?.(res.data)
          } else {
            setSubmitError('Không nhận được thông tin cuộc trò chuyện từ máy chủ.')
          }
        },
        onError: (err) => {
          inFlightRef.current = false
          setSubmitError(err?.message || 'Không thể tạo cuộc trò chuyện. Vui lòng thử lại.')
        },
      },
    )
  }

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="new-conversation-title"
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-4 backdrop-blur-xs"
      onClick={() => !openMutation.isPending && onClose?.()}
    >
      <div
        className="flex max-h-[88dvh] w-full max-w-lg flex-col overflow-hidden rounded-2xl border border-border bg-card text-card-foreground shadow-2xl"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Header */}
        <div className="flex items-center justify-between gap-2 border-b border-border px-5 py-4">
          <div className="flex items-center gap-2.5">
            <span className="flex size-8 items-center justify-center rounded-lg bg-secondary text-primary">
              <MessageSquarePlus className="size-4" aria-hidden="true" />
            </span>
            <div>
              <h2 id="new-conversation-title" className="text-base font-bold tracking-tight">
                Cuộc trò chuyện mới
              </h2>
              <p className="text-xs text-muted-foreground">
                Tìm kiếm người dùng hoặc cửa hàng để bắt đầu trò chuyện
              </p>
            </div>
          </div>
          <Button
            type="button"
            variant="ghost"
            size="icon"
            aria-label="Đóng hộp thoại"
            disabled={openMutation.isPending}
            onClick={onClose}
            className="size-9 cursor-pointer rounded-full"
          >
            <X className="size-4" aria-hidden="true" />
          </Button>
        </div>

        {/* Search & Filter */}
        <div className="space-y-3 border-b border-border/70 px-5 py-3.5">
          <div className="relative">
            <Search
              className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground"
              aria-hidden="true"
            />
            <Input
              value={keyword}
              onChange={(e) => {
                setKeyword(e.target.value)
                setSubmitError(null)
              }}
              placeholder="Tìm theo tên người dùng hoặc tên cửa hàng..."
              aria-label="Tìm kiếm đối tượng trò chuyện"
              autoFocus
              className="h-9 bg-background pl-9 pr-8 text-sm"
            />
            {keyword && (
              <button
                type="button"
                onClick={() => setKeyword('')}
                aria-label="Xóa từ khóa"
                className="absolute top-1/2 right-2.5 -translate-y-1/2 cursor-pointer text-muted-foreground hover:text-foreground"
              >
                <X className="size-3.5" aria-hidden="true" />
              </button>
            )}
          </div>

          <div className="flex flex-wrap gap-1.5" role="tablist" aria-label="Lọc theo loại đối tượng">
            {TARGET_TYPE_FILTERS.map((filter) => {
              const active = targetType === filter.value
              return (
                <button
                  key={filter.value}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  onClick={() => {
                    setTargetType(filter.value)
                    setSubmitError(null)
                  }}
                  className={`cursor-pointer rounded-full px-3 py-1 text-xs font-medium transition-colors ${
                    active
                      ? 'bg-primary text-primary-foreground'
                      : 'bg-muted text-muted-foreground hover:bg-muted/80 hover:text-foreground'
                  }`}
                >
                  {filter.label}
                </button>
              )
            })}
          </div>
        </div>

        {/* Target Results */}
        <div className="min-h-[220px] flex-1 overflow-y-auto px-3 py-2.5">
          {targetsQuery.isLoading ? (
            <div className="space-y-2 p-2">
              {[1, 2, 3, 4].map((idx) => (
                <div key={idx} className="flex items-center gap-3 rounded-xl p-2.5">
                  <Skeleton className="size-10 shrink-0 rounded-full" />
                  <div className="min-w-0 flex-1 space-y-1.5">
                    <Skeleton className="h-4 w-36" />
                    <Skeleton className="h-3 w-24" />
                  </div>
                </div>
              ))}
            </div>
          ) : targetsQuery.isError ? (
            <div className="p-2">
              <Alert variant="destructive">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertDescription className="flex flex-wrap items-center justify-between gap-2 text-xs">
                  <span>
                    {targetsQuery.error?.message || 'Không thể tải danh sách đối tượng.'}
                  </span>
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    onClick={() => targetsQuery.refetch()}
                    className="h-7 cursor-pointer bg-white text-xs"
                  >
                    Thử lại
                  </Button>
                </AlertDescription>
              </Alert>
            </div>
          ) : targets.length === 0 ? (
            <div className="flex flex-col items-center justify-center gap-1.5 py-12 text-center">
              <p className="text-sm font-medium text-foreground">
                Không tìm thấy đối tượng phù hợp
              </p>
              <p className="max-w-xs text-xs text-muted-foreground">
                Thử nhập tên khác hoặc chuyển bộ lọc giữa Người dùng và Cửa hàng.
              </p>
            </div>
          ) : (
            <div className="space-y-1">
              {targets.map((target) => {
                const isStore = target.identityType === 'STORE'
                const isSelected =
                  selectedTarget?.identityType === target.identityType &&
                  String(selectedTarget?.targetId) === String(target.targetId)

                return (
                  <button
                    key={`${target.identityType}-${target.targetId}`}
                    type="button"
                    onClick={() => {
                      setSelectedTarget(target)
                      setSubmitError(null)
                    }}
                    className={`flex w-full cursor-pointer items-center gap-3 rounded-xl border p-2.5 text-left transition-all ${
                      isSelected
                        ? 'border-primary/50 bg-secondary/60 shadow-2xs'
                        : 'border-transparent hover:border-border/70 hover:bg-muted/50'
                    }`}
                  >
                    <TargetAvatar
                      url={target.avatarUrl}
                      name={target.displayName}
                      isStore={isStore}
                    />
                    <div className="min-w-0 flex-1">
                      <p className="truncate text-sm font-semibold text-foreground">
                        {target.displayName}
                      </p>
                      <div className="mt-1 flex flex-wrap items-center gap-1.5">
                        <Badge
                          variant={isStore ? 'default' : 'secondary'}
                          className="h-5 px-1.5 text-[10px]"
                        >
                          {target.identityLabel || (isStore ? 'Cửa hàng' : 'Cá nhân')}
                        </Badge>
                        {target.roleLabel && (
                          <Badge variant="outline" className="h-5 px-1.5 text-[10px]">
                            {target.roleLabel}
                          </Badge>
                        )}
                      </div>
                    </div>
                    {isSelected && (
                      <span className="flex size-6 shrink-0 items-center justify-center rounded-full bg-primary text-primary-foreground">
                        <Check className="size-3.5" aria-hidden="true" />
                      </span>
                    )}
                  </button>
                )
              })}
            </div>
          )}
        </div>

        {/* Footer */}
        <div className="space-y-3 border-t border-border bg-muted/20 px-5 py-3.5">
          {submitError && (
            <Alert variant="destructive">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription className="text-xs">{submitError}</AlertDescription>
            </Alert>
          )}

          <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
            <Button
              type="button"
              variant="outline"
              disabled={openMutation.isPending}
              onClick={onClose}
              className="cursor-pointer"
            >
              Hủy
            </Button>
            <Button
              type="button"
              disabled={!selectedTarget || openMutation.isPending}
              onClick={handleStartConversation}
              className="cursor-pointer"
            >
              {openMutation.isPending ? (
                <>
                  <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  Đang mở...
                </>
              ) : (
                'Bắt đầu trò chuyện'
              )}
            </Button>
          </div>
        </div>
      </div>
    </div>
  )
}

export function NewConversationDialog({ open, onClose, onConversationOpened }) {
  if (!open) return null
  return (
    <NewConversationDialogBody
      onClose={onClose}
      onConversationOpened={onConversationOpened}
    />
  )
}
