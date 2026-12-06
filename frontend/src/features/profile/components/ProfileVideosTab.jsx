import { useMemo } from 'react'
import { Link } from 'react-router-dom'
import {
  AlertCircle,
  Film,
  Heart,
  Loader2,
  MessageCircle,
  Play,
  Plus,
  RefreshCw,
} from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { usePublicUserVideosInfiniteQuery } from '@/features/video/hooks/useVideos'
import {
  formatCompactCount,
  formatRelativeTime,
} from '@/features/video/utils/videoFormatters'

function VideosGridSkeleton() {
  return (
    <div className="grid grid-cols-2 gap-2.5 sm:gap-4 md:grid-cols-3">
      {[1, 2, 3, 4, 5, 6].map((item) => (
        <div key={item} className="space-y-2">
          <Skeleton className="aspect-[9/12] w-full rounded-2xl" />
          <Skeleton className="h-3.5 w-3/4" />
        </div>
      ))}
    </div>
  )
}

export function ProfileVideosTab({ userId, profile }) {
  const videosQuery = usePublicUserVideosInfiniteQuery(userId, { size: 12 })

  const videos = useMemo(() => {
    const pages = videosQuery.data?.pages || []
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
  }, [videosQuery.data])

  if (videosQuery.isLoading) {
    return <VideosGridSkeleton />
  }

  if (videosQuery.isError) {
    return (
      <Alert variant="destructive">
        <AlertCircle className="size-4" aria-hidden="true" />
        <AlertTitle>Không thể tải danh sách video</AlertTitle>
        <AlertDescription className="mt-2 flex flex-col gap-3">
          <span>
            {videosQuery.error?.message ||
              'Đã xảy ra lỗi khi tải video ngắn. Vui lòng thử lại.'}
          </span>
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => videosQuery.refetch()}
            className="w-fit cursor-pointer bg-card"
          >
            <RefreshCw className="size-3.5" aria-hidden="true" />
            Thử lại
          </Button>
        </AlertDescription>
      </Alert>
    )
  }

  if (videos.length === 0) {
    return (
      <Card className="border-slate-200/80 shadow-xs">
        <CardContent className="flex flex-col items-center justify-center gap-3 py-14 text-center">
          <span className="flex size-12 items-center justify-center rounded-full bg-blue-50 text-blue-600">
            <Film className="size-6" aria-hidden="true" />
          </span>
          <div className="space-y-1">
            <p className="text-sm font-semibold text-slate-900">
              Chưa có video ngắn
            </p>
            <p className="max-w-xs text-xs text-slate-500">
              Người dùng chưa đăng video ngắn nào.
            </p>
          </div>
          {profile?.isOwnProfile && (
            <Button asChild size="sm" className="mt-1 rounded-xl bg-blue-600 text-white hover:bg-blue-700">
              <Link to="/videos/create">
                <Plus className="size-4" aria-hidden="true" />
                Đăng video
              </Link>
            </Button>
          )}
        </CardContent>
      </Card>
    )
  }

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 gap-2.5 sm:gap-3.5 md:grid-cols-3">
        {videos.map((video) => (
          <Link
            key={video.id}
            to={`/videos/${video.id}`}
            className="group flex min-w-0 flex-col overflow-hidden rounded-2xl border border-slate-200/80 bg-white shadow-xs transition-all hover:border-blue-200 hover:shadow-md focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-blue-500"
          >
            <div className="relative aspect-[9/12] w-full overflow-hidden bg-slate-950">
              {video.media?.url ? (
                <video
                  src={video.media.url}
                  muted
                  playsInline
                  preload="metadata"
                  className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
                />
              ) : (
                <div className="flex h-full w-full items-center justify-center text-white/50">
                  <Film className="size-8" aria-hidden="true" />
                </div>
              )}

              <div className="pointer-events-none absolute inset-x-0 bottom-0 h-20 bg-gradient-to-t from-black/75 via-black/30 to-transparent" />

              <span className="pointer-events-none absolute inset-0 flex items-center justify-center bg-black/15 opacity-0 transition-opacity group-hover:opacity-100">
                <span className="flex size-11 items-center justify-center rounded-full bg-black/65 text-white shadow-md">
                  <Play className="ml-0.5 size-5 fill-current" aria-hidden="true" />
                </span>
              </span>

              <div className="absolute right-2.5 bottom-2 left-2.5 flex items-center justify-between gap-2 text-xs font-semibold text-white drop-shadow-xs">
                <div className="flex items-center gap-2.5">
                  <span className="inline-flex items-center gap-1 tabular-nums">
                    <Heart className="size-3.5" aria-hidden="true" />
                    {formatCompactCount(video.likeCount)}
                  </span>
                  <span className="inline-flex items-center gap-1 tabular-nums">
                    <MessageCircle className="size-3.5" aria-hidden="true" />
                    {formatCompactCount(video.commentCount)}
                  </span>
                </div>
                {video.createdAt && (
                  <span className="hidden truncate text-[11px] font-normal text-white/85 sm:inline">
                    {formatRelativeTime(video.createdAt)}
                  </span>
                )}
              </div>
            </div>

            {video.caption && (
              <div className="p-2.5 sm:p-3">
                <p className="line-clamp-2 break-words text-xs leading-snug font-medium text-slate-800 group-hover:text-blue-600 sm:text-sm">
                  {video.caption}
                </p>
              </div>
            )}
          </Link>
        ))}
      </div>

      {videosQuery.hasNextPage && (
        <div className="flex justify-center pt-2">
          <Button
            type="button"
            variant="outline"
            disabled={videosQuery.isFetchingNextPage}
            onClick={() => {
              if (!videosQuery.isFetchingNextPage) {
                videosQuery.fetchNextPage()
              }
            }}
            className="min-w-44 cursor-pointer rounded-xl bg-white"
          >
            {videosQuery.isFetchingNextPage ? (
              <>
                <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                Đang tải thêm...
              </>
            ) : (
              'Xem thêm video'
            )}
          </Button>
        </div>
      )}
    </div>
  )
}
