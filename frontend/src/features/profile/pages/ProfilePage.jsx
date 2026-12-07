import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { AlertCircle, ArrowLeft, Film, LayoutGrid, UserX } from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { useOpenConversationMutation } from '@/features/chat/hooks/useChat'
import { EditProfileDialog } from '@/features/profile/components/EditProfileDialog'
import { FollowListDialog } from '@/features/profile/components/FollowListDialog'
import { ProfileHeader } from '@/features/profile/components/ProfileHeader'
import { ProfilePostsTab } from '@/features/profile/components/ProfilePostsTab'
import { ProfileVideosTab } from '@/features/profile/components/ProfileVideosTab'
import { StoreProfileCard } from '@/features/profile/components/StoreProfileCard'
import {
  useFollowUserMutation,
  usePublicProfileQuery,
  useUnfollowUserMutation,
} from '@/features/profile/hooks/useProfile'
import { GuestLoginPromptDialog } from '@/features/video/components/GuestLoginPromptDialog'
import { useAuth } from '@/hooks/useAuth'

function ProfileHeaderSkeleton() {
  return (
    <Card className="border-slate-200/80 shadow-xs">
      <CardContent className="p-4 sm:p-6">
        <div className="flex flex-col gap-5 sm:flex-row sm:items-start sm:gap-7">
          <Skeleton className="size-20 shrink-0 rounded-full sm:size-24" />
          <div className="flex-1 space-y-3">
            <Skeleton className="h-7 w-48" />
            <Skeleton className="h-4 w-32" />
            <Skeleton className="h-4 w-full max-w-md" />
            <div className="grid grid-cols-4 gap-3 pt-3 sm:max-w-lg">
              <Skeleton className="h-10 w-full rounded-lg" />
              <Skeleton className="h-10 w-full rounded-lg" />
              <Skeleton className="h-10 w-full rounded-lg" />
              <Skeleton className="h-10 w-full rounded-lg" />
            </div>
          </div>
        </div>
      </CardContent>
    </Card>
  )
}

export function ProfilePage() {
  const { userId } = useParams()
  const navigate = useNavigate()
  const { isAuthenticated } = useAuth()
  const numericId = Number(userId)
  const isInvalidId = !Number.isInteger(numericId) || numericId <= 0

  const [editDialogOpen, setEditDialogOpen] = useState(false)
  const [followListType, setFollowListType] = useState(null)
  const [activeTab, setActiveTab] = useState('posts')
  const [guestPromptAction, setGuestPromptAction] = useState(null)
  const [followError, setFollowError] = useState(null)
  const [messageError, setMessageError] = useState(null)

  const profileQuery = usePublicProfileQuery(userId)
  const followMutation = useFollowUserMutation(userId)
  const unfollowMutation = useUnfollowUserMutation(userId)
  const openConversationMutation = useOpenConversationMutation()

  const profile = profileQuery.data
  const statusCode = profileQuery.error?.status
  const canEditOwnProfile = Boolean(profile?.isOwnProfile)
  const isFollowPending = followMutation.isPending || unfollowMutation.isPending

  const handleFollow = () => {
    if (!isAuthenticated) {
      setGuestPromptAction('theo dõi người dùng này')
      return
    }
    if (!profile?.id || profile.isOwnProfile || isFollowPending) return
    setFollowError(null)
    setMessageError(null)
    followMutation.mutate(undefined, {
      onError: (err) => {
        setFollowError(err?.message || 'Không thể theo dõi người dùng. Vui lòng thử lại.')
      },
    })
  }

  const handleUnfollow = () => {
    if (!isAuthenticated) {
      setGuestPromptAction('bỏ theo dõi người dùng này')
      return
    }
    if (!profile?.id || profile.isOwnProfile || isFollowPending) return
    setFollowError(null)
    setMessageError(null)
    unfollowMutation.mutate(undefined, {
      onError: (err) => {
        setFollowError(err?.message || 'Không thể bỏ theo dõi người dùng. Vui lòng thử lại.')
      },
    })
  }

  const handleMessage = () => {
    if (!isAuthenticated) {
      setGuestPromptAction('nhắn tin với người dùng này')
      return
    }
    if (!profile?.id || profile.isOwnProfile || !profile.canMessage || openConversationMutation.isPending) {
      return
    }
    setFollowError(null)
    setMessageError(null)
    openConversationMutation.mutate(
      {
        senderIdentityType: 'USER',
        targetIdentityType: 'USER',
        targetId: profile.id,
      },
      {
        onSuccess: (res) => {
          const convId = res?.data?.id
          navigate(convId ? `/messages?conversationId=${convId}` : '/messages', {
            state: { initialConversation: res?.data || null },
          })
        },
        onError: (err) => {
          setMessageError(err?.message || 'Không thể mở cuộc trò chuyện. Vui lòng thử lại.')
        },
      },
    )
  }

  return (
    <AppShell>
      <div className="mx-auto max-w-4xl space-y-4 sm:space-y-5">
        {isInvalidId || statusCode === 404 ? (
          <Card className="border-slate-200/80 shadow-xs">
            <CardContent className="flex flex-col items-center justify-center gap-3 py-16 text-center">
              <span className="flex size-14 items-center justify-center rounded-full bg-slate-100 text-slate-500">
                <UserX className="size-7" aria-hidden="true" />
              </span>
              <div className="space-y-1">
                <h1 className="text-lg font-bold text-slate-900">
                  Không tìm thấy trang cá nhân
                </h1>
                <p className="max-w-sm text-sm text-slate-500">
                  Tài khoản này không tồn tại, đã bị khóa hoặc tạm thời không khả dụng.
                </p>
              </div>
              <Button asChild variant="outline" size="sm" className="mt-2">
                <Link to="/feed">
                  <ArrowLeft className="size-4" aria-hidden="true" />
                  Quay lại Bảng tin
                </Link>
              </Button>
            </CardContent>
          </Card>
        ) : profileQuery.isLoading ? (
          <ProfileHeaderSkeleton />
        ) : profileQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải trang cá nhân</AlertTitle>
            <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
              <span>
                {profileQuery.error?.message || 'Đã xảy ra lỗi khi tải thông tin hồ sơ.'}
              </span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => profileQuery.refetch()}
                className="cursor-pointer bg-white"
              >
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : (
          profile && (
            <>
              <ProfileHeader
                profile={profile}
                isAuthenticated={isAuthenticated}
                onEditProfile={
                  canEditOwnProfile ? () => setEditDialogOpen(true) : undefined
                }
                onFollow={handleFollow}
                onUnfollow={handleUnfollow}
                isFollowPending={isFollowPending}
                followError={followError}
                onMessage={handleMessage}
                isMessagePending={openConversationMutation.isPending}
                messageError={messageError}
                onOpenFollowers={() => setFollowListType('followers')}
                onOpenFollowing={() => setFollowListType('following')}
              />

              <StoreProfileCard store={profile.store} />

              {/* Profile Content Tabs */}
              <div className="space-y-4">
                <div
                  role="tablist"
                  aria-label="Nội dung trang cá nhân"
                  className="grid grid-cols-2 overflow-hidden rounded-2xl border border-slate-200/80 bg-white shadow-xs"
                >
                  <button
                    type="button"
                    role="tab"
                    aria-selected={activeTab === 'posts'}
                    onClick={() => setActiveTab('posts')}
                    className={`flex cursor-pointer items-center justify-center gap-2 border-b-2 px-3 py-3 text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-blue-500 sm:px-4 ${
                      activeTab === 'posts'
                        ? 'border-blue-600 bg-blue-50/40 text-blue-600'
                        : 'border-transparent text-slate-500 hover:bg-slate-50 hover:text-slate-800'
                    }`}
                  >
                    <LayoutGrid className="size-4 shrink-0" aria-hidden="true" />
                    <span>Bài đăng</span>
                    <span
                      className={`rounded-full px-2 py-0.5 text-[11px] font-semibold tabular-nums ${
                        activeTab === 'posts'
                          ? 'bg-blue-100/80 text-blue-700'
                          : 'bg-slate-100 text-slate-600'
                      }`}
                    >
                      {profile.postCount ?? 0}
                    </span>
                  </button>

                  <button
                    type="button"
                    role="tab"
                    aria-selected={activeTab === 'videos'}
                    onClick={() => setActiveTab('videos')}
                    className={`flex cursor-pointer items-center justify-center gap-2 border-b-2 px-3 py-3 text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-blue-500 sm:px-4 ${
                      activeTab === 'videos'
                        ? 'border-blue-600 bg-blue-50/40 text-blue-600'
                        : 'border-transparent text-slate-500 hover:bg-slate-50 hover:text-slate-800'
                    }`}
                  >
                    <Film className="size-4 shrink-0" aria-hidden="true" />
                    <span>Video ngắn</span>
                    <span
                      className={`rounded-full px-2 py-0.5 text-[11px] font-semibold tabular-nums ${
                        activeTab === 'videos'
                          ? 'bg-blue-100/80 text-blue-700'
                          : 'bg-slate-100 text-slate-600'
                      }`}
                    >
                      {profile.videoCount ?? 0}
                    </span>
                  </button>
                </div>

                {activeTab === 'posts' ? (
                  <ProfilePostsTab
                    key={profile.id}
                    userId={profile.id}
                    profile={profile}
                  />
                ) : (
                  <ProfileVideosTab
                    key={profile.id}
                    userId={profile.id}
                    profile={profile}
                  />
                )}
              </div>

              {canEditOwnProfile && (
                <EditProfileDialog
                  open={editDialogOpen}
                  profile={profile}
                  onClose={() => setEditDialogOpen(false)}
                />
              )}

              <FollowListDialog
                open={Boolean(followListType)}
                type={followListType}
                userId={profile.id}
                profileName={profile.fullName}
                onClose={() => setFollowListType(null)}
                onRequireAuth={(action) => setGuestPromptAction(action)}
              />
            </>
          )
        )}
      </div>
      <GuestLoginPromptDialog
        open={Boolean(guestPromptAction)}
        actionLabel={guestPromptAction || 'tương tác với trang cá nhân'}
        onClose={() => setGuestPromptAction(null)}
      />
    </AppShell>
  )
}
