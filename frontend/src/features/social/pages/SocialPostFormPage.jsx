import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { motion, useReducedMotion } from 'framer-motion'
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  EyeOff,
  Loader2,
  Send,
  Sparkles,
} from 'lucide-react'
import { useForm, useWatch } from 'react-hook-form'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { z } from 'zod'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card'
import { Skeleton } from '@/components/ui/skeleton'
import { SocialPostMediaField } from '@/features/social/components/SocialPostMediaField'
import { SocialPostPreview } from '@/features/social/components/SocialPostPreview'
import { SocialProductMultiPicker } from '@/features/social/components/SocialProductMultiPicker'
import {
  useCreateSocialPostMutation,
  useEditableSocialPostQuery,
  useUpdateSocialPostMutation,
} from '@/features/social/hooks/useSocialFeed'
import { mapSocialErrorMessage } from '@/features/social/utils/socialFormatters'
import { useAuth } from '@/hooks/useAuth'
import { cn } from '@/lib/utils'

const MAX_CONTENT_LENGTH = 5000

const postFormSchema = z.object({
  content: z
    .string()
    .max(
      MAX_CONTENT_LENGTH,
      `Nội dung bài viết tối đa ${MAX_CONTENT_LENGTH.toLocaleString('vi-VN')} ký tự.`,
    ),
})

function mapExistingMediaToFieldItem(mediaItem) {
  return {
    localId: `existing-${mediaItem.mediaId}`,
    mediaId: mediaItem.mediaId,
    mediaType: mediaItem.mediaType,
    mimeType: mediaItem.mimeType,
    url: mediaItem.url,
    filename:
      mediaItem.mediaType === 'VIDEO'
        ? `Video #${mediaItem.mediaId}`
        : `Ảnh #${mediaItem.mediaId}`,
    sizeBytes: null,
    status: 'existing',
    progress: 100,
    error: null,
    file: null,
    isObjectUrl: false,
  }
}

function mapExistingProductToPickerItem(product) {
  return {
    id: product.id,
    name: product.name,
    slug: product.slug,
    minPrice: product.minPrice,
    primaryImageUrl: product.primaryImageUrl,
    storeName: product.storeName || null,
    available: product.available !== false,
  }
}

function areOrderedIdsEqual(leftIds, rightIds) {
  if (leftIds.length !== rightIds.length) return false
  for (let i = 0; i < leftIds.length; i += 1) {
    if (String(leftIds[i]) !== String(rightIds[i])) return false
  }
  return true
}

function SocialPostFormEditor({
  isEditMode,
  postId,
  initialPost,
  user,
  onCancel,
  onNavigationGuardChange,
}) {
  const navigate = useNavigate()
  const createMutation = useCreateSocialPostMutation()
  const updateMutation = useUpdateSocialPostMutation()

  const [mediaItems, setMediaItems] = useState(() =>
    (initialPost?.media || []).map(mapExistingMediaToFieldItem),
  )
  const [selectedProducts, setSelectedProducts] = useState(() =>
    (initialPost?.products || []).map(mapExistingProductToPickerItem),
  )
  const [submitError, setSubmitError] = useState(null)

  const {
    register,
    handleSubmit,
    control,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(postFormSchema),
    defaultValues: {
      content: initialPost?.content || '',
    },
  })

  const watchedContent = useWatch({
    control,
    name: 'content',
    defaultValue: initialPost?.content || '',
  })

  const initialSnapshot = useMemo(
    () => ({
      content: (initialPost?.content || '').trim(),
      mediaIds: (initialPost?.media || []).map((item) => item.mediaId),
      productIds: (initialPost?.products || []).map((product) => product.id),
    }),
    [initialPost],
  )

  const isUploadingMedia = useMemo(
    () => mediaItems.some((item) => item.status === 'uploading'),
    [mediaItems],
  )
  const hasMediaError = useMemo(
    () => mediaItems.some((item) => item.status === 'error'),
    [mediaItems],
  )
  const readyMediaIds = useMemo(
    () =>
      mediaItems
        .filter(
          (item) =>
            (item.status === 'existing' || item.status === 'uploaded') &&
            item.mediaId != null,
        )
        .map((item) => item.mediaId),
    [mediaItems],
  )

  const currentTrimmedContent = (watchedContent || '').trim()
  const currentProductIds = useMemo(
    () => selectedProducts.map((product) => product.id),
    [selectedProducts],
  )

  const contentChanged = currentTrimmedContent !== initialSnapshot.content
  const mediaChanged = !areOrderedIdsEqual(readyMediaIds, initialSnapshot.mediaIds)
  const productsChanged = !areOrderedIdsEqual(currentProductIds, initialSnapshot.productIds)
  const hasPendingOrFailedMedia = isUploadingMedia || hasMediaError

  const hasEditChanges = isEditMode
    ? contentChanged || mediaChanged || productsChanged
    : true

  const hasUnsavedChanges = isEditMode
    ? hasEditChanges || hasPendingOrFailedMedia
    : currentTrimmedContent.length > 0 ||
      readyMediaIds.length > 0 ||
      currentProductIds.length > 0 ||
      hasPendingOrFailedMedia

  const isSubmitting = createMutation.isPending || updateMutation.isPending
  const contentLength = (watchedContent || '').length

  useEffect(() => {
    onNavigationGuardChange({ hasUnsavedChanges, isSubmitting })
    return () => {
      onNavigationGuardChange({ hasUnsavedChanges: false, isSubmitting: false })
    }
  }, [hasUnsavedChanges, isSubmitting, onNavigationGuardChange])

  const onSubmit = async (values) => {
    setSubmitError(null)

    if (isEditMode && !hasEditChanges) {
      return
    }

    if (isUploadingMedia) {
      setSubmitError('Vui lòng đợi tất cả ảnh/video tải lên hoàn tất trước khi đăng.')
      return
    }

    if (hasMediaError) {
      setSubmitError(
        'Có tệp media tải lên thất bại. Vui lòng thử tải lại hoặc gỡ tệp lỗi trước khi lưu.',
      )
      return
    }

    const trimmedContent = (values.content || '').trim()
    if (!trimmedContent && readyMediaIds.length === 0) {
      setSubmitError(
        'Bài viết cần có ít nhất nội dung văn bản hoặc 1 ảnh/video đính kèm (không thể chỉ gắn thẻ sản phẩm).',
      )
      return
    }

    if (
      isEditMode &&
      productsChanged &&
      selectedProducts.some((product) => product.available === false)
    ) {
      setSubmitError(
        'Vui lòng gỡ các sản phẩm không còn khả dụng trước khi lưu thay đổi danh sách sản phẩm.',
      )
      return
    }

    const productIds = selectedProducts
      .filter((product) => product.available !== false)
      .map((product) => product.id)

    try {
      if (isEditMode) {
        const payload = {}
        if (contentChanged) {
          payload.content = trimmedContent || null
        }
        if (mediaChanged) {
          payload.mediaIds = readyMediaIds
        }
        if (productsChanged) {
          payload.productIds = productIds
        }

        const res = await updateMutation.mutateAsync({ postId, payload })
        const updated = res?.data
        if (updated?.status === 'HIDDEN') {
          navigate('/feed/me')
        } else {
          navigate(`/feed/posts/${postId}`)
        }
      } else {
        const payload = {
          content: trimmedContent || null,
          mediaIds: readyMediaIds,
          productIds,
        }
        const res = await createMutation.mutateAsync(payload)
        const created = res?.data
        if (created?.id) {
          navigate(`/feed/posts/${created.id}`)
        } else {
          navigate('/feed/me')
        }
      }
    } catch (err) {
      setSubmitError(
        mapSocialErrorMessage(
          err,
          isEditMode
            ? 'Không thể cập nhật bài viết. Vui lòng thử lại.'
            : 'Không thể đăng bài viết. Vui lòng thử lại.',
        ),
      )
    }
  }

  return (
    <form
      onSubmit={handleSubmit(onSubmit)}
      className="grid grid-cols-1 items-start gap-6 lg:grid-cols-12"
      noValidate
    >
      <div className="space-y-5 lg:col-span-7">
        {isEditMode && initialPost?.status === 'HIDDEN' && (
          <Alert className="border-amber-300 bg-amber-50/90 text-amber-950 dark:border-amber-800 dark:bg-amber-950/40 dark:text-amber-100">
            <EyeOff className="size-4" aria-hidden="true" />
            <AlertTitle>Bài viết đang ở trạng thái Ẩn (HIDDEN)</AlertTitle>
            <AlertDescription>
              Bài viết này hiện không hiển thị công khai trên Bảng tin, nhưng bạn vẫn có thể chỉnh
              sửa và lưu thay đổi.
            </AlertDescription>
          </Alert>
        )}

        {submitError && (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể lưu bài viết</AlertTitle>
            <AlertDescription>{submitError}</AlertDescription>
          </Alert>
        )}

        <Card className="border-border/80 shadow-sm">
          <CardHeader className="pb-3">
            <CardTitle className="text-base">Nội dung bài viết</CardTitle>
          </CardHeader>
          <CardContent className="space-y-2">
            <textarea
              {...register('content')}
              rows={6}
              maxLength={MAX_CONTENT_LENGTH}
              disabled={isSubmitting}
              placeholder="Bạn đang nghĩ gì? Hãy chia sẻ đánh giá sản phẩm, mẹo sử dụng hoặc câu chuyện mua sắm của bạn..."
              className={cn(
                'flex min-h-[140px] w-full resize-y rounded-xl border border-input bg-background px-3.5 py-2.5 text-sm leading-relaxed text-foreground shadow-xs transition-[color,box-shadow] placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-50',
                errors.content && 'border-destructive focus-visible:ring-destructive/30',
              )}
            />
            <div className="flex items-center justify-between gap-2 text-xs">
              <span className="text-destructive">{errors.content?.message || ''}</span>
              <span
                className={cn(
                  'tabular-nums',
                  contentLength > MAX_CONTENT_LENGTH * 0.9
                    ? 'font-medium text-amber-600 dark:text-amber-400'
                    : 'text-muted-foreground',
                )}
              >
                {contentLength.toLocaleString('vi-VN')}/
                {MAX_CONTENT_LENGTH.toLocaleString('vi-VN')} ký tự
              </span>
            </div>
          </CardContent>
        </Card>

        <Card className="border-border/80 shadow-sm">
          <CardContent className="p-5 sm:p-6">
            <SocialPostMediaField
              items={mediaItems}
              onItemsChange={setMediaItems}
              disabled={isSubmitting}
            />
          </CardContent>
        </Card>

        <Card className="border-border/80 shadow-sm">
          <CardContent className="p-5 sm:p-6">
            <SocialProductMultiPicker
              selectedProducts={selectedProducts}
              onChange={setSelectedProducts}
              disabled={isSubmitting}
            />
          </CardContent>
        </Card>

        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-border bg-card p-4 shadow-xs">
          <div className="flex items-center gap-2 text-xs text-muted-foreground">
            <CheckCircle2 className="size-4 text-primary" aria-hidden="true" />
            <span>
              {isEditMode
                ? !hasEditChanges
                  ? 'Chưa có thay đổi nào để lưu.'
                  : 'Chỉ các phần bạn thay đổi mới được cập nhật lên máy chủ.'
                : 'Bài viết sẽ được đăng công khai trên Social Feed.'}
            </span>
          </div>
          <div className="flex items-center gap-2">
            <Button
              type="button"
              variant="outline"
              disabled={isSubmitting}
              onClick={onCancel}
              className="cursor-pointer"
            >
              Hủy
            </Button>
            <Button
              type="submit"
              disabled={isSubmitting || isUploadingMedia || (isEditMode && !hasEditChanges)}
              className="cursor-pointer"
            >
              {isSubmitting ? (
                <>
                  <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                  {isEditMode ? 'Đang lưu...' : 'Đang đăng...'}
                </>
              ) : (
                <>
                  <Send className="size-4" aria-hidden="true" />
                  {isEditMode ? 'Lưu thay đổi' : 'Đăng bài viết'}
                </>
              )}
            </Button>
          </div>
        </div>
      </div>

      <div className="lg:sticky lg:top-20 lg:col-span-5">
        <SocialPostPreview
          author={user}
          content={watchedContent}
          mediaItems={mediaItems}
          selectedProducts={selectedProducts}
        />
      </div>
    </form>
  )
}

export function SocialPostFormPage() {
  const { postId } = useParams()
  const isEditMode = Boolean(postId)
  const navigate = useNavigate()
  const { user, isLoading: isAuthLoading } = useAuth()
  const shouldReduceMotion = useReducedMotion()
  const navigationGuardRef = useRef({ hasUnsavedChanges: false, isSubmitting: false })

  const editablePostQuery = useEditableSocialPostQuery(
    isEditMode ? postId : null,
    user?.id ?? user?.userId,
  )

  const handleNavigationGuardChange = useCallback((nextGuard) => {
    navigationGuardRef.current = nextGuard
  }, [])

  const handleSafeBack = useCallback(() => {
    const { hasUnsavedChanges, isSubmitting } = navigationGuardRef.current
    if (isSubmitting) return
    if (
      hasUnsavedChanges &&
      !window.confirm('Bạn có thay đổi chưa lưu. Bạn có chắc muốn rời khỏi trang này?')
    ) {
      return
    }
    navigate(isEditMode ? '/feed/me' : '/feed')
  }, [isEditMode, navigate])

  const pageContent = (
    <div className="mx-auto max-w-6xl space-y-6 pb-10">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-3">
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={handleSafeBack}
            className="cursor-pointer"
          >
            <ArrowLeft className="size-4" aria-hidden="true" />
            Quay lại
          </Button>
          <div>
            <h1 className="text-xl font-bold tracking-tight text-foreground sm:text-2xl">
              {isEditMode ? 'Chỉnh sửa bài viết' : 'Tạo bài viết mới'}
            </h1>
            <p className="text-xs text-muted-foreground sm:text-sm">
              {isEditMode
                ? 'Cập nhật nội dung, media hoặc sản phẩm gắn thẻ cho bài viết của bạn.'
                : 'Chia sẻ trải nghiệm, hình ảnh, video và gắn thẻ sản phẩm SmartShop.'}
            </p>
          </div>
        </div>

        <Badge variant="secondary" className="gap-1.5">
          <Sparkles className="size-3.5 text-primary" aria-hidden="true" />
          SmartShop Social
        </Badge>
      </div>

      {isEditMode && (isAuthLoading || editablePostQuery.isLoading) ? (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <Card className="lg:col-span-7">
            <CardContent className="space-y-4 p-6">
              <Skeleton className="h-6 w-44" />
              <Skeleton className="h-36 w-full rounded-xl" />
              <Skeleton className="h-32 w-full rounded-xl" />
              <Skeleton className="h-44 w-full rounded-xl" />
            </CardContent>
          </Card>
          <Card className="lg:col-span-5">
            <CardContent className="space-y-4 p-6">
              <Skeleton className="h-5 w-32" />
              <Skeleton className="h-48 w-full rounded-xl" />
            </CardContent>
          </Card>
        </div>
      ) : isEditMode && editablePostQuery.isError ? (
        <Card className="border-destructive/40">
          <CardContent className="space-y-4 p-6">
            <Alert variant="destructive">
              <AlertCircle className="size-4" aria-hidden="true" />
              <AlertTitle>Không thể mở trình chỉnh sửa</AlertTitle>
              <AlertDescription>
                {editablePostQuery.error?.message ||
                  'Không tìm thấy bài viết hoặc bạn không có quyền chỉnh sửa bài viết này.'}
              </AlertDescription>
            </Alert>
            <div className="flex flex-wrap gap-2">
              <Button asChild variant="outline" size="sm">
                <Link to="/feed/me">Về bài viết của tôi</Link>
              </Button>
              <Button asChild size="sm">
                <Link to="/feed">Về bảng tin</Link>
              </Button>
            </div>
          </CardContent>
        </Card>
      ) : (
        <SocialPostFormEditor
          key={isEditMode ? String(editablePostQuery.data?.id || postId) : 'create'}
          isEditMode={isEditMode}
          postId={postId}
          initialPost={isEditMode ? editablePostQuery.data : null}
          user={user}
          onCancel={handleSafeBack}
          onNavigationGuardChange={handleNavigationGuardChange}
        />
      )}
    </div>
  )

  return (
    <AppShell>
      {shouldReduceMotion ? (
        pageContent
      ) : (
        <motion.div
          initial={{ opacity: 0, y: 10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.22, ease: 'easeOut' }}
        >
          {pageContent}
        </motion.div>
      )}
    </AppShell>
  )
}
