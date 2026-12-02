import { useEffect, useId, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import {
  AlertCircle,
  ArrowLeft,
  CheckCircle2,
  Clapperboard,
  Film,
  Loader2,
  Play,
  RefreshCw,
  Upload,
  Volume2,
  VolumeX,
} from 'lucide-react'
import { AppShell } from '@/components/layout/AppShell'
import { Alert, AlertDescription } from '@/components/ui/alert'
import { Badge } from '@/components/ui/badge'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { mediaApi } from '@/features/media/api/mediaApi'
import {
  formatMediaFileSize,
  getDefaultAcceptForPurpose,
  mapMediaUploadErrorMessage,
  validateMediaFile,
} from '@/features/media/utils/mediaValidation'
import { VideoProductPicker } from '@/features/video/components/VideoProductPicker'
import { usePublishVideoMutation } from '@/features/video/hooks/useVideos'

const MAX_CAPTION_LENGTH = 2000
const VIDEO_PURPOSE = 'VIDEO_SHOPPING'

export function VideoCreatePage() {
  const navigate = useNavigate()
  const fileInputId = useId()
  const fileInputRef = useRef(null)
  const previewVideoRef = useRef(null)
  const inFlightRef = useRef(false)

  const publishMutation = usePublishVideoMutation()

  const [selectedFile, setSelectedFile] = useState(null)
  const [previewUrl, setPreviewUrl] = useState(null)
  const [isDragging, setIsDragging] = useState(false)
  const [isMuted, setIsMuted] = useState(true)
  const [isPlaying, setIsPlaying] = useState(false)

  const [caption, setCaption] = useState('')
  const [selectedProduct, setSelectedProduct] = useState(null)

  const [uploadState, setUploadState] = useState({
    status: 'idle', // idle | uploading | uploaded | error
    progress: null,
    error: null,
    media: null,
  })
  const [publishError, setPublishError] = useState(null)
  const [publishedVideo, setPublishedVideo] = useState(null)
  const [fileError, setFileError] = useState(null)

  // Revoke object URL when previewUrl changes or component unmounts, and pause video
  useEffect(() => {
    const videoEl = previewVideoRef.current
    return () => {
      if (videoEl) {
        videoEl.pause()
      }
      if (previewUrl) {
        URL.revokeObjectURL(previewUrl)
      }
    }
  }, [previewUrl])

  const handleSelectFile = (file) => {
    if (!file) return
    const check = validateMediaFile(file, VIDEO_PURPOSE)
    if (!check.valid) {
      setFileError(check.message)
      return
    }

    setFileError(null)
    setPublishError(null)
    setPublishedVideo(null)
    setUploadState({ status: 'idle', progress: null, error: null, media: null })
    setSelectedFile(file)
    setPreviewUrl(URL.createObjectURL(file))
    setIsPlaying(false)
  }

  const handleFileInputChange = (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    handleSelectFile(file)
  }

  const handleDrop = (event) => {
    event.preventDefault()
    setIsDragging(false)
    if (isBusy) return
    const file = event.dataTransfer.files?.[0]
    handleSelectFile(file)
  }

  const handleTogglePreviewPlay = () => {
    const el = previewVideoRef.current
    if (!el) return
    if (el.paused) {
      el.play().catch(() => {})
    } else {
      el.pause()
    }
  }

  const isUploading = uploadState.status === 'uploading'
  const isPublishing = publishMutation.isPending
  const isBusy = isUploading || isPublishing

  const trimmedCaption = caption.trim()
  const captionTooLong = trimmedCaption.length > MAX_CAPTION_LENGTH
  const canSubmit = Boolean(selectedFile) && !fileError && !captionTooLong && !isBusy && !publishedVideo

  const handlePublish = async (event) => {
    event.preventDefault()
    if (!canSubmit || inFlightRef.current) return
    inFlightRef.current = true
    setPublishError(null)

    try {
      let mediaPayload = uploadState.media

      // Step 1: Upload video only if not already uploaded for the current file
      if (!mediaPayload?.mediaId) {
        setUploadState({ status: 'uploading', progress: 0, error: null, media: null })
        try {
          const uploadRes = await mediaApi.uploadMedia(selectedFile, VIDEO_PURPOSE, {
            onUploadProgress: (progressEvent) => {
              if (!progressEvent?.total) return
              const pct = Math.min(
                100,
                Math.max(0, Math.round((progressEvent.loaded * 100) / progressEvent.total)),
              )
              setUploadState((prev) =>
                prev.status === 'uploading' ? { ...prev, progress: pct } : prev,
              )
            },
          })
          mediaPayload = uploadRes?.data
          if (!mediaPayload?.mediaId) {
            throw { message: 'Máy chủ không trả về mã phương tiện hợp lệ.' }
          }
          setUploadState({
            status: 'uploaded',
            progress: 100,
            error: null,
            media: mediaPayload,
          })
        } catch (uploadErr) {
          const msg = mapMediaUploadErrorMessage(uploadErr)
          setUploadState({
            status: 'error',
            progress: null,
            error: msg,
            media: null,
          })
          return
        }
      }

      // Step 2: Create Video record (reuses existing mediaId on retry!)
      try {
        const created = await publishMutation.mutateAsync({
          mediaId: mediaPayload.mediaId,
          caption: trimmedCaption || null,
          productId: selectedProduct?.id ?? null,
        })
        setPublishedVideo(created)
      } catch (pubErr) {
        setPublishError(
          pubErr?.message || 'Tải video lên thành công nhưng không thể đăng video. Vui lòng thử lại.',
        )
      }
    } finally {
      inFlightRef.current = false
    }
  }

  const handleResetForNew = () => {
    setSelectedFile(null)
    setPreviewUrl(null)
    setCaption('')
    setSelectedProduct(null)
    setUploadState({ status: 'idle', progress: null, error: null, media: null })
    setPublishError(null)
    setPublishedVideo(null)
    setFileError(null)
    setIsPlaying(false)
  }

  return (
    <AppShell>
      <div className="space-y-6">
        {/* Header */}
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
                Đăng video mới
              </h1>
              <p className="text-xs text-muted-foreground">
                Chia sẻ video ngắn và gắn sản phẩm SmartShop yêu thích của bạn
              </p>
            </div>
          </div>

          <Button asChild variant="ghost" size="sm" className="cursor-pointer">
            <Link to="/videos/me">
              <Film className="size-4" aria-hidden="true" />
              Video của tôi
            </Link>
          </Button>
        </div>

        {publishedVideo ? (
          <Card className="border-emerald-500/40 bg-emerald-500/5 shadow-sm">
            <CardContent className="flex flex-col items-center justify-center gap-4 p-8 text-center">
              <div className="flex size-14 items-center justify-center rounded-full bg-emerald-500/15 text-emerald-600">
                <CheckCircle2 className="size-8" aria-hidden="true" />
              </div>
              <div className="space-y-1">
                <h2 className="text-lg font-bold text-foreground">Đăng video thành công!</h2>
                <p className="text-sm text-muted-foreground">
                  Video của bạn đã được xuất bản lên SmartShop Video Feed.
                </p>
              </div>
              <div className="flex flex-wrap justify-center gap-3 pt-2">
                <Button
                  type="button"
                  onClick={() => navigate(`/videos/${publishedVideo.id}`)}
                  className="cursor-pointer"
                >
                  Xem video vừa đăng
                </Button>
                <Button
                  type="button"
                  variant="outline"
                  onClick={() => navigate('/videos')}
                  className="cursor-pointer"
                >
                  Về Video Feed
                </Button>
                <Button
                  type="button"
                  variant="ghost"
                  onClick={handleResetForNew}
                  className="cursor-pointer"
                >
                  Đăng thêm video khác
                </Button>
              </div>
            </CardContent>
          </Card>
        ) : (
          <form onSubmit={handlePublish} className="grid grid-cols-1 gap-6 lg:grid-cols-12">
            {/* Left column: 9:16 Video Dropzone & Preview */}
            <div className="space-y-3 lg:col-span-5">
              <input
                ref={fileInputRef}
                id={fileInputId}
                type="file"
                accept={getDefaultAcceptForPurpose(VIDEO_PURPOSE)}
                onChange={handleFileInputChange}
                disabled={isBusy}
                className="sr-only"
              />

              {!selectedFile || !previewUrl ? (
                <label
                  htmlFor={fileInputId}
                  onDragOver={(e) => {
                    e.preventDefault()
                    if (!isBusy) setIsDragging(true)
                  }}
                  onDragLeave={() => setIsDragging(false)}
                  onDrop={handleDrop}
                  className={`flex aspect-[9/16] max-h-[620px] w-full cursor-pointer flex-col items-center justify-center rounded-2xl border-2 border-dashed p-6 text-center transition-colors ${
                    isDragging
                      ? 'border-primary bg-secondary/50'
                      : 'border-border bg-card hover:border-primary/60 hover:bg-muted/40'
                  }`}
                >
                  <div className="mb-4 flex size-14 items-center justify-center rounded-2xl bg-primary/10 text-primary">
                    <Upload className="size-7" aria-hidden="true" />
                  </div>
                  <p className="text-base font-bold text-foreground">
                    Chọn hoặc kéo thả video vào đây
                  </p>
                  <p className="mt-1.5 text-xs leading-relaxed text-muted-foreground">
                    Hỗ trợ định dạng <span className="font-semibold text-foreground">MP4, WebM</span>
                    <br />
                    Dung lượng tối đa <span className="font-semibold text-foreground">50 MB</span>
                  </p>
                  <span className="mt-5 inline-flex items-center gap-2 rounded-xl bg-primary px-4 py-2 text-xs font-semibold text-primary-foreground shadow-xs">
                    <Clapperboard className="size-4" aria-hidden="true" />
                    Chọn tệp video
                  </span>
                </label>
              ) : (
                <div className="space-y-3">
                  <div className="relative mx-auto flex aspect-[9/16] max-h-[620px] w-full max-w-[360px] items-center justify-center overflow-hidden rounded-2xl border border-border bg-black text-white shadow-xl">
                    <video
                      ref={previewVideoRef}
                      src={previewUrl}
                      muted={isMuted}
                      playsInline
                      loop
                      onPlay={() => setIsPlaying(true)}
                      onPause={() => setIsPlaying(false)}
                      onClick={handleTogglePreviewPlay}
                      className="h-full w-full cursor-pointer bg-black object-contain"
                    />

                    {/* Top preview controls */}
                    <div className="absolute top-3 right-3 left-3 flex items-center justify-between">
                      <button
                        type="button"
                        onClick={() => setIsMuted((m) => !m)}
                        aria-label={isMuted ? 'Bật âm thanh xem trước' : 'Tắt âm thanh xem trước'}
                        className="flex size-10 cursor-pointer items-center justify-center rounded-full bg-black/50 text-white backdrop-blur-md hover:bg-black/70"
                      >
                        {isMuted ? (
                          <VolumeX className="size-4" aria-hidden="true" />
                        ) : (
                          <Volume2 className="size-4" aria-hidden="true" />
                        )}
                      </button>

                      <Button
                        type="button"
                        size="sm"
                        variant="secondary"
                        disabled={isBusy}
                        onClick={() => fileInputRef.current?.click()}
                        className="cursor-pointer bg-black/55 text-white hover:bg-black/75"
                      >
                        Đổi video
                      </Button>
                    </div>

                    {!isPlaying && (
                      <button
                        type="button"
                        onClick={handleTogglePreviewPlay}
                        aria-label="Phát xem trước video"
                        className="absolute inset-0 flex cursor-pointer items-center justify-center bg-black/15"
                      >
                        <span className="flex size-14 items-center justify-center rounded-full bg-black/60 text-white backdrop-blur-sm">
                          <Play className="ml-1 size-6 fill-current" aria-hidden="true" />
                        </span>
                      </button>
                    )}

                    {/* Bottom file metadata */}
                    <div className="pointer-events-none absolute inset-x-0 bottom-0 bg-gradient-to-t from-black/85 to-transparent p-3.5">
                      <div className="flex min-w-0 items-center justify-between gap-2 text-xs">
                        <span className="min-w-0 flex-1 truncate font-medium text-white/95">
                          {selectedFile.name}
                        </span>
                        <Badge variant="secondary" className="shrink-0 tabular-nums">
                          {formatMediaFileSize(selectedFile.size)}
                        </Badge>
                      </div>
                    </div>
                  </div>

                  {/* Real Upload Progress */}
                  {uploadState.status === 'uploading' && (
                    <div className="rounded-xl border border-border bg-card p-3">
                      <div className="mb-1.5 flex items-center justify-between text-xs">
                        <span className="flex items-center gap-1.5 font-medium text-foreground">
                          <Loader2 className="size-3.5 animate-spin text-primary" aria-hidden="true" />
                          Đang tải video lên máy chủ...
                        </span>
                        {uploadState.progress !== null && (
                          <span className="font-semibold text-primary tabular-nums">
                            {uploadState.progress}%
                          </span>
                        )}
                      </div>
                      <div className="h-2 w-full overflow-hidden rounded-full bg-muted">
                        <div
                          className="h-full bg-primary transition-all duration-150"
                          style={{ width: `${uploadState.progress ?? 0}%` }}
                        />
                      </div>
                    </div>
                  )}

                  {uploadState.status === 'uploaded' && uploadState.media?.mediaId && (
                    <div className="flex items-center gap-2 rounded-xl border border-emerald-500/30 bg-emerald-500/10 px-3 py-2 text-xs font-medium text-emerald-700 dark:text-emerald-400">
                      <CheckCircle2 className="size-4 shrink-0" aria-hidden="true" />
                      Video đã tải lên sẵn sàng để xuất bản
                    </div>
                  )}
                </div>
              )}

              {fileError && (
                <Alert variant="destructive">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription>{fileError}</AlertDescription>
                </Alert>
              )}

              {uploadState.status === 'error' && uploadState.error && (
                <Alert variant="destructive">
                  <AlertCircle className="size-4" aria-hidden="true" />
                  <AlertDescription className="flex flex-wrap items-center justify-between gap-2">
                    <span className="break-words">{uploadState.error}</span>
                  </AlertDescription>
                </Alert>
              )}
            </div>

            {/* Right column: Caption, Optional Product & Submit */}
            <Card className="lg:col-span-7">
              <CardContent className="space-y-6 p-5 sm:p-6">
                <div className="space-y-2">
                  <div className="flex items-center justify-between gap-2">
                    <label
                      htmlFor="video-caption"
                      className="text-sm font-semibold text-foreground"
                    >
                      Mô tả video{' '}
                      <span className="font-normal text-muted-foreground">(tùy chọn)</span>
                    </label>
                    <span
                      className={`text-xs tabular-nums ${
                        captionTooLong ? 'font-semibold text-destructive' : 'text-muted-foreground'
                      }`}
                    >
                      {caption.length}/{MAX_CAPTION_LENGTH}
                    </span>
                  </div>
                  <textarea
                    id="video-caption"
                    rows={4}
                    disabled={isBusy}
                    value={caption}
                    onChange={(e) => setCaption(e.target.value)}
                    placeholder="Chia sẻ ngắn gọn về sản phẩm hoặc trải nghiệm của bạn..."
                    className="w-full resize-y rounded-xl border border-input bg-background px-3.5 py-2.5 text-sm text-foreground placeholder:text-muted-foreground focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-ring"
                  />
                  {captionTooLong && (
                    <p role="alert" className="text-xs text-destructive">
                      Mô tả không được vượt quá {MAX_CAPTION_LENGTH} ký tự.
                    </p>
                  )}
                </div>

                <VideoProductPicker
                  selectedProduct={selectedProduct}
                  onSelect={setSelectedProduct}
                  onClear={() => setSelectedProduct(null)}
                  disabled={isBusy}
                />

                {/* 2-step status indicator */}
                <div className="grid grid-cols-2 gap-2 rounded-xl border border-border bg-muted/40 p-2.5 text-xs">
                  <div className="flex items-center gap-2">
                    <span
                      className={`flex size-5 shrink-0 items-center justify-center rounded-full text-[11px] font-bold ${
                        uploadState.status === 'uploaded'
                          ? 'bg-emerald-600 text-white'
                          : isUploading
                            ? 'bg-primary text-primary-foreground'
                            : 'bg-muted-foreground/20 text-muted-foreground'
                      }`}
                    >
                      1
                    </span>
                    <span className="truncate font-medium text-foreground">
                      {uploadState.status === 'uploaded'
                        ? 'Đã tải video lên'
                        : isUploading
                          ? 'Đang tải video...'
                          : 'Tải video lên'}
                    </span>
                  </div>
                  <div className="flex items-center gap-2">
                    <span
                      className={`flex size-5 shrink-0 items-center justify-center rounded-full text-[11px] font-bold ${
                        isPublishing
                          ? 'bg-primary text-primary-foreground'
                          : 'bg-muted-foreground/20 text-muted-foreground'
                      }`}
                    >
                      2
                    </span>
                    <span className="truncate font-medium text-foreground">
                      {isPublishing ? 'Đang xuất bản...' : 'Xuất bản video'}
                    </span>
                  </div>
                </div>

                {publishError && (
                  <Alert variant="destructive">
                    <AlertCircle className="size-4" aria-hidden="true" />
                    <AlertDescription className="break-words">{publishError}</AlertDescription>
                  </Alert>
                )}

                <div className="flex flex-wrap items-center justify-end gap-3 border-t border-border pt-4">
                  <Button
                    type="button"
                    variant="outline"
                    disabled={isBusy}
                    onClick={() => navigate('/videos')}
                    className="cursor-pointer"
                  >
                    Hủy
                  </Button>
                  <Button
                    type="submit"
                    disabled={!canSubmit}
                    className="min-w-[170px] cursor-pointer"
                  >
                    {isUploading ? (
                      <>
                        <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                        Đang tải video...
                      </>
                    ) : isPublishing ? (
                      <>
                        <Loader2 className="size-4 animate-spin" aria-hidden="true" />
                        Đang đăng video...
                      </>
                    ) : uploadState.status === 'uploaded' && publishError ? (
                      <>
                        <RefreshCw className="size-4" aria-hidden="true" />
                        Thử đăng lại
                      </>
                    ) : uploadState.status === 'error' ? (
                      <>
                        <RefreshCw className="size-4" aria-hidden="true" />
                        Thử tải lên lại
                      </>
                    ) : (
                      <>
                        <Clapperboard className="size-4" aria-hidden="true" />
                        Đăng video
                      </>
                    )}
                  </Button>
                </div>
              </CardContent>
            </Card>
          </form>
        )}
      </div>
    </AppShell>
  )
}
