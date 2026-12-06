import { useState } from 'react'
import {
  AlertCircle,
  Calendar,
  Loader2,
  MessageCircle,
  Pencil,
  User,
  UserCheck,
  UserPlus,
} from 'lucide-react'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'

function formatCompactCount(value) {
  const num = Number(value) || 0
  if (num >= 1_000_000) {
    return `${(num / 1_000_000).toFixed(1).replace(/\.0$/, '')}M`
  }
  if (num >= 1_000) {
    return `${(num / 1_000).toFixed(1).replace(/\.0$/, '')}K`
  }
  return new Intl.NumberFormat('vi-VN').format(num)
}

function formatJoinedDate(value) {
  if (!value) return null
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return null
  return new Intl.DateTimeFormat('vi-VN', {
    month: 'long',
    year: 'numeric',
  }).format(date)
}

function getInitials(name) {
  if (!name) return 'S'
  const parts = name.trim().split(/\s+/)
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return (parts[0][0] + parts[parts.length - 1][0]).toUpperCase()
}

export function ProfileHeader({
  profile,
  isAuthenticated = false,
  onEditProfile,
  onFollow,
  onUnfollow,
  isFollowPending = false,
  followError = null,
  onMessage,
  isMessagePending = false,
  messageError = null,
  onOpenFollowers,
  onOpenFollowing,
}) {
  const [failedAvatarUrl, setFailedAvatarUrl] = useState(null)
  const trimmedAvatar = profile?.avatarUrl?.trim()
  const showAvatarImage = Boolean(trimmedAvatar) && failedAvatarUrl !== trimmedAvatar
  const joinedLabel = formatJoinedDate(profile?.createdAt)
  const canEditOwnProfile = Boolean(profile?.isOwnProfile && onEditProfile)
  const showOtherActions = Boolean(profile && !profile.isOwnProfile)
  const showMessageButton = showOtherActions && (!isAuthenticated || Boolean(profile?.canMessage))
  const actionError = followError || messageError

  const stats = [
    { key: 'posts', label: 'Bài đăng', value: profile?.postCount ?? 0 },
    { key: 'videos', label: 'Video', value: profile?.videoCount ?? 0 },
    {
      key: 'followers',
      label: 'Người theo dõi',
      value: profile?.followerCount ?? 0,
      onClick: onOpenFollowers,
    },
    {
      key: 'following',
      label: 'Đang theo dõi',
      value: profile?.followingCount ?? 0,
      onClick: onOpenFollowing,
    },
  ]

  return (
    <section className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-xs sm:p-6">
      <div className="flex flex-col gap-5 sm:flex-row sm:items-start sm:gap-7">
        {/* Avatar */}
        <div className="flex items-center gap-3.5 sm:block">
          <div className="relative size-20 shrink-0 overflow-hidden rounded-full border-2 border-white bg-blue-50 ring-2 ring-blue-100 shadow-xs sm:size-24">
            {showAvatarImage ? (
              <img
                src={trimmedAvatar}
                alt={profile?.fullName || 'Ảnh đại diện'}
                onError={() => setFailedAvatarUrl(trimmedAvatar)}
                className="h-full w-full object-cover"
              />
            ) : (
              <span className="flex h-full w-full items-center justify-center text-xl font-bold text-blue-600 sm:text-2xl">
                {profile?.fullName ? (
                  getInitials(profile.fullName)
                ) : (
                  <User className="size-8" aria-hidden="true" />
                )}
              </span>
            )}
          </div>

          <div className="min-w-0 sm:hidden">
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="truncate text-lg font-bold tracking-tight text-slate-900">
                {profile?.fullName}
              </h1>
              {profile?.isOwnProfile && (
                <Badge
                  variant="secondary"
                  className="rounded-full bg-blue-50 px-2 py-0.5 text-[11px] font-semibold text-blue-700"
                >
                  Bạn
                </Badge>
              )}
            </div>
            {profile?.username && (
              <p className="truncate text-sm font-medium text-slate-500">
                @{profile.username}
              </p>
            )}
          </div>
        </div>

        {/* Info & Stats */}
        <div className="min-w-0 flex-1 space-y-4">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div className="hidden min-w-0 sm:block">
              <div className="flex flex-wrap items-center gap-2.5">
                <h1 className="truncate text-2xl font-bold tracking-tight text-slate-900">
                  {profile?.fullName}
                </h1>
                {profile?.isOwnProfile && (
                  <Badge
                    variant="secondary"
                    className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700"
                  >
                    Trang của bạn
                  </Badge>
                )}
              </div>
              {profile?.username && (
                <p className="mt-0.5 text-sm font-medium text-slate-500">
                  @{profile.username}
                </p>
              )}
            </div>

            {canEditOwnProfile && (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={onEditProfile}
                className="h-9 w-full cursor-pointer gap-1.5 rounded-xl border-slate-200 font-medium text-slate-700 transition-colors hover:border-blue-200 hover:bg-blue-50 hover:text-blue-700 focus-visible:ring-2 focus-visible:ring-blue-500 sm:w-auto"
              >
                <Pencil className="size-3.5" aria-hidden="true" />
                Chỉnh sửa hồ sơ
              </Button>
            )}

            {showOtherActions && (
              <div className="flex w-full flex-wrap items-center gap-2 sm:w-auto">
                <Button
                  type="button"
                  size="sm"
                  variant={profile.followingByMe ? 'outline' : 'default'}
                  disabled={isFollowPending}
                  onClick={profile.followingByMe ? onUnfollow : onFollow}
                  aria-label={
                    profile.followingByMe
                      ? `Bỏ theo dõi ${profile.fullName}`
                      : `Theo dõi ${profile.fullName}`
                  }
                  className={`h-9 min-w-[128px] flex-1 cursor-pointer gap-1.5 rounded-xl font-semibold transition-colors focus-visible:ring-2 focus-visible:ring-blue-500 sm:flex-initial ${
                    profile.followingByMe
                      ? 'border-slate-300 bg-white text-slate-700 hover:border-red-200 hover:bg-red-50 hover:text-red-600'
                      : 'bg-blue-600 text-white hover:bg-blue-700'
                  }`}
                >
                  {isFollowPending ? (
                    <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  ) : profile.followingByMe ? (
                    <UserCheck className="size-4" aria-hidden="true" />
                  ) : (
                    <UserPlus className="size-4" aria-hidden="true" />
                  )}
                  <span>{profile.followingByMe ? 'Đang theo dõi' : 'Theo dõi'}</span>
                </Button>

                {showMessageButton && (
                  <Button
                    type="button"
                    size="sm"
                    variant="outline"
                    disabled={isMessagePending}
                    onClick={onMessage}
                    aria-label={`Nhắn tin cho ${profile.fullName}`}
                    className="h-9 flex-1 cursor-pointer gap-1.5 rounded-xl border-slate-200 bg-white font-semibold text-slate-700 transition-colors hover:border-blue-200 hover:bg-blue-50 hover:text-blue-700 focus-visible:ring-2 focus-visible:ring-blue-500 sm:flex-initial"
                  >
                    {isMessagePending ? (
                      <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                    ) : (
                      <MessageCircle className="size-4" aria-hidden="true" />
                    )}
                    <span>Nhắn tin</span>
                  </Button>
                )}
              </div>
            )}
          </div>

          {actionError && (
            <Alert variant="destructive" className="border-red-200 bg-red-50 py-2 text-red-800">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertDescription className="text-xs break-words text-current/90">
                {actionError}
              </AlertDescription>
            </Alert>
          )}

          {profile?.bio ? (
            <p className="max-w-2xl break-words whitespace-pre-line text-sm leading-relaxed text-slate-700">
              {profile.bio}
            </p>
          ) : (
            <p className="text-sm text-slate-400 italic">
              Chưa có tiểu sử giới thiệu.
            </p>
          )}

          {joinedLabel && (
            <div className="inline-flex items-center gap-1.5 text-xs text-slate-500">
              <Calendar className="size-3.5 text-slate-400" aria-hidden="true" />
              <span>Tham gia từ {joinedLabel}</span>
            </div>
          )}

          <div className="grid grid-cols-4 gap-1 border-t border-slate-100 pt-3.5 sm:max-w-lg sm:gap-4 sm:pt-4">
            {stats.map((stat) =>
              stat.onClick ? (
                <button
                  key={stat.key}
                  type="button"
                  onClick={stat.onClick}
                  className="cursor-pointer rounded-xl px-1 py-1.5 text-center transition-colors hover:bg-blue-50/70 hover:text-blue-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500 sm:px-2 sm:text-left"
                >
                  <p className="text-base font-bold text-slate-900 tabular-nums sm:text-lg">
                    {formatCompactCount(stat.value)}
                  </p>
                  <p className="truncate text-[10.5px] leading-tight font-medium text-slate-500 sm:text-xs">
                    {stat.label}
                  </p>
                </button>
              ) : (
                <div key={stat.key} className="px-1 py-1.5 text-center sm:px-2 sm:text-left">
                  <p className="text-base font-bold text-slate-900 tabular-nums sm:text-lg">
                    {formatCompactCount(stat.value)}
                  </p>
                  <p className="truncate text-[10.5px] leading-tight font-medium text-slate-500 sm:text-xs">
                    {stat.label}
                  </p>
                </div>
              ),
            )}
          </div>
        </div>
      </div>
    </section>
  )
}
