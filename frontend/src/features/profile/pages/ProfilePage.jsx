import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { AlertCircle, ArrowLeft, Film, LayoutGrid, UserX } from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { EditProfileDialog } from '@/features/profile/components/EditProfileDialog'
import { ProfileHeader } from '@/features/profile/components/ProfileHeader'
import { ProfilePostsTab } from '@/features/profile/components/ProfilePostsTab'
import { usePublicProfileQuery } from '@/features/profile/hooks/useProfile'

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
  const numericId = Number(userId)
  const isInvalidId = !Number.isInteger(numericId) || numericId <= 0

  const [editDialogOpen, setEditDialogOpen] = useState(false)
  const [activeTab, setActiveTab] = useState('posts')
  const profileQuery = usePublicProfileQuery(userId)
  const profile = profileQuery.data
  const statusCode = profileQuery.error?.status
  const canEditOwnProfile = Boolean(profile?.isOwnProfile)

  return (
    <AppShell>
      <div className="mx-auto max-w-4xl space-y-5">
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
                onEditProfile={
                  canEditOwnProfile ? () => setEditDialogOpen(true) : undefined
                }
              />

              {/* Profile Content Tabs */}
              <div className="space-y-4">
                <div
                  role="tablist"
                  aria-label="Nội dung trang cá nhân"
                  className="grid grid-cols-2 border-b border-slate-200 bg-white/80"
                >
                  <button
                    type="button"
                    role="tab"
                    aria-selected={activeTab === 'posts'}
                    onClick={() => setActiveTab('posts')}
                    className={`flex cursor-pointer items-center justify-center gap-2 border-b-2 px-4 py-3 text-sm font-semibold transition-colors ${
                      activeTab === 'posts'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-500 hover:text-slate-800'
                    }`}
                  >
                    <LayoutGrid className="size-4" aria-hidden="true" />
                    <span>Bài đăng</span>
                    <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-semibold text-slate-600 tabular-nums">
                      {profile.postCount ?? 0}
                    </span>
                  </button>

                  <button
                    type="button"
                    role="tab"
                    aria-selected={activeTab === 'videos'}
                    onClick={() => setActiveTab('videos')}
                    className={`flex cursor-pointer items-center justify-center gap-2 border-b-2 px-4 py-3 text-sm font-semibold transition-colors ${
                      activeTab === 'videos'
                        ? 'border-blue-600 text-blue-600'
                        : 'border-transparent text-slate-500 hover:text-slate-800'
                    }`}
                  >
                    <Film className="size-4" aria-hidden="true" />
                    <span>Video ngắn</span>
                    <span className="rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-semibold text-slate-600 tabular-nums">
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
                  <Card className="border-slate-200/80 shadow-xs">
                    <CardContent className="flex flex-col items-center justify-center gap-2.5 py-14 text-center">
                      <span className="flex size-12 items-center justify-center rounded-full bg-blue-50 text-blue-600">
                        <Film className="size-6" aria-hidden="true" />
                      </span>
                      <p className="text-sm font-semibold text-slate-900">
                        Tab Video ngắn
                      </p>
                      <p className="max-w-xs text-xs text-slate-500">
                        Danh sách video ngắn của người dùng sẽ được tích hợp ở bước tiếp theo.
                      </p>
                    </CardContent>
                  </Card>
                )}
              </div>

              {canEditOwnProfile && (
                <EditProfileDialog
                  open={editDialogOpen}
                  profile={profile}
                  onClose={() => setEditDialogOpen(false)}
                />
              )}
            </>
          )
        )}
      </div>
    </AppShell>
  )
}
