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
  pinnedBottom = false,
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
  const localTextareaRef = useRef(null)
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
        : 'Viết phản hồi...'
      : isAuthenticated
        ? 'Viết bình luận...'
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

  const handleTextareaChange = (event) => {
    if (!isAuthenticated) return
    setContent(event.target.value)
    if (localError) setLocalError(null)
    const el = event.target
    el.style.height = 'auto'
    el.style.height = `${Math.min(el.scrollHeight, 108)}px`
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

    const formEl = event.currentTarget
    try {
      await onSubmit?.({ content: trimmed, mediaIds: uploadedMediaIds })
      setContent('')
      setLocalError(null)
      setSlotError(null)
      mediaUpload.reset()
      revokeAllPreviews()
      setLocalPreviews({})
      const textareaEl = formEl?.querySelector('textarea')
      if (textareaEl) {
        textareaEl.style.height = 'auto'
      }
    } catch (err) {
      setLocalError(
        mapSocialErrorMessage(err, 'Không thể gửi bình luận. Vui lòng thử lại.'),
      )
    }
  }

  const combinedMediaError = slotError || mediaUpload.validationError

  const formContent = (
    <form onSubmit={handleSubmit} className="space-y-2" noValidate>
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
                className="flex items-center gap-2 rounded-xl border border-border bg-muted/40 p-1.5"
              >
                {item.mediaType === 'IMAGE' && previewUrl ? (
                  <img
                    src={previewUrl}
                    alt={item.filename}
                    className="size-10 shrink-0 rounded-lg border border-border bg-background object-cover"
                  />
                ) : item.mediaType === 'VIDEO' && previewUrl ? (
                  <video
                    src={previewUrl}
                    muted
                    playsInline
                    preload="metadata"
                    className="size-10 shrink-0 rounded-lg border border-border bg-black object-cover"
                  />
                ) : (
                  <div className="flex size-10 shrink-0 items-center justify-center rounded-lg border border-border bg-background text-primary">
                    <Film className="size-4" aria-hidden="true" />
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

      <div className="flex items-end gap-2">
        <button
          type="button"
          title="Đính kèm ảnh hoặc video"
          aria-label="Đính kèm ảnh hoặc video"
          disabled={isSubmitting || mediaUpload.isUploading || mediaUpload.items.length >= maxMediaFiles}
          onClick={handleOpenFilePicker}
          className="flex h-9 w-9 shrink-0 cursor-pointer items-center justify-center rounded-full border border-border text-muted-foreground transition-colors hover:border-primary/40 hover:bg-secondary/60 hover:text-primary disabled:cursor-not-allowed disabled:opacity-50"
        >
          <ImagePlus className="h-4 w-4" aria-hidden="true" />
        </button>

        <div
          className={cn(
            'relative flex-1 rounded-2xl border border-input bg-muted/40 px-3 py-1.5 focus-within:border-primary focus-within:bg-background focus-within:ring-2 focus-within:ring-primary/15',
            localError && 'border-destructive focus-within:ring-destructive/20',
          )}
        >
          <textarea
            ref={inputRef || localTextareaRef}
            rows={1}
            maxLength={MAX_COMMENT_LENGTH}
            autoFocus={autoFocus}
            disabled={isSubmitting}
            readOnly={!isAuthenticated}
            value={content}
            onFocus={(event) => {
              handleGuestInteraction(event)
            }}
            onChange={handleTextareaChange}
            placeholder={effectivePlaceholder}
            aria-label={isReplyMode ? 'Nội dung phản hồi' : 'Nội dung bình luận'}
            className="block max-h-[108px] w-full resize-none bg-transparent text-sm leading-5 text-foreground placeholder:text-muted-foreground focus:outline-none disabled:cursor-not-allowed disabled:opacity-60"
          />
          {content.length > 0 && (
            <div
              className={cn(
                'mt-0.5 text-right text-[10px] tabular-nums',
                content.length > MAX_COMMENT_LENGTH * 0.9
                  ? 'font-medium text-amber-600'
                  : 'text-muted-foreground',
              )}
            >
              {content.length}/{MAX_COMMENT_LENGTH}
            </div>
          )}
        </div>

        {isReplyMode && onCancel && (
          <button
            type="button"
            disabled={isSubmitting}
            onClick={onCancel}
            className="h-9 shrink-0 cursor-pointer rounded-full px-2.5 text-xs font-medium text-muted-foreground hover:bg-muted hover:text-foreground"
          >
            Hủy
          </button>
        )}

        <button
          type="submit"
          disabled={isAuthenticated ? !canSubmit : isSubmitting}
          aria-label={isReplyMode ? 'Gửi phản hồi' : 'Gửi bình luận'}
          className="flex h-9 w-9 shrink-0 cursor-pointer items-center justify-center rounded-full bg-primary text-primary-foreground transition-colors hover:bg-[var(--primary-hover)] disabled:cursor-not-allowed disabled:opacity-45"
        >
          {isSubmitting ? (
            <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />
          ) : (
            <Send className="h-4 w-4" aria-hidden="true" />
          )}
        </button>
      </div>
    </form>
  )

  if (pinnedBottom) {
    return (
      <div className="fixed inset-x-0 bottom-0 z-30 border-t border-border bg-card px-3 py-2.5 shadow-[0_-4px_16px_rgba(15,23,42,0.06)] md:sticky md:bottom-0 md:mx-auto md:mt-4 md:max-w-[680px] md:rounded-2xl md:border md:shadow-sm">
        {formContent}
      </div>
    )
  }

  return formContent
}
