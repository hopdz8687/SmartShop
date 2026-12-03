import { validateMediaFile } from '@/features/media/utils/mediaValidation'

export const CHAT_MEDIA_MAX_FILES = 5
export const CHAT_MEDIA_MAX_VIDEOS = 1

/**
 * Filters newly selected files against existing preview items (including success,
 * uploading, and error states) so total files <= 5 and total videos <= 1.
 */
export function filterChatMediaSelection(selectedFiles, currentItems = []) {
  const files = Array.from(selectedFiles || []).filter(Boolean)
  const items = Array.isArray(currentItems) ? currentItems : []

  let remainingTotalSlots = Math.max(0, CHAT_MEDIA_MAX_FILES - items.length)
  const occupiedVideos = items.filter((entry) => entry?.mediaType === 'VIDEO').length
  let remainingVideoSlots = Math.max(0, CHAT_MEDIA_MAX_VIDEOS - occupiedVideos)

  const filesToQueue = []
  const errors = []

  if (remainingTotalSlots <= 0 && files.length > 0) {
    errors.push(`Chỉ được phép đính kèm tối đa ${CHAT_MEDIA_MAX_FILES} tệp cho mỗi tin nhắn.`)
    return { filesToQueue, errorMessage: errors.join(' ') }
  }

  let skippedExtraVideo = false
  let skippedExtraTotal = false

  for (const file of files) {
    if (remainingTotalSlots <= 0) {
      skippedExtraTotal = true
      continue
    }

    const check = validateMediaFile(file, 'CHAT_MEDIA')
    if (check.valid && check.mediaType === 'VIDEO') {
      if (remainingVideoSlots <= 0) {
        skippedExtraVideo = true
        continue
      }
      remainingVideoSlots -= 1
    }

    filesToQueue.push(file)
    remainingTotalSlots -= 1
  }

  if (skippedExtraVideo) {
    errors.push(`Mỗi tin nhắn chỉ được đính kèm tối đa ${CHAT_MEDIA_MAX_VIDEOS} video.`)
  }
  if (skippedExtraTotal) {
    errors.push(`Chỉ chọn tối đa ${CHAT_MEDIA_MAX_FILES} tệp. Các tệp vượt giới hạn đã được bỏ qua.`)
  }

  return {
    filesToQueue,
    errorMessage: errors.length > 0 ? errors.join(' ') : null,
  }
}
