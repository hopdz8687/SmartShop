import { useEffect, useState } from 'react'
import {
  AlertCircle,
  CheckCircle2,
  Clapperboard,
  ClipboardList,
  Film,
  Pin,
  RefreshCw,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminVideoCard } from '@/features/video/components/AdminVideoCard'
import { AdminVideoDeleteDialog } from '@/features/video/components/AdminVideoDeleteDialog'
import { AdminVideoDetailDialog } from '@/features/video/components/AdminVideoDetailDialog'
import { AdminVideoFilters } from '@/features/video/components/AdminVideoFilters'
import { AdminVideoModerationLogsSection } from '@/features/video/components/AdminVideoModerationLogsSection'
import { AdminVideoPagination } from '@/features/video/components/AdminVideoPagination'
import { AdminVideoPinPriorityDialog } from '@/features/video/components/AdminVideoPinPriorityDialog'
import {
  useAdminVideosQuery,
  useDeleteAdminVideoCommentMutation,
  useDeleteAdminVideoMutation,
  useResetAdminVideoPriorityMutation,
  useUpdateAdminVideoPriorityMutation,
} from '@/features/video/hooks/useAdminVideos'
import { mapAdminVideoErrorMessage } from '@/features/video/utils/adminVideoFormatters'
import { cn } from '@/lib/utils'

const PAGE_SIZE = 20

export function AdminVideosPage() {
  const [activeTab, setActiveTab] = useState('videos')

  // List filters & pagination
  const [keywordInput, setKeywordInput] = useState('')
  const [debouncedKeyword, setDebouncedKeyword] = useState('')
  const [userIdInput, setUserIdInput] = useState('')
  const [productIdInput, setProductIdInput] = useState('')
  const [pinnedOnly, setPinnedOnly] = useState('')
  const [sort, setSort] = useState('newest')
  const [page, setPage] = useState(0)

  // Modal & feedback state
  const [selectedVideoId, setSelectedVideoId] = useState(null)
  const [priorityTarget, setPriorityTarget] = useState(null)
  const [priorityError, setPriorityError] = useState(null)
  const [deleteTarget, setDeleteTarget] = useState(null)
  const [deleteError, setDeleteError] = useState(null)
  const [feedback, setFeedback] = useState(null)

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedKeyword(keywordInput.trim())
    }, 300)
    return () => clearTimeout(timer)
  }, [keywordInput])

  const videosQuery = useAdminVideosQuery({
    keyword: debouncedKeyword,
    userId: userIdInput,
    productId: productIdInput,
    pinnedOnly,
    page,
    size: PAGE_SIZE,
    sort,
    enabled: activeTab === 'videos',
  })

  const deleteVideoMutation = useDeleteAdminVideoMutation()
  const deleteCommentMutation = useDeleteAdminVideoCommentMutation()
  const updatePriorityMutation = useUpdateAdminVideoPriorityMutation()
  const resetPriorityMutation = useResetAdminVideoPriorityMutation()

  const isPrioritySubmitting =
    updatePriorityMutation.isPending || resetPriorityMutation.isPending
  const isDeleteSubmitting =
    deleteVideoMutation.isPending || deleteCommentMutation.isPending

  const pageData = videosQuery.data
  const videos = pageData?.content || []
  const totalElements = pageData?.totalElements ?? 0
  const totalPages = pageData?.totalPages ?? 0
  const activePriorityOnPage = videos.filter((v) => v.priorityActive).length

  const hasActiveFilters = Boolean(
    keywordInput.trim() || userIdInput.trim() || productIdInput.trim() || pinnedOnly || sort !== 'newest',
  )

  const handleKeywordChange = (value) => {
    setKeywordInput(value)
    setPage(0)
  }

  const handleUserIdChange = (value) => {
    setUserIdInput(value)
    setPage(0)
  }

  const handleProductIdChange = (value) => {
    setProductIdInput(value)
    setPage(0)
  }

  const handlePinnedOnlyChange = (value) => {
    setPinnedOnly(value)
    setPage(0)
  }

  const handleSortChange = (value) => {
    setSort(value)
    setPage(0)
  }

  const handleResetFilters = () => {
    setKeywordInput('')
    setDebouncedKeyword('')
    setUserIdInput('')
    setProductIdInput('')
    setPinnedOnly('')
    setSort('newest')
    setPage(0)
  }

  const handleOpenPriorityDialog = (video) => {
    setPriorityError(null)
    setPriorityTarget(video)
  }

  const handleSavePriority = async (payload) => {
    if (!priorityTarget) return
    setPriorityError(null)
    try {
      await updatePriorityMutation.mutateAsync({
        videoId: priorityTarget.id,
        ...payload,
      })
      setPriorityTarget(null)
      setFeedback(`Đã cập nhật Pin / Ưu tiên cho Video #${priorityTarget.id}.`)
    } catch (err) {
      setPriorityError(
        mapAdminVideoErrorMessage(err, 'Không thể cập nhật Pin / Ưu tiên.'),
      )
    }
  }

  const handleResetPriority = async (reason) => {
    if (!priorityTarget) return
    setPriorityError(null)
    try {
      await resetPriorityMutation.mutateAsync({
        videoId: priorityTarget.id,
        reason,
      })
      setPriorityTarget(null)
      setFeedback(`Đã đặt lại Pin / Ưu tiên của Video #${priorityTarget.id} về mặc định.`)
    } catch (err) {
      setPriorityError(
        mapAdminVideoErrorMessage(err, 'Không thể đặt lại Pin / Ưu tiên.'),
      )
    }
  }

  const handleOpenDeleteVideo = (video) => {
    setDeleteError(null)
    setDeleteTarget({ mode: 'video', video })
  }

  const handleOpenDeleteComment = (videoId, comment) => {
    setDeleteError(null)
    setDeleteTarget({ mode: 'comment', videoId, comment })
  }

  const handleConfirmDelete = async (reason) => {
    if (!deleteTarget) return
    setDeleteError(null)
    try {
      if (deleteTarget.mode === 'comment') {
        await deleteCommentMutation.mutateAsync({
          videoId: deleteTarget.videoId,
          commentId: deleteTarget.comment.id,
          reason,
        })
        setFeedback(`Đã xóa bình luận #${deleteTarget.comment.id} khỏi Video #${deleteTarget.videoId}.`)
      } else {
        const targetId = deleteTarget.video.id
        await deleteVideoMutation.mutateAsync({
          videoId: targetId,
          reason,
        })
        if (selectedVideoId === targetId) {
          setSelectedVideoId(null)
        }
        setFeedback(`Đã xóa vĩnh viễn Video #${targetId} và đưa media vào hàng đợi Media Cleanup.`)
      }
      setDeleteTarget(null)
    } catch (err) {
      setDeleteError(
        mapAdminVideoErrorMessage(err, 'Không thể thực hiện thao tác xóa.'),
      )
    }
  }

  return (
    <AppShell>
      <div className="mx-auto w-full max-w-6xl space-y-6 px-4 py-6 sm:px-6">
        {/* Page Header */}
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="space-y-1">
            <div className="flex items-center gap-2.5">
              <div className="flex size-10 items-center justify-center rounded-xl bg-primary/10 text-primary">
                <Clapperboard className="size-5" aria-hidden="true" />
              </div>
              <div>
                <h1 className="text-xl font-bold tracking-tight text-foreground sm:text-2xl">
                  Quản lý Video
                </h1>
                <p className="text-xs text-muted-foreground sm:text-sm">
                  Kiểm duyệt video ngắn, điều phối Pin / Priority trên Public Feed và theo dõi nhật ký thao tác.
                </p>
              </div>
            </div>
          </div>

          {activeTab === 'videos' && (
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => videosQuery.refetch()}
              disabled={videosQuery.isFetching}
              className="h-9 cursor-pointer gap-1.5 self-start sm:self-auto"
            >
              <RefreshCw
                className={cn('size-4', videosQuery.isFetching && 'animate-spin')}
                aria-hidden="true"
              />
              Làm mới
            </Button>
          )}
        </div>

        {/* Summary KPI Cards (only real API data) */}
        {activeTab === 'videos' && (
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <Card className="border-border/80">
              <CardContent className="flex items-center justify-between p-4">
                <div>
                  <p className="text-xs font-medium text-muted-foreground">
                    {hasActiveFilters ? 'Video khớp bộ lọc' : 'Tổng số Video'}
                  </p>
                  <p className="mt-1 text-2xl font-bold text-foreground tabular-nums">
                    {videosQuery.isLoading ? '—' : totalElements.toLocaleString('vi-VN')}
                  </p>
                </div>
                <div className="flex size-10 items-center justify-center rounded-lg bg-primary/10 text-primary">
                  <Film className="size-5" aria-hidden="true" />
                </div>
              </CardContent>
            </Card>

            <Card className="border-border/80">
              <CardContent className="flex items-center justify-between p-4">
                <div>
                  <p className="text-xs font-medium text-muted-foreground">
                    Đang ưu tiên (trang hiện tại)
                  </p>
                  <p className="mt-1 text-2xl font-bold text-foreground tabular-nums">
                    {videosQuery.isLoading ? '—' : activePriorityOnPage}
                  </p>
                </div>
                <div className="flex size-10 items-center justify-center rounded-lg bg-amber-500/12 text-amber-600 dark:text-amber-300">
                  <Pin className="size-5" aria-hidden="true" />
                </div>
              </CardContent>
            </Card>

            <Card className="border-border/80">
              <CardContent className="flex items-center justify-between p-4">
                <div>
                  <p className="text-xs font-medium text-muted-foreground">Phân trang hiện tại</p>
                  <p className="mt-1 text-2xl font-bold text-foreground tabular-nums">
                    {videosQuery.isLoading
                      ? '—'
                      : totalPages > 0
                        ? `${page + 1} / ${totalPages}`
                        : '0 / 0'}
                  </p>
                </div>
                <div className="flex size-10 items-center justify-center rounded-lg bg-muted text-muted-foreground">
                  <ClipboardList className="size-5" aria-hidden="true" />
                </div>
              </CardContent>
            </Card>
          </div>
        )}

        {/* Feedback Banner */}
        {feedback && (
          <Alert className="border-emerald-500/40 bg-emerald-500/10 text-emerald-800 dark:text-emerald-200">
            <CheckCircle2 className="size-4" aria-hidden="true" />
            <AlertTitle className="text-sm font-semibold">Thao tác thành công</AlertTitle>
            <AlertDescription className="flex items-center justify-between gap-2 text-xs">
              <span>{feedback}</span>
              <button
                type="button"
                onClick={() => setFeedback(null)}
                className="cursor-pointer rounded-md p-1 hover:bg-emerald-500/15"
                aria-label="Đóng thông báo"
              >
                <X className="size-3.5" aria-hidden="true" />
              </button>
            </AlertDescription>
          </Alert>
        )}

        {/* Tabs */}
        <div className="flex flex-wrap items-center gap-2 border-b border-border/80 pb-3">
          <Button
            type="button"
            variant={activeTab === 'videos' ? 'default' : 'ghost'}
            size="sm"
            onClick={() => setActiveTab('videos')}
            className="cursor-pointer gap-1.5"
          >
            <Film className="size-4" aria-hidden="true" />
            Danh sách Video
          </Button>
          <Button
            type="button"
            variant={activeTab === 'logs' ? 'default' : 'ghost'}
            size="sm"
            onClick={() => setActiveTab('logs')}
            className="cursor-pointer gap-1.5"
          >
            <ClipboardList className="size-4" aria-hidden="true" />
            Nhật ký kiểm duyệt
          </Button>
        </div>

        {/* Tab Content */}
        {activeTab === 'videos' ? (
          <div className="space-y-4">
            <AdminVideoFilters
              keywordInput={keywordInput}
              userIdInput={userIdInput}
              productIdInput={productIdInput}
              pinnedOnly={pinnedOnly}
              sort={sort}
              hasActiveFilters={hasActiveFilters}
              onKeywordChange={handleKeywordChange}
              onUserIdChange={handleUserIdChange}
              onProductIdChange={handleProductIdChange}
              onPinnedOnlyChange={handlePinnedOnlyChange}
              onSortChange={handleSortChange}
              onResetFilters={handleResetFilters}
            />

            {videosQuery.isLoading ? (
              <div className="space-y-3">
                {Array.from({ length: 4 }).map((_, idx) => (
                  <Skeleton key={idx} className="h-44 w-full rounded-xl" />
                ))}
              </div>
            ) : videosQuery.isError ? (
              <Alert variant="destructive">
                <AlertCircle className="size-4" aria-hidden="true" />
                <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
                  <span>
                    {mapAdminVideoErrorMessage(
                      videosQuery.error,
                      'Không thể tải danh sách video.',
                    )}
                  </span>
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => videosQuery.refetch()}
                  >
                    Thử lại
                  </Button>
                </AlertDescription>
              </Alert>
            ) : videos.length === 0 ? (
              <Card className="border-dashed border-border">
                <CardContent className="flex flex-col items-center justify-center py-14 text-center">
                  <Film className="mb-3 size-9 text-muted-foreground/60" aria-hidden="true" />
                  <p className="text-sm font-semibold text-foreground">
                    Không tìm thấy video nào
                  </p>
                  <p className="mt-1 max-w-md text-xs text-muted-foreground">
                    {hasActiveFilters
                      ? 'Thử thay đổi từ khóa hoặc xóa bộ lọc để xem toàn bộ video trên hệ thống.'
                      : 'Hệ thống hiện chưa có video ngắn nào được đăng tải.'}
                  </p>
                  {hasActiveFilters && (
                    <Button
                      type="button"
                      variant="outline"
                      size="sm"
                      onClick={handleResetFilters}
                      className="mt-4 cursor-pointer"
                    >
                      Xóa bộ lọc
                    </Button>
                  )}
                </CardContent>
              </Card>
            ) : (
              <div className="space-y-3">
                {videos.map((video) => (
                  <AdminVideoCard
                    key={video.id}
                    video={video}
                    onViewDetail={(v) => setSelectedVideoId(v.id)}
                    onEditPriority={handleOpenPriorityDialog}
                    onDelete={handleOpenDeleteVideo}
                  />
                ))}

                <AdminVideoPagination
                  page={pageData?.number ?? page}
                  totalPages={totalPages}
                  totalElements={totalElements}
                  size={pageData?.size ?? PAGE_SIZE}
                  itemLabel="video"
                  isFetching={videosQuery.isFetching}
                  onPageChange={setPage}
                />
              </div>
            )}
          </div>
        ) : (
          <AdminVideoModerationLogsSection />
        )}
      </div>

      {/* Dialogs */}
      <AdminVideoDetailDialog
        videoId={selectedVideoId}
        onClose={() => setSelectedVideoId(null)}
        onEditPriority={handleOpenPriorityDialog}
        onDeleteVideo={handleOpenDeleteVideo}
        onDeleteComment={handleOpenDeleteComment}
      />

      <AdminVideoPinPriorityDialog
        video={priorityTarget}
        isSubmitting={isPrioritySubmitting}
        errorMessage={priorityError}
        onClose={() => {
          setPriorityTarget(null)
          setPriorityError(null)
        }}
        onSave={handleSavePriority}
        onReset={handleResetPriority}
      />

      <AdminVideoDeleteDialog
        target={deleteTarget}
        isSubmitting={isDeleteSubmitting}
        errorMessage={deleteError}
        onClose={() => {
          setDeleteTarget(null)
          setDeleteError(null)
        }}
        onConfirm={handleConfirmDelete}
      />
    </AppShell>
  )
}
