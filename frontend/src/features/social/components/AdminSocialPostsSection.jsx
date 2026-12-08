import { useEffect, useState } from 'react'
import { AlertCircle, Inbox, RefreshCw } from 'lucide-react'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { AdminSocialPagination } from '@/features/social/components/AdminSocialPagination'
import { AdminSocialPostCard } from '@/features/social/components/AdminSocialPostCard'
import { AdminSocialPostDetailDialog } from '@/features/social/components/AdminSocialPostDetailDialog'
import { AdminSocialPostFilters } from '@/features/social/components/AdminSocialPostFilters'
import { useAdminSocialPostsQuery } from '@/features/social/hooks/useAdminSocialModeration'
import { mapSocialErrorMessage } from '@/features/social/utils/socialFormatters'

const DEBOUNCE_MS = 300

function parsePositiveIntegerInput(rawValue) {
  const trimmed = String(rawValue ?? '').trim()
  if (!trimmed) {
    return { valid: true, value: '' }
  }
  if (!/^\d+$/.test(trimmed)) {
    return { valid: false, value: '' }
  }
  const num = Number(trimmed)
  if (!Number.isSafeInteger(num) || num <= 0) {
    return { valid: false, value: '' }
  }
  return { valid: true, value: trimmed }
}

export function AdminSocialPostsSection() {
  const [keywordInput, setKeywordInput] = useState('')
  const [debouncedKeyword, setDebouncedKeyword] = useState('')
  const [authorUserIdInput, setAuthorUserIdInput] = useState('')
  const [debouncedAuthorId, setDebouncedAuthorId] = useState('')
  const [status, setStatus] = useState('')
  const [hasMedia, setHasMedia] = useState('')
  const [sort, setSort] = useState('newest')
  const [size, setSize] = useState(20)
  const [page, setPage] = useState(0)
  const [selectedPostId, setSelectedPostId] = useState(null)

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedKeyword((prev) => {
        const next = keywordInput.trim()
        if (prev !== next) {
          setPage(0)
        }
        return next
      })
    }, DEBOUNCE_MS)
    return () => window.clearTimeout(timer)
  }, [keywordInput])

  const liveAuthorCheck = parsePositiveIntegerInput(authorUserIdInput)

  useEffect(() => {
    const timer = window.setTimeout(() => {
      const parsed = parsePositiveIntegerInput(authorUserIdInput)
      if (!parsed.valid) return
      setDebouncedAuthorId((prev) => {
        if (prev !== parsed.value) {
          setPage(0)
        }
        return parsed.value
      })
    }, DEBOUNCE_MS)
    return () => window.clearTimeout(timer)
  }, [authorUserIdInput])

  const isAuthorIdValid = liveAuthorCheck.valid
  const isAuthorPendingDebounce =
    isAuthorIdValid && liveAuthorCheck.value !== debouncedAuthorId
  const isKeywordPendingDebounce = keywordInput.trim() !== debouncedKeyword

  const postsQuery = useAdminSocialPostsQuery({
    keyword: debouncedKeyword,
    status,
    authorUserId: debouncedAuthorId,
    hasMedia,
    page,
    size,
    sort,
    enabled: isAuthorIdValid,
  })

  const pageData = postsQuery.data
  const posts = pageData?.content || []
  const totalElements = pageData?.totalElements ?? 0
  const totalPages = pageData?.totalPages ?? 0

  const hasActiveFilters = Boolean(
    keywordInput.trim() ||
      authorUserIdInput.trim() ||
      status ||
      hasMedia ||
      sort !== 'newest',
  )

  const handleStatusChange = (nextStatus) => {
    if (nextStatus === status) return
    setStatus(nextStatus)
    setPage(0)
  }

  const handleHasMediaChange = (nextHasMedia) => {
    if (nextHasMedia === hasMedia) return
    setHasMedia(nextHasMedia)
    setPage(0)
  }

  const handleSortChange = (nextSort) => {
    if (nextSort === sort) return
    setSort(nextSort)
    setPage(0)
  }

  const handleSizeChange = (nextSize) => {
    if (nextSize === size) return
    setSize(nextSize)
    setPage(0)
  }

  const handleResetFilters = () => {
    setKeywordInput('')
    setDebouncedKeyword('')
    setAuthorUserIdInput('')
    setDebouncedAuthorId('')
    setStatus('')
    setHasMedia('')
    setSort('newest')
    setPage(0)
  }

  return (
    <div className="space-y-4">
      <AdminSocialPostFilters
        keywordInput={keywordInput}
        status={status}
        hasMedia={hasMedia}
        authorUserIdInput={authorUserIdInput}
        authorIdError={!isAuthorIdValid}
        sort={sort}
        size={size}
        hasActiveFilters={hasActiveFilters}
        isFetching={postsQuery.isFetching}
        onKeywordChange={setKeywordInput}
        onStatusChange={handleStatusChange}
        onHasMediaChange={handleHasMediaChange}
        onAuthorUserIdChange={setAuthorUserIdInput}
        onSortChange={handleSortChange}
        onSizeChange={handleSizeChange}
        onResetFilters={handleResetFilters}
        onRefresh={() => postsQuery.refetch()}
      />

      {!isAuthorIdValid ? (
        <Alert variant="destructive" className="rounded-2xl">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertTitle>Author User ID không hợp lệ</AlertTitle>
          <AlertDescription className="mt-1 flex flex-wrap items-center justify-between gap-2">
            <span>Author User ID phải là số nguyên dương (ví dụ: 12).</span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => {
                setAuthorUserIdInput('')
                setDebouncedAuthorId('')
                setPage(0)
              }}
              className="cursor-pointer bg-card"
            >
              Xóa Author ID
            </Button>
          </AlertDescription>
        </Alert>
      ) : postsQuery.isLoading || isAuthorPendingDebounce || isKeywordPendingDebounce ? (
        <div className="space-y-4">
          {Array.from({ length: 3 }).map((_, idx) => (
            <Card key={idx} className="border-border/80">
              <CardContent className="space-y-3 p-5">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <Skeleton className="h-5 w-44" />
                  <Skeleton className="h-8 w-28" />
                </div>
                <Skeleton className="h-4 w-72" />
                <Skeleton className="h-16 w-full rounded-xl" />
              </CardContent>
            </Card>
          ))}
        </div>
      ) : postsQuery.isError ? (
        <Alert variant="destructive" className="rounded-2xl">
          <AlertCircle className="size-4" aria-hidden="true" />
          <AlertTitle>Không thể tải danh sách bài viết</AlertTitle>
          <AlertDescription className="mt-1 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <span>
              {mapSocialErrorMessage(
                postsQuery.error,
                'Đã xảy ra lỗi khi tải danh sách bài viết Social.',
              )}
            </span>
            <Button
              type="button"
              variant="outline"
              size="sm"
              onClick={() => postsQuery.refetch()}
              className="w-fit cursor-pointer bg-card"
            >
              <RefreshCw className="size-3.5" aria-hidden="true" />
              Thử lại
            </Button>
          </AlertDescription>
        </Alert>
      ) : posts.length === 0 ? (
        <Card className="border-dashed border-border bg-card/60">
          <CardContent className="flex flex-col items-center justify-center px-6 py-12 text-center">
            <div className="mb-3 flex size-12 items-center justify-center rounded-2xl bg-muted text-muted-foreground">
              <Inbox className="size-6" aria-hidden="true" />
            </div>
            <h2 className="text-base font-semibold text-foreground">
              Không tìm thấy bài viết nào
            </h2>
            <p className="mt-1 max-w-md text-sm text-muted-foreground">
              {hasActiveFilters
                ? 'Không có bài viết nào khớp với bộ lọc hiện tại. Hãy thử thay đổi hoặc xóa bộ lọc.'
                : 'Chưa có bài viết Social nào trên hệ thống.'}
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
        <div className="space-y-4">
          {posts.map((post) => (
            <AdminSocialPostCard
              key={post.id}
              post={post}
              onSelectPost={setSelectedPostId}
            />
          ))}

          <AdminSocialPagination
            page={pageData?.number ?? page}
            totalPages={totalPages}
            totalElements={totalElements}
            size={pageData?.size ?? size}
            itemLabel="bài viết"
            isFetching={postsQuery.isFetching}
            onPageChange={setPage}
          />
        </div>
      )}

      <AdminSocialPostDetailDialog
        open={Boolean(selectedPostId)}
        postId={selectedPostId}
        onClose={() => setSelectedPostId(null)}
      />
    </div>
  )
}
