import { useEffect, useRef, useState } from 'react'
import { Film, ImagePlus, Loader2, Send, X } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { useMediaUpload } from '@/features/media/hooks/useMediaUpload'
import {
  formatMediaFileSize,
  getDefaultAcceptForPurpose,
} from '@/features/media/utils/mediaValidation'
import { mapSocialErrorMessage } from '@/features/social/utils/socialFormatters'
import { cn } from '@/lib/utils'

const MAX_COMMENT_LENGTH = 2000

function getFilePreviewKey(file) {
  if (!file) return ''
  return `${file.name}::${file.size}::${file.lastModified}`
}

export function SocialCommentComposer({
  mode = 'root',
  isAuthenticated = false,
  isSubmitting = false,
  placeholder,
  replyToName = null,
  autoFocus = false,
  inputRef = null,
  onRequireAuth,
  onSubmit,
  onCancel,
}) {
  const [content, setContent] = useState('')
  const [localError, setLocalError] = useState(null)
  const [slotError, setSlotError] = useState(null)
  const [localPreviews, setLocalPreviews] = useState({})
  const fileInputRef = useRef(null)
  const previewUrlsRef = useRef(new Map())

  const isReplyMode = mode === 'reply'
  const maxMediaFiles = isReplyMode ? 1 : 2

  const mediaUpload = useMediaUpload({
    purpose: 'SOCIAL_COMMENT',
    maxFiles: maxMediaFiles,
  })

  const revokeAllPreviews = () => {
    for (const url of previewUrlsRef.current.values()) {
      URL.revokeObjectURL(url)
    }
    previewUrlsRef.current.clear()
  }

  useEffect(() => {
    return () => {
      revokeAllPreviews()
    }
  }, [])

  const trimmed = content.trim()
  const uploadedMediaIds = mediaUpload.items
    .filter((item) => item.status === 'success' && item.result?.mediaId)
    .map((item) => item.result.mediaId)
  const hasMediaError = mediaUpload.items.some((item) => item.status === 'error')
  const hasAnyContent = Boolean(trimmed) || uploadedMediaIds.length > 0
  const canSubmit =
    hasAnyContent &&
    content.length <= MAX_COMMENT_LENGTH &&
    !isSubmitting &&
    !mediaUpload.isUploading &&
    !hasMediaError

  const effectivePlaceholder =
    placeholder ||
    (isReplyMode
      ? replyToName
        ? `Phản hồi ${replyToName}...`
        : 'Viết phản hồi của bạn...'
      : isAuthenticated
        ? 'Viết bình luận của bạn...'
        : 'Đăng nhập để viết bình luận...')

  const handleGuestInteraction = (event) => {
    if (isAuthenticated) return false
    event?.preventDefault?.()
    event?.target?.blur?.()
    onRequireAuth?.(isReplyMode ? 'trả lời bình luận' : 'bình luận bài viết')
    return true
  }

  const handleOpenFilePicker = () => {
    if (handleGuestInteraction()) return
    setSlotError(null)
    mediaUpload.clearValidationError()
    fileInputRef.current?.click()
  }

  const handleFileChange = (event) => {
    const selectedFiles = Array.from(event.target.files || []).filter(Boolean)
    event.target.value = ''
    if (selectedFiles.length === 0) return

    setLocalError(null)
    setSlotError(null)
    mediaUpload.clearValidationError()

    const acceptedFiles = []
    const rejectedMessages = []

    if (isReplyMode) {
      if (mediaUpload.items.length >= maxMediaFiles) {
        setSlotError('Mỗi phản hồi chỉ được đính kèm tối đa 1 tệp (1 ảnh hoặc 1 video).')
        return
      }
      const chosenFile = selectedFiles[0]
      const key = getFilePreviewKey(chosenFile)
      if (!previewUrlsRef.current.has(key)) {
        previewUrlsRef.current.set(key, URL.createObjectURL(chosenFile))
      }
      acceptedFiles.push(chosenFile)
      if (selectedFiles.length > 1) {
        rejectedMessages.push('Mỗi phản hồi chỉ được đính kèm tối đa 1 tệp. Đã bỏ qua các tệp vượt giới hạn.')
      }
    } else {
      let hasImage = mediaUpload.items.some((item) => item.mediaType === 'IMAGE')
      let hasVideo = mediaUpload.items.some((item) => item.mediaType === 'VIDEO')

      for (const file of selectedFiles) {
        const isVideo = file.type.startsWith('video/') || /\.(mp4|webm)$/i.test(file.name)
        const isImage = file.type.startsWith('image/') || /\.(jpg|jpeg|png|webp)$/i.test(file.name)

        if (isImage) {
          if (hasImage) {
            rejectedMessages.push('Mỗi bình luận chỉ được đính kèm tối đa 1 ảnh.')
            continue
          }
          hasImage = true
        } else if (isVideo) {
          if (hasVideo) {
            rejectedMessages.push('Mỗi bình luận chỉ được đính kèm tối đa 1 video.')
            continue
          }
          hasVideo = true
        }

        const key = getFilePreviewKey(file)
        if (!previewUrlsRef.current.has(key)) {
          previewUrlsRef.current.set(key, URL.createObjectURL(file))
        }
        acceptedFiles.push(file)
      }
    }

    if (rejectedMessages.length > 0) {
      setSlotError(Array.from(new Set(rejectedMessages)).join(' '))
    }

    if (acceptedFiles.length > 0) {
      const nextPreviews = {}
      for (const [k, url] of previewUrlsRef.current.entries()) {
        nextPreviews[k] = url
      }
      setLocalPreviews(nextPreviews)
      mediaUpload.uploadFiles(acceptedFiles)
    }
  }

  const handleRemoveMedia = (item) => {
    mediaUpload.removeItem(item.id)
    setSlotError(null)
    const key = getFilePreviewKey(item.file)
    const url = previewUrlsRef.current.get(key)
    if (url) {
      URL.revokeObjectURL(url)
      previewUrlsRef.current.delete(key)
      setLocalPreviews((prev) => {
        const next = { ...prev }
        delete next[key]
        return next
      })
    }
  }

  const handleSubmit = async (event) => {
    event.preventDefault()
    if (handleGuestInteraction(event)) return

    setLocalError(null)
    if (mediaUpload.isUploading) {
      setLocalError('Vui lòng chờ tệp phương tiện tải lên hoàn tất.')
      return
    }
    if (hasMediaError) {
      setLocalError('Có tệp đính kèm tải lên thất bại. Vui lòng thử lại hoặc gỡ tệp.')
      return
    }
    if (!hasAnyContent) {
      setLocalError('Vui lòng nhập nội dung hoặc đính kèm ảnh/video.')
      return
    }
    if (trimmed.length > MAX_COMMENT_LENGTH) {
      setLocalError(`Nội dung bình luận không được vượt quá ${MAX_COMMENT_LENGTH.toLocaleString('vi-VN')} ký tự.`)
      return
    }

    try {
      await onSubmit?.({ content: trimmed, mediaIds: uploadedMediaIds })
      setContent('')
      setLocalError(null)
      setSlotError(null)
      mediaUpload.reset()
      revokeAllPreviews()
      setLocalPreviews({})
    } catch (err) {
      setLocalError(
        mapSocialErrorMessage(err, 'Không thể gửi bình luận. Vui lòng thử lại.'),
      )
    }
  }

  const combinedMediaError = slotError || mediaUpload.validationError

  return (
    <form onSubmit={handleSubmit} className="space-y-2" noValidate>
      <div className="relative">
        <textarea
          ref={inputRef}
          rows={isReplyMode ? 2 : 3}
          maxLength={MAX_COMMENT_LENGTH}
          autoFocus={autoFocus}
          disabled={isSubmitting}
          readOnly={!isAuthenticated}
          value={content}
          onFocus={(event) => {
            handleGuestInteraction(event)
          }}
          onChange={(event) => {
            if (!isAuthenticated) return
            setContent(event.target.value)
            if (localError) setLocalError(null)
          }}
          placeholder={effectivePlaceholder}
          aria-label={isReplyMode ? 'Nội dung phản hồi' : 'Nội dung bình luận'}
          className={cn(
            'flex w-full resize-y rounded-xl border border-input bg-background px-3 py-2 text-sm leading-relaxed text-foreground shadow-xs transition-[color,box-shadow] placeholder:text-muted-foreground focus-visible:border-ring focus-visible:ring-[3px] focus-visible:ring-ring/50 focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-60',
            isReplyMode ? 'min-h-[68px]' : 'min-h-[84px]',
            localError && 'border-destructive focus-visible:ring-destructive/30',
          )}
        />
      </div>

      {combinedMediaError && (
        <p role="alert" className="text-xs text-destructive">
          {combinedMediaError}
        </p>
      )}

      {mediaUpload.items.length > 0 && (
        <div className="grid gap-2 sm:grid-cols-2">
          {mediaUpload.items.map((item) => {
            const previewUrl =
              item.result?.publicUrl || localPreviews[getFilePreviewKey(item.file)] || null
            return (
              <div
                key={item.id}
                className="flex items-center gap-2.5 rounded-xl border border-border bg-muted/40 p-2"
              >
                {item.mediaType === 'IMAGE' && previewUrl ? (
                  <img
                    src={previewUrl}
                    alt={item.filename}
                    className="size-11 shrink-0 rounded-lg border border-border bg-background object-cover"
                  />
                ) : item.mediaType === 'VIDEO' && previewUrl ? (
                  <video
                    src={previewUrl}
                    muted
                    playsInline
                    preload="metadata"
                    className="size-11 shrink-0 rounded-lg border border-border bg-black object-cover"
                  />
                ) : (
                  <div className="flex size-11 shrink-0 items-center justify-center rounded-lg border border-border bg-background text-primary">
                    <Film className="size-5" aria-hidden="true" />
                  </div>
                )}

                <div className="min-w-0 flex-1">
                  <p className="truncate text-xs font-medium text-foreground">
                    {item.filename}
                  </p>
                  <p className="text-[11px] text-muted-foreground">
                    {formatMediaFileSize(item.sizeBytes)}
                    {item.status === 'uploading' && ` · ${item.progress}%`}
                  </p>
                  {item.status === 'uploading' && (
                    <div className="mt-1 h-1 w-full overflow-hidden rounded-full bg-muted">
                      <div
                        className="h-full bg-primary transition-all"
                        style={{ width: `${item.progress}%` }}
                      />
                    </div>
                  )}
                  {item.status === 'error' && (
                    <div className="mt-0.5 flex items-center gap-2 text-[11px] text-destructive">
                      <span className="truncate">{item.error}</span>
                      <button
                        type="button"
                        onClick={() => mediaUpload.retryItem(item.id)}
                        className="shrink-0 cursor-pointer font-semibold underline"
                      >
                        Thử lại
                      </button>
                    </div>
                  )}
                </div>

                <Button
                  type="button"
                  variant="ghost"
                  size="icon"
                  aria-label={`Gỡ ${item.filename}`}
                  disabled={item.status === 'uploading'}
                  onClick={() => handleRemoveMedia(item)}
                  className="size-7 shrink-0 cursor-pointer rounded-full text-muted-foreground hover:text-destructive"
                >
                  <X className="size-3.5" aria-hidden="true" />
                </Button>
              </div>
            )
          })}
        </div>
      )}

      {localError && (
        <p role="alert" className="text-xs text-destructive">
          {localError}
        </p>
      )}

      <input
        ref={fileInputRef}
        type="file"
        multiple={!isReplyMode}
        accept={getDefaultAcceptForPurpose('SOCIAL_COMMENT')}
        onChange={handleFileChange}
        className="hidden"
      />

      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Button
            type="button"
            variant="outline"
            size="sm"
            disabled={isSubmitting || mediaUpload.isUploading || mediaUpload.items.length >= maxMediaFiles}
            onClick={handleOpenFilePicker}
            className="h-8 cursor-pointer gap-1.5 text-xs"
          >
            <ImagePlus className="size-3.5" aria-hidden="true" />
            Ảnh / Video
          </Button>
          <span
            className={cn(
              'text-[11px] tabular-nums',
              content.length > MAX_COMMENT_LENGTH * 0.9
                ? 'font-medium text-amber-600 dark:text-amber-400'
                : 'text-muted-foreground',
            )}
          >
            {content.length.toLocaleString('vi-VN')}/{MAX_COMMENT_LENGTH.toLocaleString('vi-VN')} ký tự
          </span>
        </div>

        <div className="flex items-center gap-2">
          {isReplyMode && onCancel && (
            <Button
              type="button"
              variant="ghost"
              size="sm"
              disabled={isSubmitting}
              onClick={onCancel}
              className="cursor-pointer"
            >
              Hủy
            </Button>
          )}
          <Button
            type="submit"
            size="sm"
            disabled={isAuthenticated ? !canSubmit : isSubmitting}
            className="cursor-pointer"
          >
            {isSubmitting ? (
              <>
                <Loader2 className="size-3.5 animate-spin" aria-hidden="true" />
                Đang gửi...
              </>
            ) : (
              <>
                <Send className="size-3.5" aria-hidden="true" />
                {isReplyMode ? 'Gửi phản hồi' : 'Gửi bình luận'}
              </>
            )}
          </Button>
        </div>
      </div>
    </form>
  )
}
