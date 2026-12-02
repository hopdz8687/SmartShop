import { useState } from 'react'
import { Link } from 'react-router-dom'
import {
  AlertCircle,
  ArrowLeft,
  ChevronLeft,
  ChevronRight,
  Film,
  Heart,
  MessageCircle,
  Play,
  Plus,
  RefreshCw,
  ShoppingBag,
  Trash2,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { DeleteVideoDialog } from '@/features/video/components/DeleteVideoDialog'
import {
  useDeleteVideoMutation,
  useMyVideosQuery,
} from '@/features/video/hooks/useVideos'
import {
  formatCompactCount,
  formatRelativeTime,
} from '@/features/video/utils/videoFormatters'

export function MyVideosPage() {
  const [page, setPage] = useState(0)
  const myVideosQuery = useMyVideosQuery({ page, size: 12 })
  const deleteVideoMutation = useDeleteVideoMutation()

  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)

  const pageData = myVideosQuery.data
  const videos = pageData?.content ?? []
  const totalPages = pageData?.totalPages ?? 0

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return
    setDeleteError(null)
    try {
      await deleteVideoMutation.mutateAsync(deleteTarget.id)
      setDeleteTarget(null)
    } catch (err) {
      setDeleteError(err?.message || 'Không thể xóa video. Vui lòng thử lại.')
    }
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <Button asChild variant="outline" size="sm" className="cursor-pointer">
              <Link to="/videos">
                <ArrowLeft className="size-4" aria-hidden="true" />
                Video Feed
              </Link>
            </Button>
            <div>
              <h1 className="text-xl font-bold tracking-tight text-foreground">
                Video của tôi
              </h1>
              <p className="text-xs text-muted-foreground">
                Quản lý các video bạn đã đăng trên SmartShop
              </p>
            </div>
          </div>
          <div className="flex items-center gap-2">
            {pageData && (
              <Badge variant="secondary" className="tabular-nums">
                {pageData.totalElements ?? 0} video
              </Badge>
            )}
            <Button asChild size="sm" className="cursor-pointer">
              <Link to="/videos/create">
                <Plus className="size-4" aria-hidden="true" />
                Đăng video
              </Link>
            </Button>
          </div>
        </div>

        {myVideosQuery.isLoading ? (
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
            {Array.from({ length: 6 }).map((_, idx) => (
              <Card key={idx} className="overflow-hidden">
                <Skeleton className="aspect-[9/12] w-full" />
                <CardContent className="space-y-2 p-4">
                  <Skeleton className="h-4 w-3/4" />
                  <Skeleton className="h-3.5 w-1/2" />
                </CardContent>
              </Card>
            ))}
          </div>
        ) : myVideosQuery.isError ? (
          <div className="flex min-h-[320px] flex-col items-center justify-center rounded-2xl border border-border bg-card p-8 text-center">
            <AlertCircle className="mb-3 size-8 text-destructive" aria-hidden="true" />
            <p className="text-sm font-semibold text-foreground">Không thể tải danh sách video</p>
            <p className="mt-1 text-xs text-muted-foreground">
              {myVideosQuery.error?.message || 'Vui lòng thử lại sau.'}
            </p>
            <Button
              type="button"
              variant="outline"
              onClick={() => myVideosQuery.refetch()}
              className="mt-4 cursor-pointer"
            >
              <RefreshCw className="size-4" aria-hidden="true" />
              Thử lại
            </Button>
          </div>
        ) : videos.length === 0 ? (
          <div className="flex min-h-[320px] flex-col items-center justify-center rounded-2xl border border-border bg-card p-8 text-center">
            <div className="mb-3 flex size-12 items-center justify-center rounded-full bg-muted text-muted-foreground">
              <Film className="size-6" aria-hidden="true" />
            </div>
            <h2 className="text-base font-bold text-foreground">Bạn chưa đăng video nào</h2>
            <p className="mt-1 max-w-md text-sm text-muted-foreground">
              Các video bạn chia sẻ sẽ hiển thị tại đây để bạn theo dõi và quản lý.
            </p>
            <Button asChild className="mt-5 cursor-pointer">
              <Link to="/videos">Khám phá Video Feed</Link>
            </Button>
          </div>
        ) : (
          <>
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
              {videos.map((video) => (
                <Card key={video.id} className="overflow-hidden border-border/80 shadow-xs">
                  <Link
                    to={`/videos/${video.id}`}
                    className="group relative block aspect-[9/12] overflow-hidden bg-slate-950"
                  >
                    {video.media?.url ? (
                      <video
                        src={video.media.url}
                        muted
                        playsInline
                        preload="metadata"
                        className="h-full w-full object-cover transition-transform duration-200 group-hover:scale-105"
                      />
                    ) : (
                      <div className="flex h-full items-center justify-center text-white/50">
                        <Film className="size-8" aria-hidden="true" />
                      </div>
                    )}
                    <span className="absolute inset-0 flex items-center justify-center bg-black/20 opacity-0 transition-opacity group-hover:opacity-100">
                      <span className="flex size-12 items-center justify-center rounded-full bg-black/60 text-white">
                        <Play className="ml-0.5 size-5 fill-current" aria-hidden="true" />
                      </span>
                    </span>
                    <div className="absolute right-2.5 bottom-2.5 left-2.5 flex items-center justify-between text-xs font-semibold text-white drop-shadow">
                      <span className="inline-flex items-center gap-1 tabular-nums">
                        <Heart className="size-3.5" aria-hidden="true" />
                        {formatCompactCount(video.likeCount)}
                      </span>
                      <span className="inline-flex items-center gap-1 tabular-nums">
                        <MessageCircle className="size-3.5" aria-hidden="true" />
                        {formatCompactCount(video.commentCount)}
                      </span>
                    </div>
                  </Link>

                  <CardContent className="space-y-3 p-4">
                    <div className="space-y-1">
                      <p className="line-clamp-2 min-h-[2.5rem] text-sm font-medium text-foreground">
                        {video.caption || 'Video không có mô tả'}
                      </p>
                      <p className="text-xs text-muted-foreground">
                        {formatRelativeTime(video.createdAt)}
                      </p>
                    </div>

                    {video.product && (
                      <Link
                        to={`/products/${video.product.id}`}
                        className="flex items-center gap-2 rounded-lg border border-border bg-muted/50 px-2.5 py-1.5 text-xs font-medium text-foreground transition-colors hover:border-primary/50 hover:text-primary"
                      >
                        <ShoppingBag className="size-3.5 shrink-0 text-primary" aria-hidden="true" />
                        <span className="truncate">{video.product.name}</span>
                      </Link>
                    )}

                    <div className="flex items-center justify-between gap-2 pt-1">
                      <Button asChild variant="outline" size="sm" className="flex-1 cursor-pointer">
                        <Link to={`/videos/${video.id}`}>Xem chi tiết</Link>
                      </Button>
                      <Button
                        type="button"
                        variant="ghost"
                        size="icon"
                        aria-label="Xóa video"
                        onClick={() => {
                          setDeleteError(null)
                          setDeleteTarget(video)
                        }}
                        className="size-9 cursor-pointer text-muted-foreground hover:bg-destructive/10 hover:text-destructive"
                      >
                        <Trash2 className="size-4" aria-hidden="true" />
                      </Button>
                    </div>
                  </CardContent>
                </Card>
              ))}
            </div>

            {totalPages > 1 && (
              <div className="flex items-center justify-center gap-3 pt-2">
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={page <= 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="cursor-pointer"
                >
                  <ChevronLeft className="size-4" aria-hidden="true" />
                  Trang trước
                </Button>
                <span className="text-xs font-medium text-muted-foreground tabular-nums">
                  Trang {page + 1} / {totalPages}
                </span>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  disabled={page + 1 >= totalPages}
                  onClick={() => setPage((p) => p + 1)}
                  className="cursor-pointer"
                >
                  Trang sau
                  <ChevronRight className="size-4" aria-hidden="true" />
                </Button>
              </div>
            )}
          </>
        )}
      </div>

      <DeleteVideoDialog
        open={Boolean(deleteTarget)}
        isDeleting={deleteVideoMutation.isPending}
        errorMessage={deleteError}
        onConfirm={handleConfirmDelete}
        onClose={() => setDeleteTarget(null)}
      />
    </AppShell>
  )
}
