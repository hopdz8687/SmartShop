import { useState } from 'react'
import { Calendar, Pencil, User } from 'lucide-react'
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

export function ProfileHeader({ profile, onEditProfile }) {
  const [failedAvatarUrl, setFailedAvatarUrl] = useState(null)
  const trimmedAvatar = profile?.avatarUrl?.trim()
  const showAvatarImage = Boolean(trimmedAvatar) && failedAvatarUrl !== trimmedAvatar
  const joinedLabel = formatJoinedDate(profile?.createdAt)
  const canEditOwnProfile = Boolean(profile?.isOwnProfile && onEditProfile)

  const stats = [
    { label: 'Bài đăng', value: profile?.postCount ?? 0 },
    { label: 'Video', value: profile?.videoCount ?? 0 },
    { label: 'Người theo dõi', value: profile?.followerCount ?? 0 },
    { label: 'Đang theo dõi', value: profile?.followingCount ?? 0 },
  ]

  return (
    <section className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-xs sm:p-6">
      <div className="flex flex-col gap-5 sm:flex-row sm:items-start sm:gap-7">
        {/* Avatar */}
        <div className="flex items-center gap-4 sm:block">
          <div className="relative size-20 shrink-0 overflow-hidden rounded-full border-2 border-blue-100 bg-blue-50 shadow-xs sm:size-24">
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
                className="w-full cursor-pointer gap-1.5 rounded-xl border-slate-200 font-medium text-slate-700 hover:border-blue-200 hover:bg-blue-50 hover:text-blue-700 sm:w-auto"
              >
                <Pencil className="size-3.5" aria-hidden="true" />
                Chỉnh sửa hồ sơ
              </Button>
            )}
          </div>

          {profile?.bio ? (
            <p className="max-w-2xl whitespace-pre-line text-sm leading-relaxed text-slate-700">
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

          <div className="grid grid-cols-4 gap-2 border-t border-slate-100 pt-4 sm:max-w-lg sm:gap-4">
            {stats.map((stat) => (
              <div key={stat.label} className="text-center sm:text-left">
                <p className="text-base font-bold text-slate-900 tabular-nums sm:text-lg">
                  {formatCompactCount(stat.value)}
                </p>
                <p className="truncate text-[11px] font-medium text-slate-500 sm:text-xs">
                  {stat.label}
                </p>
              </div>
            ))}
          </div>
        </div>
      </div>
    </section>
  )
}
