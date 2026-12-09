export const VIDEO_MODERATION_TARGET_LABELS = {
  VIDEO: 'Video',
  VIDEO_COMMENT: 'Bình luận video',
}

export const VIDEO_MODERATION_ACTION_LABELS = {
  ADMIN_DELETE_VIDEO: 'Admin xóa video',
  ADMIN_DELETE_COMMENT: 'Admin xóa bình luận',
  PIN_VIDEO: 'Ghim video',
  UNPIN_VIDEO: 'Bỏ ghim video',
  UPDATE_PRIORITY: 'Cập nhật ưu tiên',
  RESET_PRIORITY: 'Đặt lại ưu tiên',
}

const ADMIN_VIDEO_ERROR_MESSAGES = {
  UNAUTHORIZED: 'Vui lòng đăng nhập bằng tài khoản Quản trị viên.',
  ACCESS_DENIED: 'Bạn không có quyền thực hiện thao tác quản trị Video.',
  VIDEO_NOT_FOUND: 'Video không tồn tại hoặc đã bị xóa trước đó.',
  COMMENT_NOT_FOUND: 'Bình luận không tồn tại hoặc đã bị xóa trước đó.',
  INVALID_PRIORITY_LEVEL: 'Mức ưu tiên phải là số nguyên từ 0 đến 1000.',
  INVALID_PRIORITY_UNTIL: 'Thời hạn ưu tiên phải lớn hơn thời điểm hiện tại.',
  REASON_TOO_LONG: 'Lý do thao tác không được vượt quá 1.000 ký tự.',
  MODERATION_NOTE_TOO_LONG: 'Lý do thao tác không được vượt quá 1.000 ký tự.',
  INVALID_PAGE: 'Số trang không hợp lệ.',
  INVALID_PAGE_SIZE: 'Kích thước trang không hợp lệ (tối đa 50).',
  INVALID_SORT: 'Kiểu sắp xếp không hợp lệ.',
  INVALID_TARGET_ID: 'ID đối tượng không hợp lệ.',
}

export function mapAdminVideoErrorMessage(err, fallback = 'Đã xảy ra lỗi. Vui lòng thử lại.') {
  if (!err) return fallback
  const status = err.status ?? err.response?.status
  if (status === 403) {
    return ADMIN_VIDEO_ERROR_MESSAGES.ACCESS_DENIED
  }
  const code = err.code ?? err.response?.data?.code
  if (code && ADMIN_VIDEO_ERROR_MESSAGES[code]) {
    return ADMIN_VIDEO_ERROR_MESSAGES[code]
  }
  const message = err.message ?? err.response?.data?.message
  if (typeof message === 'string' && message.trim()) {
    return message.trim()
  }
  return fallback
}

export function formatAdminVideoDateTime(isoString) {
  if (!isoString) return '—'
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return '—'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'short',
    timeStyle: 'short',
    timeZone: 'Asia/Ho_Chi_Minh',
  }).format(date)
}

export function formatVideoDuration(durationMs) {
  const ms = Number(durationMs)
  if (!Number.isFinite(ms) || ms <= 0) return null
  const totalSeconds = Math.round(ms / 1000)
  const minutes = Math.floor(totalSeconds / 60)
  const seconds = totalSeconds % 60
  return `${minutes}:${String(seconds).padStart(2, '0')}`
}

export function isVideoPriorityExpired(video) {
  if (!video) return false
  const hasConfig = Boolean(video.pinned) || Number(video.priorityLevel) > 0
  return hasConfig && Boolean(video.priorityUntil) && !video.priorityActive
}
