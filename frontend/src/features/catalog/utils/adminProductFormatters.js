export const PRODUCT_MODERATION_ACTION_LABELS = {
  UPDATE_STATUS: 'Đổi trạng thái',
  ADMIN_DELETE_PRODUCT: 'Admin xóa mềm',
  PIN_PRODUCT: 'Ghim sản phẩm',
  UNPIN_PRODUCT: 'Bỏ ghim sản phẩm',
  UPDATE_PRIORITY: 'Cập nhật ưu tiên',
  RESET_PRIORITY: 'Đặt lại ưu tiên',
}

export const ADMIN_PRODUCT_STATUS_OPTIONS = [
  { value: '', label: 'Tất cả trạng thái' },
  { value: 'ACTIVE', label: 'Đang bán' },
  { value: 'INACTIVE', label: 'Ngừng bán' },
  { value: 'DELETED', label: 'Đã xóa mềm' },
]

export const ADMIN_PRODUCT_EDITABLE_STATUS_OPTIONS = [
  { value: 'ACTIVE', label: 'Đang bán' },
  { value: 'PENDING', label: 'Chờ duyệt' },
  { value: 'DRAFT', label: 'Nháp' },
  { value: 'REJECTED', label: 'Từ chối' },
  { value: 'INACTIVE', label: 'Ngừng bán' },
]

export const ADMIN_PRODUCT_SORT_OPTIONS = [
  { value: 'newest', label: 'Mới nhất' },
  { value: 'oldest', label: 'Cũ nhất' },
  { value: 'updated', label: 'Cập nhật gần đây' },
  { value: 'priority', label: 'Ưu tiên cao nhất' },
]

const ADMIN_PRODUCT_ERROR_MESSAGES = {
  UNAUTHORIZED: 'Vui lòng đăng nhập bằng tài khoản Quản trị viên.',
  ACCESS_DENIED: 'Bạn không có quyền thực hiện thao tác quản trị Sản phẩm.',
  PRODUCT_NOT_FOUND: 'Sản phẩm không tồn tại.',
  PRODUCT_ALREADY_DELETED: 'Sản phẩm đã bị xóa mềm trước đó, không thể thao tác hoặc khôi phục.',
  PRODUCT_NOT_ACTIVE: 'Chỉ cho phép ghim hoặc đặt ưu tiên cho sản phẩm đang bán (ACTIVE).',
  INVALID_PRIORITY_LEVEL: 'Mức ưu tiên phải là số nguyên từ 0 đến 1000.',
  INVALID_PRIORITY_UNTIL: 'Thời hạn ưu tiên phải lớn hơn thời điểm hiện tại.',
  REASON_TOO_LONG: 'Lý do thao tác không được vượt quá 1.000 ký tự.',
  INVALID_PAGE: 'Số trang không hợp lệ.',
  INVALID_PAGE_SIZE: 'Kích thước trang không hợp lệ (tối đa 50).',
  INVALID_SORT: 'Kiểu sắp xếp không hợp lệ.',
}

export function mapAdminProductErrorMessage(err, fallback = 'Đã xảy ra lỗi. Vui lòng thử lại.') {
  if (!err) return fallback
  const status = err.status ?? err.response?.status
  if (status === 403) {
    return ADMIN_PRODUCT_ERROR_MESSAGES.ACCESS_DENIED
  }
  const code =
    err.errorCode ??
    err.code ??
    err.response?.data?.errorCode ??
    err.response?.data?.code
  if (code && ADMIN_PRODUCT_ERROR_MESSAGES[code]) {
    return ADMIN_PRODUCT_ERROR_MESSAGES[code]
  }
  const message = err.message ?? err.response?.data?.message
  if (typeof message === 'string' && message.trim()) {
    return message.trim()
  }
  return fallback
}

export function formatAdminProductDateTime(isoString) {
  if (!isoString) return '—'
  const date = new Date(isoString)
  if (Number.isNaN(date.getTime())) return '—'
  return new Intl.DateTimeFormat('vi-VN', {
    dateStyle: 'short',
    timeStyle: 'short',
    timeZone: 'Asia/Ho_Chi_Minh',
  }).format(date)
}

export function isProductPriorityExpired(product) {
  if (!product || product.deletedAt) return false
  const hasConfig = Boolean(product.pinned) || Number(product.priorityLevel) > 0
  return hasConfig && Boolean(product.priorityUntil) && !product.priorityActive
}
