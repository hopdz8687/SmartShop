export const RETURN_REASON_OPTIONS = [
  { value: 'DEFECTIVE', label: 'Sản phẩm bị lỗi / hư hỏng' },
  { value: 'WRONG_ITEM', label: 'Giao sai sản phẩm / mẫu mã' },
  { value: 'MISSING_ITEM', label: 'Giao thiếu sản phẩm / phụ kiện' },
  { value: 'DAMAGED_IN_TRANSIT', label: 'Hư hỏng trong quá trình vận chuyển' },
  { value: 'OTHER', label: 'Lý do khác' },
]

export const SHOP_FAULT_REASONS = new Set([
  'DEFECTIVE',
  'WRONG_ITEM',
  'MISSING_ITEM',
  'DAMAGED_IN_TRANSIT',
])

export function getReturnReasonLabel(reasonType) {
  return (
    RETURN_REASON_OPTIONS.find((item) => item.value === reasonType)?.label ||
    reasonType ||
    'Không rõ'
  )
}

export const RETURN_STATUS_FILTER_OPTIONS = [
  { value: '', label: 'Tất cả trạng thái' },
  { value: 'REQUESTED', label: 'Chờ duyệt (REQUESTED)' },
  { value: 'APPROVED', label: 'Đã duyệt (APPROVED)' },
  { value: 'REJECTED', label: 'Từ chối (REJECTED)' },
  { value: 'DISPUTED', label: 'Khiếu nại (DISPUTED)' },
  { value: 'RETURN_SHIPPED', label: 'Đang hoàn hàng (RETURN_SHIPPED)' },
  { value: 'RETURN_RECEIVED', label: 'Đã nhận hàng hoàn (RETURN_RECEIVED)' },
  { value: 'REFUNDED', label: 'Đã hoàn tiền (REFUNDED)' },
  { value: 'CANCELLED', label: 'Đã hủy (CANCELLED)' },
]

const RETURN_ERROR_MESSAGES = {
  RETURN_WINDOW_EXPIRED: 'Đã quá thời hạn 15 ngày kể từ khi giao hàng thành công.',
  DISPUTE_WINDOW_EXPIRED: 'Đã quá thời hạn 48 giờ kể từ khi bị từ chối để gửi khiếu nại.',
  RETURN_ALREADY_EXISTS: 'Đơn hàng này đã có yêu cầu trả hàng đang xử lý hoặc đã hoàn tất.',
  INVALID_ORDER_STATE: 'Chỉ có thể yêu cầu trả hàng cho đơn đã giao thành công (DELIVERED).',
  SHIPMENT_NOT_DELIVERED: 'Đơn hàng chưa có thông tin giao hàng thành công hợp lệ.',
  INVALID_RETURN_STATE: 'Không thể thực hiện thao tác này ở trạng thái yêu cầu hiện tại.',
  PAYMENT_NOT_PAID: 'Không thể hoàn tiền vì thanh toán COD chưa được xác nhận đã thu (PAID).',
  INVALID_SHIPPING_REFUND: 'Chỉ được hoàn phí vận chuyển đối với lỗi từ cửa hàng hoặc vận chuyển.',
  PROVIDER_NOT_FOUND: 'Đơn vị vận chuyển không tồn tại hoặc đã ngừng hoạt động.',
  ACCESS_DENIED: 'Bạn không có quyền truy cập hoặc thao tác trên yêu cầu trả hàng này.',
}

export function mapReturnErrorMessage(error, fallback = 'Không thể thực hiện thao tác trả hàng.') {
  const code = error?.errorCode || error?.response?.data?.errorCode
  if (code && RETURN_ERROR_MESSAGES[code]) {
    return RETURN_ERROR_MESSAGES[code]
  }
  return error?.message || error?.response?.data?.message || fallback
}

export function parseEvidenceUrls(evidenceUrls) {
  if (!evidenceUrls || typeof evidenceUrls !== 'string') return []
  return evidenceUrls
    .split(/[\n,]+/)
    .map((s) => s.trim())
    .filter(Boolean)
}
