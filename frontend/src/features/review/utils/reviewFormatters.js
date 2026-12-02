export const REVIEW_MEDIA_FILTERS = [
  { value: 'ALL', label: 'Tất cả' },
  { value: 'IMAGE', label: 'Có hình ảnh' },
  { value: 'VIDEO', label: 'Có video' },
  { value: 'IMAGE_AND_VIDEO', label: 'Ảnh & Video' },
]

export function formatReviewDate(isoString) {
  if (!isoString) return ''
  try {
    const date = new Date(isoString)
    if (Number.isNaN(date.getTime())) return ''
    return new Intl.DateTimeFormat('vi-VN', {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    }).format(date)
  } catch {
    return ''
  }
}

export function getAuthorInitials(name) {
  if (!name || typeof name !== 'string') return 'KH'
  const parts = name.trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return 'KH'
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase()
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase()
}

export function formatAverageRating(value) {
  if (typeof value !== 'number' || Number.isNaN(value)) return '0.0'
  return value.toFixed(1)
}

export const REVIEW_LOCK_REASON_MESSAGES = {
  ORDER_NOT_DELIVERED: 'Chỉ có thể đánh giá sau khi đơn hàng giao thành công.',
  REVIEW_HIDDEN: 'Đánh giá đang bị ẩn và không thể chỉnh sửa.',
  REVIEW_LOCKED_BY_RETURN: 'Đánh giá đang bị khóa do yêu cầu trả hàng/hoàn tiền.',
}

export function getReviewLockReasonMessage(lockReason) {
  if (!lockReason) return null
  return REVIEW_LOCK_REASON_MESSAGES[lockReason] || 'Hiện không thể thao tác đánh giá này.'
}

export function mapReviewErrorMessage(err, fallback = 'Đã xảy ra lỗi. Vui lòng thử lại.') {
  const code = err?.errorCode
  if (code === 'REVIEW_REPORT_ALREADY_EXISTS' || code === 'REPORT_ALREADY_EXISTS') {
    return 'Bạn đã báo cáo đánh giá này trước đó rồi.'
  }
  if (code === 'REVIEW_HIDDEN') {
    return 'Đánh giá đang bị ẩn nên không thể chỉnh sửa.'
  }
  if (code === 'REVIEW_LOCKED_BY_RETURN') {
    return 'Đánh giá đang bị khóa do yêu cầu trả hàng/hoàn tiền.'
  }
  if (code === 'REVIEW_ALREADY_EXISTS') {
    return 'Bạn đã đánh giá mục này trước đó.'
  }
  if (code === 'REVIEW_NOT_FOUND') {
    return 'Đánh giá không tồn tại hoặc đã bị xóa.'
  }
  if (code === 'REVIEW_REPLY_NOT_FOUND') {
    return 'Phản hồi không tồn tại hoặc đã bị xóa trước đó.'
  }
  if (code === 'REVIEW_REPORT_NOT_FOUND') {
    return 'Báo cáo không tồn tại hoặc đã bị xóa.'
  }
  if (code === 'REVIEW_REPORT_ALREADY_HANDLED') {
    return 'Báo cáo này đã được xử lý trước đó và không thể thao tác lại.'
  }
  if (code === 'UNAUTHORIZED' || err?.status === 401) {
    return 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.'
  }
  if (code === 'ACCESS_DENIED') {
    return err?.message || 'Bạn không có quyền thực hiện thao tác này.'
  }
  return err?.message || fallback
}

export const REPORT_REASON_LABELS = {
  SPAM: 'Spam hoặc quảng cáo rác',
  OFFENSIVE: 'Ngôn từ xúc phạm, công kích',
  FAKE_REVIEW: 'Đánh giá giả mạo, sai sự thật',
  INAPPROPRIATE_MEDIA: 'Hình ảnh / video không phù hợp',
  OTHER: 'Lý do khác',
}

export function getReportReasonLabel(reasonCode) {
  if (!reasonCode) return 'Không xác định'
  return REPORT_REASON_LABELS[reasonCode] || reasonCode
}
