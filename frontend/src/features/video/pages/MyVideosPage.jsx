import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  AlertCircle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  ExternalLink,
  Film,
  Heart,
  MessageCircle,
  MoreVertical,
  Play,
  Plus,
  RefreshCw,
  ShoppingBag,
  Trash2,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  DropdownMenu,
  DropdownMenuContent,
  DropdownMenuItem,
  DropdownMenuSeparator,
  DropdownMenuTrigger,
} from '@/components/ui/dropdown-menu'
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
  const navigate = useNavigate()
  const [page, setPage] = useState(0)
  const myVideosQuery = useMyVideosQuery({ page, size: 15 })
  const deleteVideoMutation = useDeleteVideoMutation()

  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)
  const [deleteSuccessMessage, setDeleteSuccessMessage] = useState(null)

  const pageData = myVideosQuery.data
  const videos = pageData?.content ?? []
  const totalPages = pageData?.totalPages ?? 0

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return
    setDeleteError(null)
    try {
      await deleteVideoMutation.mutateAsync(deleteTarget.id)
      setDeleteTarget(null)
      setDeleteSuccessMessage('Đã xóa vĩnh viễn video khỏi SmartShop.')
      if (videos.length === 1 && page > 0) {
        setPage((p) => Math.max(0, p - 1))
      }
    } catch (err) {
      setDeleteError(err?.message || 'Không thể xóa video. Vui lòng thử lại.')
    }
  }

  return (
    <AppShell fullViewport>
      <div className="flex h-full min-h-0 flex-1 flex-col overflow-hidden bg-slate-50 dark:bg-background">
        {/* Desktop Top Bar (đồng bộ 1 dòng h-12 với /videos) */}
        <div className="hidden h-12 shrink-0 items-center justify-between border-b border-border bg-card px-5 md:flex">
          <div className="flex items-center gap-2.5">
            <div className="flex h-7 w-7 items-center justify-center rounded-lg bg-blue-50 text-blue-600 dark:bg-primary/15 dark:text-primary">
              <Film className="h-4 w-4" aria-hidden="true" />
            </div>
            <span className="text-sm font-bold text-foreground">SmartShop Video</span>
          </div>

          <nav
            aria-label="Chế độ xem video"
            className="flex items-center rounded-full bg-muted p-1"
          >
            <Link
              to="/videos"
              className="rounded-full px-4 py-1 text-xs font-semibold text-muted-foreground transition-all hover:text-foreground"
            >
              Khám phá
            </Link>
            <span className="rounded-full bg-card px-4 py-1 text-xs font-semibold text-primary shadow-xs">
              Video của tôi
            </span>
          </nav>

          <div className="flex items-center gap-2">
            {pageData && (
              <Badge variant="secondary" className="text-xs tabular-nums">
                {pageData.totalElements ?? 0} video
              </Badge>
            )}
            <Link
              to="/videos/create"
              className="inline-flex items-center gap-1.5 rounded-xl bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white shadow-xs transition-colors hover:bg-blue-700"
            >
              <Plus className="h-4 w-4" aria-hidden="true" />
              Đăng video
            </Link>
          </div>
        </div>

        {/* Mobile Compact Header */}
        <div className="flex shrink-0 items-center justify-between gap-2 border-b border-border bg-card px-3 py-2.5 md:hidden">
          <div className="flex items-center rounded-full bg-muted p-0.5">
            <Link
              to="/videos"
              className="rounded-full px-3 py-1 text-xs font-semibold text-muted-foreground"
            >
              Khám phá
            </Link>
            <span className="rounded-full bg-card px-3 py-1 text-xs font-semibold text-primary shadow-xs">
              Của tôi
            </span>
          </div>

          <div className="flex items-center gap-2">
            {pageData && (
              <Badge variant="secondary" className="text-[11px] tabular-nums">
                {pageData.totalElements ?? 0}
              </Badge>
            )}
            <Link
              to="/videos/create"
              className="inline-flex items-center gap-1 rounded-full bg-blue-600 px-3 py-1.5 text-xs font-semibold text-white"
            >
              <Plus className="h-3.5 w-3.5" aria-hidden="true" />
              Đăng
            </Link>
          </div>
        </div>

        {/* Scrollable Content Area */}
        <div className="min-h-0 flex-1 overflow-y-auto">
          <div className="mx-auto max-w-6xl space-y-5 px-3 py-4 sm:px-6 sm:py-6">
            {deleteSuccessMessage && (
              <Alert className="border-emerald-500/40 bg-emerald-500/10 text-emerald-700 dark:text-emerald-400">
                <CheckCircle2 className="size-4" aria-hidden="true" />
                <AlertDescription className="flex items-center justify-between gap-2">
                  <span>{deleteSuccessMessage}</span>
                  <button
                    type="button"
                    aria-label="Đóng thông báo"
                    onClick={() => setDeleteSuccessMessage(null)}
                    className="cursor-pointer rounded p-1 hover:bg-emerald-500/15"
                  >
                    <X className="size-3.5" aria-hidden="true" />
                  </button>
                </AlertDescription>
              </Alert>
            )}

            {myVideosQuery.isLoading ? (
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 sm:gap-4 md:grid-cols-4 lg:grid-cols-5">
                {Array.from({ length: 10 }).map((_, idx) => (
                  <div key={idx} className="space-y-2">
                    <Skeleton className="aspect-[3/4] w-full rounded-xl" />
                    <Skeleton className="h-3.5 w-3/4" />
                    <Skeleton className="h-3 w-1/2" />
                  </div>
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
                  Hãy chia sẻ video đầu tiên của bạn và gắn sản phẩm SmartShop yêu thích.
                </p>
                <div className="mt-5 flex flex-wrap justify-center gap-3">
                  <Button asChild className="cursor-pointer">
                    <Link to="/videos/create">
                      <Plus className="size-4" aria-hidden="true" />
                      Đăng video ngay
                    </Link>
                  </Button>
                  <Button asChild variant="outline" className="cursor-pointer">
                    <Link to="/videos">Khám phá Video Feed</Link>
                  </Button>
                </div>
              </div>
            ) : (
              <>
                <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 sm:gap-4 md:grid-cols-4 lg:grid-cols-5">
                  {videos.map((video) => {
                    const posterUrl =
                      video.media?.thumbnailUrl || video.media?.posterUrl || null

                    return (
                      <div key={video.id} className="flex flex-col space-y-2">
                        <Link
                          to={`/videos/${video.id}`}
                          className="group relative block aspect-[3/4] overflow-hidden rounded-xl bg-slate-950 shadow-xs"
                        >
                          {posterUrl ? (
                            <img
                              src={posterUrl}
                              alt={video.caption || 'Video của tôi'}
                              loading="lazy"
                              className="h-full w-full object-cover transition-transform duration-200 group-hover:scale-105"
                            />
                          ) : video.media?.url ? (
                            <video
                              src={video.media.url}
                              muted
                              playsInline
                              preload="metadata"
                              className="h-full w-full object-cover transition-transform duration-200 group-hover:scale-105"
                            />
                          ) : (
                            <div className="flex h-full items-center justify-center text-white/50">
                              <Film className="size-7" aria-hidden="true" />
                            </div>
                          )}

                          {/* Product badge top-left */}
                          {video.product && (
                            <span
                              title={video.product.name}
                              className="absolute top-2 left-2 inline-flex items-center gap-1 rounded-full bg-black/55 px-2 py-0.5 text-[10px] font-medium text-white backdrop-blur-xs"
                            >
                              <ShoppingBag className="size-3 text-amber-300" aria-hidden="true" />
                              <span className="max-w-[80px] truncate">{video.product.name}</span>
                            </span>
                          )}

                          {/* Subtle play icon on hover */}
                          <span className="absolute inset-0 flex items-center justify-center bg-black/20 opacity-0 transition-opacity group-hover:opacity-100">
                            <span className="flex size-10 items-center justify-center rounded-full bg-black/60 text-white backdrop-blur-xs">
                              <Play className="ml-0.5 size-4 fill-current" aria-hidden="true" />
                            </span>
                          </span>

                          {/* Bottom gradient & stats */}
                          <div className="pointer-events-none absolute inset-x-0 bottom-0 h-14 bg-gradient-to-t from-black/80 to-transparent" />
                          <div className="absolute right-2 bottom-2 left-2 flex items-center justify-between text-[11px] font-semibold text-white drop-shadow">
                            <span className="inline-flex items-center gap-1 tabular-nums">
                              <Heart className="size-3" aria-hidden="true" />
                              {formatCompactCount(video.likeCount)}
                            </span>
                            <span className="inline-flex items-center gap-1 tabular-nums">
                              <MessageCircle className="size-3" aria-hidden="true" />
                              {formatCompactCount(video.commentCount)}
                            </span>
                          </div>
                        </Link>

                        {/* Compact footer below thumbnail */}
                        <div className="flex items-start justify-between gap-1 px-0.5">
                          <div className="min-w-0 flex-1">
                            <Link
                              to={`/videos/${video.id}`}
                              className="line-clamp-1 text-xs font-medium text-foreground hover:text-primary"
                            >
                              {video.caption || 'Video không có mô tả'}
                            </Link>
                            <p className="text-[11px] text-muted-foreground">
                              {formatRelativeTime(video.createdAt)}
                            </p>
                          </div>

                          <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                              <button
                                type="button"
                                aria-label="Tùy chọn video"
                                className="flex size-7 shrink-0 cursor-pointer items-center justify-center rounded-lg text-muted-foreground transition-colors hover:bg-muted hover:text-foreground"
                              >
                                <MoreVertical className="size-4" aria-hidden="true" />
                              </button>
                            </DropdownMenuTrigger>
                            <DropdownMenuContent align="end">
                              <DropdownMenuItem onSelect={() => navigate(`/videos/${video.id}`)}>
                                <ExternalLink aria-hidden="true" />
                                <span>Xem chi tiết</span>
                              </DropdownMenuItem>
                              <DropdownMenuSeparator />
                              <DropdownMenuItem
                                variant="destructive"
                                onSelect={() => {
                                  setDeleteError(null)
                                  setDeleteTarget(video)
                                }}
                              >
                                <Trash2 aria-hidden="true" />
                                <span>Xóa video</span>
                              </DropdownMenuItem>
                            </DropdownMenuContent>
                          </DropdownMenu>
                        </div>
                      </div>
                    )
                  })}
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
        </div>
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
