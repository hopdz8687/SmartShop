import { useEffect, useMemo, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  AlertCircle,
  Loader2,
  RefreshCw,
  User,
  UserCheck,
  UserPlus,
  Users,
  X,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Skeleton } from '@/components/ui/skeleton'
import {
  useFollowersInfiniteQuery,
  useFollowingInfiniteQuery,
  useFollowUserMutation,
  useUnfollowUserMutation,
} from '@/features/profile/hooks/useProfile'
import { useAuth } from '@/hooks/useAuth'

function getInitials(name) {
  if (!name) return 'S'
  const parts = name.trim().split(/\s+/)
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

function FollowItemAvatar({ url, name }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const trimmed = url?.trim()
  const showImage = Boolean(trimmed) && failedUrl !== trimmed

  if (showImage) {
    return (
      <img
        src={trimmed}
        alt={name || 'Ảnh đại diện'}
        onError={() => setFailedUrl(trimmed)}
        className="size-10 shrink-0 rounded-full border border-slate-200 bg-white object-cover"
      />
    )
  }

  return (
    <span className="flex size-10 shrink-0 items-center justify-center rounded-full bg-blue-50 text-xs font-bold text-blue-600">
      {name ? getInitials(name) : <User className="size-4" aria-hidden="true" />}
    </span>
  )
}

export function FollowListDialog({
  open,
  type,
  userId,
  profileName,
  onClose,
  onRequireAuth,
}) {
  if (!open || !userId || (type !== 'followers' && type !== 'following')) {
    return null
  }

  return (
    <FollowListDialogBody
      key={`${userId}-${type}`}
      type={type}
      userId={userId}
      profileName={profileName}
      onClose={onClose}
      onRequireAuth={onRequireAuth}
    />
  )
}

function FollowListDialogBody({
  type,
  userId,
  profileName,
  onClose,
  onRequireAuth,
}) {
  const { isAuthenticated, user } = useAuth()
  const onCloseRef = useRef(onClose)
  const [pendingTargetId, setPendingTargetId] = useState(null)
  const [actionError, setActionError] = useState(null)

  useEffect(() => {
    onCloseRef.current = onClose
  }, [onClose])

  useEffect(() => {
    const prevOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        onCloseRef.current?.()
      }
    }
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.body.style.overflow = prevOverflow
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [])

  const isFollowers = type === 'followers'
  const followersQuery = useFollowersInfiniteQuery(userId, {
    size: 20,
    enabled: isFollowers,
  })
  const followingQuery = useFollowingInfiniteQuery(userId, {
    size: 20,
    enabled: !isFollowers,
  })
  const activeQuery = isFollowers ? followersQuery : followingQuery

  const followMutation = useFollowUserMutation(userId)
  const unfollowMutation = useUnfollowUserMutation(userId)

  const items = useMemo(() => {
    const pages = activeQuery.data?.pages || []
    const seen = new Set()
    const list = []
    for (const page of pages) {
      for (const item of page?.content || []) {
        if (item?.id != null && !seen.has(item.id)) {
          seen.add(item.id)
          list.push(item)
        }
      }
    }
    return list
  }, [activeQuery.data])

  const handleToggleFollow = (item) => {
    if (!isAuthenticated) {
      onRequireAuth?.('theo dõi người dùng này')
      return
    }
    if (!item?.id || pendingTargetId != null) return
    setActionError(null)
    setPendingTargetId(item.id)

    const mutation = item.followingByMe ? unfollowMutation : followMutation
    mutation.mutate(item.id, {
      onError: (err) => {
        setActionError(
          err?.message || 'Không thể cập nhật trạng thái theo dõi. Vui lòng thử lại.',
        )
      },
      onSettled: () => {
        setPendingTargetId(null)
      },
    })
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-end justify-center bg-slate-900/50 p-0 backdrop-blur-[1px] sm:items-center sm:p-4"
      onClick={onClose}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-labelledby="follow-list-dialog-title"
        onClick={(e) => e.stopPropagation()}
        className="flex max-h-[85dvh] w-full flex-col overflow-hidden rounded-t-2xl bg-white shadow-2xl sm:max-w-md sm:rounded-2xl"
      >
        {/* Header */}
        <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3.5 sm:px-5">
          <div className="min-w-0">
            <h2
              id="follow-list-dialog-title"
              className="text-base font-bold text-slate-900"
            >
              {isFollowers ? 'Người theo dõi' : 'Đang theo dõi'}
            </h2>
            {profileName && (
              <p className="truncate text-xs text-slate-500">{profileName}</p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng danh sách"
            className="flex size-8 shrink-0 cursor-pointer items-center justify-center rounded-full text-slate-500 hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500"
          >
            <X className="size-4" aria-hidden="true" />
          </button>
        </div>

        {/* Scrollable Body */}
        <div className="flex-1 overflow-y-auto p-3 sm:p-4">
          {actionError && (
            <Alert variant="destructive" className="mb-3 border-red-200 bg-red-50 py-2 text-red-800">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription className="text-xs text-current/90">
                {actionError}
              </AlertDescription>
            </Alert>
          )}

          {activeQuery.isLoading ? (
            <div className="space-y-3">
              {[1, 2, 3, 4, 5].map((idx) => (
                <div key={idx} className="flex items-center gap-3">
                  <Skeleton className="size-10 shrink-0 rounded-full" />
                  <div className="min-w-0 flex-1 space-y-1.5">
                    <Skeleton className="h-3.5 w-32" />
                    <Skeleton className="h-3 w-20" />
                  </div>
                  <Skeleton className="h-8 w-24 rounded-xl" />
                </div>
              ))}
            </div>
          ) : activeQuery.isError ? (
            <Alert variant="destructive">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription className="flex flex-col gap-3 text-xs">
                <span>
                  {activeQuery.error?.message ||
                    'Không thể tải danh sách. Vui lòng thử lại.'}
                </span>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => activeQuery.refetch()}
                  className="w-fit cursor-pointer bg-white"
                >
                  <RefreshCw className="size-3.5" aria-hidden="true" />
                  Thử lại
                </Button>
              </AlertDescription>
            </Alert>
          ) : items.length === 0 ? (
            <div className="flex flex-col items-center justify-center gap-2 py-12 text-center">
              <span className="flex size-12 items-center justify-center rounded-full bg-slate-100 text-slate-500">
                <Users className="size-6" aria-hidden="true" />
              </span>
              <p className="text-sm font-medium text-slate-800">
                {isFollowers
                  ? 'Chưa có người theo dõi nào.'
                  : 'Chưa theo dõi tài khoản nào.'}
              </p>
            </div>
          ) : (
            <div className="space-y-1.5">
              {items.map((item) => {
                const isSelf =
                  Boolean(item.isOwnProfile) ||
                  (user?.id != null && String(item.id) === String(user.id))
                const isItemPending = pendingTargetId === item.id

                return (
                  <div
                    key={item.id}
                    className="flex items-center justify-between gap-3 rounded-xl px-2 py-2 transition-colors hover:bg-slate-50"
                  >
                    <Link
                      to={`/users/${item.id}`}
                      onClick={onClose}
                      className="flex min-w-0 flex-1 items-center gap-3 rounded-lg focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500"
                    >
                      <FollowItemAvatar url={item.avatarUrl} name={item.fullName} />
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-sm font-semibold text-slate-900 hover:text-blue-600">
                          {item.fullName}
                        </p>
                        {item.username && (
                          <p className="truncate text-xs text-slate-500">
                            @{item.username}
                          </p>
                        )}
                      </div>
                    </Link>

                    {!isSelf && (
                      <Button
                        type="button"
                        size="sm"
                        variant={item.followingByMe ? 'outline' : 'default'}
                        disabled={pendingTargetId != null}
                        onClick={() => handleToggleFollow(item)}
                        className={`h-8 min-w-[100px] shrink-0 cursor-pointer gap-1 rounded-xl px-2.5 text-xs font-semibold sm:min-w-[108px] ${
                          item.followingByMe
                            ? 'border-slate-300 bg-white text-slate-700 hover:border-red-200 hover:bg-red-50 hover:text-red-600'
                            : 'bg-blue-600 text-white hover:bg-blue-700'
                        }`}
                      >
                        {isItemPending ? (
                          <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                        ) : item.followingByMe ? (
                          <UserCheck className="size-3.5" aria-hidden="true" />
                        ) : (
                          <UserPlus className="size-3.5" aria-hidden="true" />
                        )}
                        <span>{item.followingByMe ? 'Đang theo dõi' : 'Theo dõi'}</span>
                      </Button>
                    )}
                  </div>
                )
              })}

              {activeQuery.hasNextPage && (
                <div className="flex justify-center pt-3">
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={activeQuery.isFetchingNextPage}
                    onClick={() => {
                      if (!activeQuery.isFetchingNextPage) {
                        activeQuery.fetchNextPage()
                      }
                    }}
                    className="w-full cursor-pointer rounded-xl text-xs"
                  >
                    {activeQuery.isFetchingNextPage ? (
                      <>
                        <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                        Đang tải thêm...
                      </>
                    ) : (
                      'Xem thêm'
                    )}
                  </Button>
                </div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
