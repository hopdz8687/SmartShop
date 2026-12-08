const vndFormatter = new Intl.NumberFormat('vi-VN', {
  style: 'currency',
  currency: 'VND',
  maximumFractionDigits: 0,
})

const compactNumberFormatter = new Intl.NumberFormat('vi-VN', {
  notation: 'compact',
  maximumFractionDigits: 1,
})

export const SOCIAL_REACTION_META = {
  LIKE: { type: 'LIKE', label: 'Thích', emoji: '👍' },
  LOVE: { type: 'LOVE', label: 'Yêu thích', emoji: '❤️' },
  HAHA: { type: 'HAHA', label: 'Haha', emoji: '😂' },
  WOW: { type: 'WOW', label: 'Wow', emoji: '😮' },
  SAD: { type: 'SAD', label: 'Buồn', emoji: '😢' },
  ANGRY: { type: 'ANGRY', label: 'Phẫn nộ', emoji: '😡' },
}

export const SOCIAL_REPORT_REASON_LABELS = {
  SPAM: 'Spam / Quảng cáo lặp lại',
  FALSE_ADVERTISING: 'Quảng cáo sai sự thật',
  SCAM: 'Lừa đảo',
  OFFENSIVE: 'Nội dung phản cảm / Xúc phạm',
  IP_VIOLATION: 'Vi phạm sở hữu trí tuệ',
  OTHER: 'Lý do khác',
}

export const SOCIAL_POST_STATUS_LABELS = {
  PUBLISHED: 'Đang hiển thị',
  HIDDEN: 'Đã ẩn',
  DELETED: 'Đã xóa',
}

export const SOCIAL_COMMENT_STATUS_LABELS = {
  VISIBLE: 'Đang hiển thị',
  HIDDEN: 'Đã ẩn',
  DELETED: 'Đã xóa',
}

export const SOCIAL_REPORT_STATUS_LABELS = {
  PENDING: 'Chờ xử lý',
  RESOLVED_HIDDEN: 'Đã xử lý – Ẩn nội dung',
  DISMISSED: 'Đã bác bỏ',
}

export const SOCIAL_MODERATION_ACTION_LABELS = {
  HIDE: 'Ẩn nội dung',
  RESTORE: 'Khôi phục nội dung',
  RESOLVE_REPORT_HIDE: 'Xử lý báo cáo & Ẩn',
  DISMISS_REPORT: 'Bác bỏ báo cáo',
  ADMIN_DELETE_POST: 'Admin xóa bài viết',
  ADMIN_DELETE_COMMENT: 'Admin xóa bình luận',
  PIN_POST: 'Ghim bài viết',
  UNPIN_POST: 'Bỏ ghim bài viết',
  UPDATE_PRIORITY: 'Cập nhật ưu tiên',
  RESET_PRIORITY: 'Đặt lại ưu tiên',
}

const SOCIAL_ERROR_MESSAGES = {
  UNAUTHORIZED: 'Vui lòng đăng nhập để thực hiện thao tác này.',
  ACCESS_DENIED: 'Bạn không có quyền thực hiện thao tác này.',
  USER_NOT_FOUND: 'Không tìm thấy tài khoản người dùng hợp lệ.',
  POST_NOT_FOUND: 'Bài viết không tồn tại hoặc đã bị ẩn/xóa.',
  POST_EMPTY_CONTENT: 'Bài viết phải có nội dung hoặc ít nhất một tệp đính kèm.',
  POST_CONTENT_TOO_LONG: 'Nội dung bài viết không được vượt quá 5.000 ký tự.',
  INVALID_FEED_SORT: 'Chế độ sắp xếp bảng tin không hợp lệ.',
  INVALID_SORT: 'Kiểu sắp xếp danh sách không hợp lệ.',
  INVALID_PAGE: 'Số trang không hợp lệ.',
  INVALID_PAGE_SIZE: 'Kích thước trang không hợp lệ.',
  INVALID_REPLY_LIMIT: 'Số lượng phản hồi xem trước không hợp lệ.',
  MEDIA_ID_REQUIRED: 'Mã tệp đính kèm không hợp lệ.',
  MEDIA_DUPLICATE_ID: 'Danh sách tệp đính kèm chứa phần tử trùng lặp.',
  MEDIA_ATTACHMENT_LIMIT_EXCEEDED: 'Mỗi bài viết chỉ được đính kèm tối đa 5 tệp media.',
  DUPLICATE_PRODUCT_TAG: 'Không thể gắn trùng một sản phẩm trong cùng bài viết.',
  PRODUCT_TAG_LIMIT_EXCEEDED: 'Mỗi bài viết chỉ được gắn tối đa 5 sản phẩm.',
  PRODUCT_NOT_FOUND: 'Sản phẩm không tồn tại hoặc hiện không khả dụng.',
  INVALID_REACTION_TYPE: 'Loại cảm xúc không hợp lệ.',
  COMMENT_EMPTY: 'Nội dung bình luận không được để trống.',
  COMMENT_TOO_LONG: 'Nội dung bình luận không được vượt quá 2.000 ký tự.',
  COMMENT_NOT_FOUND: 'Bình luận không tồn tại hoặc đã bị ẩn/xóa.',
  INVALID_SHARE_CHANNEL: 'Kênh chia sẻ không được hỗ trợ.',
  CANNOT_REPORT_OWN_CONTENT: 'Bạn không thể báo cáo nội dung của chính mình.',
  DUPLICATE_REPORT: 'Bạn đã báo cáo nội dung này trước đó.',
  REPORT_REASON_DETAIL_TOO_LONG: 'Mô tả chi tiết báo cáo không được vượt quá 1.000 ký tự.',
  REPORT_NOT_FOUND: 'Không tìm thấy báo cáo.',
  REPORT_ALREADY_HANDLED: 'Báo cáo này đã được xử lý trước đó.',
  MODERATION_NOTE_TOO_LONG: 'Ghi chú kiểm duyệt không được vượt quá 1.000 ký tự.',
  POST_ALREADY_DELETED: 'Bài viết đã bị xóa, không thể kiểm duyệt.',
  POST_ALREADY_HIDDEN: 'Bài viết đang ở trạng thái ẩn.',
  POST_NOT_HIDDEN: 'Chỉ có thể khôi phục bài viết đang bị ẩn.',
  POST_HIDDEN_CANNOT_PRIORITIZE: 'Không thể ghim hoặc đặt ưu tiên cho bài viết đang bị ẩn.',
  INVALID_PRIORITY_LEVEL: 'Mức độ ưu tiên phải nằm trong khoảng từ 0 đến 1000.',
  INVALID_PRIORITY_UNTIL: 'Thời hạn ưu tiên phải lớn hơn thời điểm hiện tại.',
  COMMENT_ALREADY_DELETED: 'Bình luận đã bị xóa, không thể kiểm duyệt.',
  COMMENT_ALREADY_HIDDEN: 'Bình luận đang ở trạng thái ẩn.',
  COMMENT_NOT_HIDDEN: 'Chỉ có thể khôi phục bình luận đang bị ẩn.',
  ANCESTOR_COMMENT_NOT_VISIBLE: 'Không thể khôi phục khi bình luận cha vẫn đang bị ẩn hoặc đã xóa.',
  COMMENT_RESTORE_BATCH_MISSING: 'Không xác định được batch kiểm duyệt để khôi phục bình luận.',
}

export function getSocialReactionMeta(type) {
  return SOCIAL_REACTION_META[type] || null
}

export function formatSocialPrice(value) {
  if (value === null || value === undefined || Number.isNaN(Number(value))) {
    return null
  }
  return vndFormatter.format(Number(value))
}

export function formatSocialCount(count) {
  const num = Number(count ?? 0)
  if (Number.isNaN(num) || num <= 0) return '0'
  if (num < 1000) return String(num)
  return compactNumberFormatter.format(num)
}

export function formatRelativeTime(isoString) {
  if (!isoString) return ''
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return ''

  const diffSeconds = Math.floor((Date.now() - date.getTime()) / 1000)
  if (diffSeconds < 60) return 'Vừa xong'
  const diffMinutes = Math.floor(diffSeconds / 60)
  if (diffMinutes < 60) return `${diffMinutes} phút trước`
  const diffHours = Math.floor(diffMinutes / 60)
  if (diffHours < 24) return `${diffHours} giờ trước`
  const diffDays = Math.floor(diffHours / 24)
  if (diffDays < 30) return `${diffDays} ngày trước`

  return date.toLocaleDateString('vi-VN')
}

export function mapSocialErrorMessage(error, fallback = 'Đã xảy ra lỗi. Vui lòng thử lại.') {
  const errorCode = error?.errorCode
  if (errorCode && SOCIAL_ERROR_MESSAGES[errorCode]) {
    return SOCIAL_ERROR_MESSAGES[errorCode]
  }
  return error?.message || fallback
}
