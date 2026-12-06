import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { useForm, useWatch } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import {
  AlertCircle,
  Camera,
  CheckCircle2,
  ExternalLink,
  ImagePlus,
  Loader2,
  Lock,
  RotateCcw,
  Save,
  Store,
  Upload,
  X,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription, AlertTitle } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { Input } from '@/components/ui/input'
import { Label } from '@/components/ui/label'
import { Skeleton } from '@/components/ui/skeleton'
import { useMediaUpload } from '@/features/media/hooks/useMediaUpload'
import {
  getDefaultAcceptForPurpose,
  validateMediaFile,
} from '@/features/media/utils/mediaValidation'
import { CONVERSATIONS_QUERY_KEY } from '@/features/chat/hooks/useChat'
import { storeApi } from '@/features/store/api/storeApi'
import { StoreLogoCropDialog } from '@/features/store/components/StoreLogoCropDialog'
import { StorePreviewCard } from '@/features/store/components/StorePreviewCard'
import {
  formatDateTime,
  StoreStatusBadge,
} from '@/features/store/components/StoreStatusBadge'
import { useUpdateMyStoreCoverMutation } from '@/features/store/hooks/useStore'
import { updateStoreSchema } from '@/features/store/schemas/storeSchemas'

const MY_STORE_KEY = ['seller', 'store', 'me']
const MAX_DESCRIPTION_LENGTH = 5000

function HeaderStoreLogo({ url, name }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const trimmed = url?.trim()
  const showImage = Boolean(trimmed) && failedUrl !== trimmed

  if (showImage) {
    return (
      <img
        src={trimmed}
        alt={name ? `Logo ${name}` : 'Logo cửa hàng'}
        onError={() => setFailedUrl(trimmed)}
        className="size-14 shrink-0 rounded-xl border border-border bg-white object-cover shadow-xs"
      />
    )
  }

  return (
    <span className="flex size-14 shrink-0 items-center justify-center rounded-xl border border-blue-200 bg-secondary text-primary">
      <Store className="size-6" aria-hidden="true" />
    </span>
  )
}

function LogoUploadPreview({ url, name, onChooseClick }) {
  const [failedUrl, setFailedUrl] = useState(null)
  const trimmed = url?.trim()
  const showImage = Boolean(trimmed) && failedUrl !== trimmed

  return (
    <div className="flex flex-col gap-4 rounded-xl border border-border bg-muted/30 p-4 sm:flex-row sm:items-center sm:justify-between">
      <div className="flex min-w-0 items-center gap-3.5">
        {showImage ? (
          <img
            src={trimmed}
            alt={name ? `Logo ${name}` : 'Logo cửa hàng'}
            onError={() => setFailedUrl(trimmed)}
            className="size-16 shrink-0 rounded-xl border border-border bg-white object-cover shadow-xs"
          />
        ) : (
          <span className="flex size-16 shrink-0 items-center justify-center rounded-xl border border-dashed border-border bg-background text-muted-foreground">
            <Store className="size-7" aria-hidden="true" />
          </span>
        )}
        <div className="min-w-0 text-xs">
          <p className="font-semibold text-foreground">
            {showImage
              ? 'Logo cửa hàng hiện tại'
              : trimmed
                ? 'Không thể tải ảnh logo hiện tại'
                : 'Chưa có logo cửa hàng'}
          </p>
          <p className="mt-1 text-muted-foreground">
            Hỗ trợ ảnh JPG, PNG, WebP (tối đa 5 MB). Ảnh sẽ được cắt theo tỷ lệ 1:1.
          </p>
        </div>
      </div>

      <Button
        type="button"
        variant="outline"
        size="sm"
        onClick={onChooseClick}
        className="w-full shrink-0 cursor-pointer sm:w-auto"
      >
        {showImage ? (
          <>
            <Camera className="size-4" aria-hidden="true" />
            Thay đổi logo
          </>
        ) : (
          <>
            <Upload className="size-4" aria-hidden="true" />
            Tải logo lên
          </>
        )}
      </Button>
    </div>
  )
}

export function SellerStorePage() {
  const queryClient = useQueryClient()
  const fileInputRef = useRef(null)
  const coverInputRef = useRef(null)
  const initializedStoreIdRef = useRef(null)
  const [feedback, setFeedback] = useState(null)
  const [logoError, setLogoError] = useState(null)
  const [coverError, setCoverError] = useState(null)
  const [coverImgFailed, setCoverImgFailed] = useState(false)
  const [cropFile, setCropFile] = useState(null)

  const updateCoverMutation = useUpdateMyStoreCoverMutation()
  const coverUpload = useMediaUpload({
    purpose: 'STORE_COVER',
    maxFiles: 1,
    onUploadSuccess: async (payload) => {
      try {
        await updateCoverMutation.mutateAsync(payload.mediaId)
        setCoverError(null)
        setCoverImgFailed(false)
        setFeedback({
          type: 'success',
          message: 'Đã cập nhật ảnh bìa (banner) cửa hàng thành công.',
        })
      } catch (err) {
        setCoverError(err?.message || 'Không thể lưu ảnh bìa cửa hàng.')
      } finally {
        coverUpload.reset()
      }
    },
    onUploadError: (err) => {
      setCoverError(err?.message || 'Tải lên ảnh bìa thất bại.')
    },
  })

  const storeQuery = useQuery({
    queryKey: MY_STORE_KEY,
    queryFn: async () => {
      const res = await storeApi.getMyStore()
      return res.data
    },
  })

  const store = storeQuery.data

  const {
    register,
    handleSubmit,
    reset,
    control,
    setError,
    formState: { errors, isDirty },
  } = useForm({
    resolver: zodResolver(updateStoreSchema),
    defaultValues: {
      storeName: '',
      description: '',
      logoUrl: '',
      contactEmail: '',
      contactPhone: '',
    },
  })

  const watchedValues = useWatch({ control })

  useEffect(() => {
    if (store && initializedStoreIdRef.current !== store.id) {
      initializedStoreIdRef.current = store.id
      reset({
        storeName: store.storeName || '',
        description: store.description || '',
        logoUrl: store.logoUrl || '',
        contactEmail: store.contactEmail || '',
        contactPhone: store.contactPhone || '',
      })
    }
  }, [store, reset])

  // Warn before closing/refreshing browser tab with unsaved changes
  useEffect(() => {
    if (!isDirty) return undefined
    const handleBeforeUnload = (event) => {
      event.preventDefault()
      event.returnValue = ''
    }
    window.addEventListener('beforeunload', handleBeforeUnload)
    return () => window.removeEventListener('beforeunload', handleBeforeUnload)
  }, [isDirty])

  const updateMutation = useMutation({
    mutationFn: (values) =>
      storeApi.updateMyStore({
        storeName: values.storeName.trim(),
        description: values.description?.trim() || '',
        logoUrl: store?.logoUrl?.trim() || '',
        contactEmail: values.contactEmail?.trim() || '',
        contactPhone: values.contactPhone?.trim() || '',
      }),
    onMutate: () => setFeedback(null),
    onSuccess: (res) => {
      queryClient.setQueryData(MY_STORE_KEY, res.data)
      if (res.data) {
        reset({
          storeName: res.data.storeName || '',
          description: res.data.description || '',
          logoUrl: res.data.logoUrl || '',
          contactEmail: res.data.contactEmail || '',
          contactPhone: res.data.contactPhone || '',
        })
      }
      setFeedback({
        type: 'success',
        message: 'Đã cập nhật thông tin cửa hàng thành công.',
      })
    },
    onError: (err) => {
      if (err?.fieldErrors) {
        for (const [field, msg] of Object.entries(err.fieldErrors)) {
          if (
            field === 'storeName' ||
            field === 'description' ||
            field === 'logoUrl' ||
            field === 'contactEmail' ||
            field === 'contactPhone'
          ) {
            setError(field, { type: 'server', message: msg })
          }
        }
      }
      setFeedback({
        type: 'error',
        message: err?.message || 'Không thể cập nhật thông tin cửa hàng.',
      })
    },
  })

  const onSubmit = (values) => {
    if (updateMutation.isPending || !isDirty) return
    updateMutation.mutate(values)
  }

  const handleResetChanges = () => {
    if (!store) return
    setFeedback(null)
    reset({
      storeName: store.storeName || '',
      description: store.description || '',
      logoUrl: store.logoUrl || '',
      contactEmail: store.contactEmail || '',
      contactPhone: store.contactPhone || '',
    })
  }

  const handleOpenLogoPicker = () => {
    setLogoError(null)
    fileInputRef.current?.click()
  }

  const handleLogoFileChange = (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return

    const check = validateMediaFile(file, 'STORE_LOGO')
    if (!check.valid) {
      setLogoError(check.message)
      return
    }

    setLogoError(null)
    setCropFile(file)
  }

  const handleCoverFileChange = async (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return

    setCoverError(null)
    coverUpload.clearValidationError()
    coverUpload.reset()
    await coverUpload.uploadFiles([file])
  }

  const handleLogoUpdateSuccess = (updatedStore) => {
    setCropFile(null)
    setLogoError(null)
    queryClient.setQueryData(MY_STORE_KEY, updatedStore)
    if (updatedStore?.id) {
      queryClient.invalidateQueries({ queryKey: ['store', updatedStore.id] })
    }
    queryClient.invalidateQueries({ queryKey: CONVERSATIONS_QUERY_KEY })
    queryClient.invalidateQueries({ queryKey: ['chat', 'messages'] })
    setFeedback({
      type: 'success',
      message: 'Đã cập nhật logo cửa hàng thành công.',
    })
  }

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h1 className="text-2xl font-bold tracking-tight text-foreground">
              Cửa hàng của tôi
            </h1>
            <p className="mt-1 text-sm text-muted-foreground">
              Quản lý hồ sơ gian hàng và xem trước thông tin hiển thị trên SmartShop.
            </p>
          </div>
          {store?.id && (
            <Button asChild variant="outline" size="sm" className="cursor-pointer">
              <Link to={`/stores/${store.id}`}>
                <ExternalLink className="size-4" aria-hidden="true" />
                Xem trang cửa hàng
              </Link>
            </Button>
          )}
        </div>

        {feedback && (
          <Alert
            variant={feedback.type === 'error' ? 'destructive' : 'default'}
            className={
              feedback.type === 'success'
                ? 'border-emerald-500/40 bg-emerald-500/10 text-emerald-800 dark:text-emerald-300'
                : undefined
            }
          >
            {feedback.type === 'success' ? (
              <CheckCircle2 className="size-4" aria-hidden="true" />
            ) : (
              <AlertCircle className="size-4" aria-hidden="true" />
            )}
            <div className="flex flex-1 items-start justify-between gap-2">
              <div>
                <AlertTitle>
                  {feedback.type === 'success' ? 'Thành công' : 'Có lỗi xảy ra'}
                </AlertTitle>
                <AlertDescription className="text-current/90">
                  {feedback.message}
                </AlertDescription>
              </div>
              <button
                type="button"
                aria-label="Đóng thông báo"
                onClick={() => setFeedback(null)}
                className="cursor-pointer rounded p-1 hover:bg-black/5"
              >
                <X className="size-4" aria-hidden="true" />
              </button>
            </div>
          </Alert>
        )}

        {storeQuery.isLoading ? (
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            <Card className="border-border/80 lg:col-span-8">
              <CardContent className="space-y-4 p-6">
                <Skeleton className="h-14 w-full" />
                <Skeleton className="h-10 w-full" />
                <Skeleton className="h-28 w-full" />
              </CardContent>
            </Card>
            <Card className="border-border/80 lg:col-span-4">
              <CardContent className="space-y-4 p-6">
                <Skeleton className="h-40 w-full" />
              </CardContent>
            </Card>
          </div>
        ) : storeQuery.isError ? (
          <Alert variant="destructive">
            <AlertCircle className="size-4" aria-hidden="true" />
            <AlertTitle>Không thể tải cửa hàng</AlertTitle>
            <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
              <span>{storeQuery.error?.message || 'Vui lòng thử lại sau.'}</span>
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={() => storeQuery.refetch()}
                className="cursor-pointer"
              >
                <RotateCcw className="size-3.5" aria-hidden="true" />
                Thử lại
              </Button>
            </AlertDescription>
          </Alert>
        ) : store ? (
          <div className="space-y-6">
            {/* Store Header */}
            <Card className="border-border/80 shadow-sm">
              <CardHeader className="py-5">
                <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
                  <div className="flex min-w-0 items-center gap-3.5">
                    <HeaderStoreLogo url={store.logoUrl} name={store.storeName} />
                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <CardTitle className="truncate text-xl">
                          {store.storeName}
                        </CardTitle>
                        {isDirty && (
                          <Badge variant="outline" className="border-amber-300 bg-amber-50 text-amber-800">
                            Chưa lưu thay đổi
                          </Badge>
                        )}
                      </div>
                      <CardDescription className="mt-1 flex flex-wrap items-center gap-x-2 gap-y-0.5 text-xs">
                        <span>
                          Slug: <span className="font-mono">{store.slug}</span>
                        </span>
                        <span>•</span>
                        <span>Tạo lúc: {formatDateTime(store.createdAt)}</span>
                      </CardDescription>
                    </div>
                  </div>
                  <StoreStatusBadge status={store.status} />
                </div>
              </CardHeader>
            </Card>

            {/* 2-Column Seller Center Workspace */}
            <div className="grid grid-cols-1 items-start gap-6 lg:grid-cols-12">
              {/* Left Column: Main Form */}
              <Card className="border-border/80 shadow-sm lg:col-span-8">
                <CardContent className="p-5 sm:p-6">
                  <form onSubmit={handleSubmit(onSubmit)} className="space-y-7" noValidate>
                    {/* Section 1: Thông tin cơ bản */}
                    <section aria-labelledby="store-basic-heading" className="space-y-4">
                      <div className="border-b border-border/60 pb-2">
                        <h2 id="store-basic-heading" className="text-base font-bold text-foreground">
                          Thông tin cơ bản
                        </h2>
                        <p className="text-xs text-muted-foreground">
                          Tên hiển thị và giới thiệu tổng quan về gian hàng của bạn.
                        </p>
                      </div>

                      <div className="grid gap-4 sm:grid-cols-2">
                        <div className="space-y-1.5 sm:col-span-2">
                          <Label htmlFor="storeName">
                            Tên cửa hàng <span className="text-destructive">*</span>
                          </Label>
                          <Input
                            id="storeName"
                            disabled={updateMutation.isPending}
                            aria-invalid={Boolean(errors.storeName)}
                            {...register('storeName')}
                          />
                          {errors.storeName && (
                            <p role="alert" className="text-xs font-medium text-destructive">
                              {errors.storeName.message}
                            </p>
                          )}
                        </div>

                        <div className="space-y-1.5 sm:col-span-2">
                          <div className="flex items-center justify-between gap-2">
                            <Label className="inline-flex items-center gap-1.5 text-muted-foreground">
                              <Lock className="size-3.5" aria-hidden="true" />
                              Slug cửa hàng
                            </Label>
                            <span className="text-[11px] text-muted-foreground">
                              Không thể chỉnh sửa
                            </span>
                          </div>
                          <div className="rounded-lg border border-border/70 bg-muted/40 px-3 py-2 font-mono text-xs text-muted-foreground">
                            {store.slug}
                          </div>
                        </div>

                        <div className="space-y-1.5 sm:col-span-2">
                          <div className="flex items-center justify-between gap-2">
                            <Label htmlFor="description">Mô tả cửa hàng</Label>
                            <span className="text-xs text-muted-foreground tabular-nums">
                              {(watchedValues?.description || '').length}/{MAX_DESCRIPTION_LENGTH}
                            </span>
                          </div>
                          <textarea
                            id="description"
                            rows={4}
                            disabled={updateMutation.isPending}
                            placeholder="Giới thiệu về cửa hàng, sản phẩm chủ đạo và chính sách hỗ trợ..."
                            aria-invalid={Boolean(errors.description)}
                            className="w-full min-w-0 rounded-lg border border-input bg-transparent px-3 py-2 text-sm transition-colors outline-none placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 disabled:cursor-not-allowed disabled:opacity-50 aria-invalid:border-destructive"
                            {...register('description')}
                          />
                          {errors.description && (
                            <p role="alert" className="text-xs font-medium text-destructive">
                              {errors.description.message}
                            </p>
                          )}
                        </div>
                      </div>
                    </section>

                    {/* Section 2: Thông tin liên hệ */}
                    <section aria-labelledby="store-contact-heading" className="space-y-4">
                      <div className="border-b border-border/60 pb-2">
                        <h2 id="store-contact-heading" className="text-base font-bold text-foreground">
                          Thông tin liên hệ
                        </h2>
                        <p className="text-xs text-muted-foreground">
                          Kênh liên hệ hiển thị để khách hàng trao đổi khi cần hỗ trợ.
                        </p>
                      </div>

                      <div className="grid gap-4 sm:grid-cols-2">
                        <div className="space-y-1.5">
                          <Label htmlFor="contactEmail">Email liên hệ</Label>
                          <Input
                            id="contactEmail"
                            type="email"
                            disabled={updateMutation.isPending}
                            placeholder="store@example.com"
                            aria-invalid={Boolean(errors.contactEmail)}
                            {...register('contactEmail')}
                          />
                          {errors.contactEmail && (
                            <p role="alert" className="text-xs font-medium text-destructive">
                              {errors.contactEmail.message}
                            </p>
                          )}
                        </div>

                        <div className="space-y-1.5">
                          <Label htmlFor="contactPhone">Số điện thoại liên hệ</Label>
                          <Input
                            id="contactPhone"
                            disabled={updateMutation.isPending}
                            placeholder="0909123456"
                            aria-invalid={Boolean(errors.contactPhone)}
                            {...register('contactPhone')}
                          />
                          {errors.contactPhone && (
                            <p role="alert" className="text-xs font-medium text-destructive">
                              {errors.contactPhone.message}
                            </p>
                          )}
                        </div>
                      </div>
                    </section>

                    {/* Section 3: Hình ảnh cửa hàng */}
                    <section aria-labelledby="store-media-heading" className="space-y-4">
                      <div className="border-b border-border/60 pb-2">
                        <h2 id="store-media-heading" className="text-base font-bold text-foreground">
                          Hình ảnh cửa hàng
                        </h2>
                        <p className="text-xs text-muted-foreground">
                          Logo đại diện giúp khách hàng nhận diện thương hiệu của bạn.
                        </p>
                      </div>

                      <input
                        ref={fileInputRef}
                        type="file"
                        accept={getDefaultAcceptForPurpose('STORE_LOGO')}
                        onChange={handleLogoFileChange}
                        className="hidden"
                        aria-label="Chọn tệp ảnh logo cửa hàng"
                      />

                      <LogoUploadPreview
                        url={store.logoUrl}
                        name={store.storeName}
                        onChooseClick={handleOpenLogoPicker}
                      />

                      {logoError && (
                        <Alert variant="destructive">
                          <AlertCircle className="size-4" aria-hidden="true" />
                          <AlertDescription>{logoError}</AlertDescription>
                        </Alert>
                      )}

                      <div className="space-y-3 border-t border-border/60 pt-4">
                        <div className="flex flex-wrap items-center justify-between gap-2">
                          <div>
                            <p className="text-sm font-medium text-foreground">
                              Ảnh bìa cửa hàng (Banner)
                            </p>
                            <p className="text-xs text-muted-foreground">
                              Hiển thị ở đầu trang Shop công khai (JPG, PNG, WebP tối đa 5MB).
                            </p>
                          </div>
                          <Button
                            type="button"
                            variant="outline"
                            size="sm"
                            disabled={coverUpload.isUploading || updateCoverMutation.isPending}
                            onClick={() => coverInputRef.current?.click()}
                            className="cursor-pointer"
                          >
                            {coverUpload.isUploading || updateCoverMutation.isPending ? (
                              <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                            ) : (
                              <ImagePlus className="size-3.5" aria-hidden="true" />
                            )}
                            {store.coverUrl ? 'Đổi ảnh bìa' : 'Tải ảnh bìa'}
                          </Button>
                        </div>

                        <input
                          ref={coverInputRef}
                          type="file"
                          accept={getDefaultAcceptForPurpose('STORE_COVER')}
                          onChange={handleCoverFileChange}
                          className="hidden"
                          aria-label="Chọn tệp ảnh bìa cửa hàng"
                        />

                        <div className="relative h-36 w-full overflow-hidden rounded-xl border border-border bg-gradient-to-r from-[#060B18] via-slate-900 to-blue-950">
                          {store.coverUrl && !coverImgFailed ? (
                            <img
                              src={store.coverUrl}
                              alt={`Banner ${store.storeName}`}
                              onError={() => setCoverImgFailed(true)}
                              className="h-full w-full object-cover"
                            />
                          ) : (
                            <div className="flex h-full w-full flex-col items-center justify-center gap-1 text-slate-300">
                              <ImagePlus className="size-6 opacity-70" aria-hidden="true" />
                              <span className="text-xs">Chưa có ảnh bìa — đang dùng banner mặc định</span>
                            </div>
                          )}
                        </div>

                        {(coverError || coverUpload.validationError) && (
                          <Alert variant="destructive">
                            <AlertCircle className="size-4" aria-hidden="true" />
                            <AlertDescription>{coverError || coverUpload.validationError}</AlertDescription>
                          </Alert>
                        )}
                      </div>
                    </section>

                    {/* Form Actions */}
                    <div className="flex flex-wrap items-center justify-end gap-2.5 border-t border-border/60 pt-4">
                      {isDirty && (
                        <Button
                          type="button"
                          variant="outline"
                          disabled={updateMutation.isPending}
                          onClick={handleResetChanges}
                          className="cursor-pointer"
                        >
                          <RotateCcw className="size-4" aria-hidden="true" />
                          Hoàn tác
                        </Button>
                      )}
                      <Button
                        type="submit"
                        disabled={!isDirty || updateMutation.isPending}
                        className="cursor-pointer"
                      >
                        {updateMutation.isPending ? (
                          <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                        ) : (
                          <Save className="size-4" aria-hidden="true" />
                        )}
                        Lưu thay đổi
                      </Button>
                    </div>
                  </form>
                </CardContent>
              </Card>

              {/* Right Column: Live Store Preview */}
              <div className="lg:col-span-4">
                <StorePreviewCard
                  storeName={watchedValues?.storeName ?? store.storeName}
                  slug={store.slug}
                  status={store.status}
                  description={watchedValues?.description ?? store.description}
                  logoUrl={store.logoUrl}
                  contactEmail={watchedValues?.contactEmail ?? store.contactEmail}
                  contactPhone={watchedValues?.contactPhone ?? store.contactPhone}
                  isDirty={isDirty}
                />
              </div>
            </div>
          </div>
        ) : null}
      </div>

      <StoreLogoCropDialog
        open={Boolean(cropFile)}
        file={cropFile}
        onClose={() => setCropFile(null)}
        onSuccess={handleLogoUpdateSuccess}
      />
    </AppShell>
  )
}
