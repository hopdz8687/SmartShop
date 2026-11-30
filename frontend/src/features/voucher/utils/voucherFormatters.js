import { formatCurrency } from '@/features/catalog/utils/catalogFormatters'

export function formatVoucherBenefit(voucher) {
  if (!voucher) return ''
  if (voucher.discountType === 'PERCENTAGE') {
    const value = Number(voucher.discountValue || 0)
    const pctText = Number.isInteger(value) ? `${value}%` : `${value}%`
    if (voucher.maxDiscountAmount != null) {
      return `Giảm ${pctText} (tối đa ${formatCurrency(voucher.maxDiscountAmount)})`
    }
    return `Giảm ${pctText}`
  }
  return `Giảm ${formatCurrency(voucher.discountValue)}`
}

export function formatVoucherShortBenefit(voucher) {
  if (!voucher) return ''
  if (voucher.discountType === 'PERCENTAGE') {
    return `${Number(voucher.discountValue || 0)}%`
  }
  return formatCurrency(voucher.discountValue)
}

export function formatVoucherMinOrder(voucher) {
  if (!voucher) return ''
  const min = Number(voucher.minOrderAmount || 0)
  if (min <= 0) {
    return 'Áp dụng cho mọi đơn hàng'
  }
  return `Đơn tối thiểu ${formatCurrency(min)}`
}

export function formatVoucherDate(value) {
  if (!value) return '—'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(date)
}

export function checkVoucherMinOrderEligibility(voucher, baseAmount) {
  const min = Number(voucher?.minOrderAmount || 0)
  const base = Number(baseAmount || 0)
  if (min <= 0 || base >= min) {
    return { eligible: true, missingAmount: 0 }
  }
  return { eligible: false, missingAmount: min - base }
}

const VOUCHER_ERROR_MESSAGES = {
  VOUCHER_NOT_FOUND: 'Mã voucher không tồn tại hoặc đã hết hạn / ngừng áp dụng.',
  VOUCHER_CODE_EXISTS: 'Mã voucher này đã tồn tại trong hệ thống. Vui lòng chọn mã khác.',
  VOUCHER_EXPIRED: 'Voucher đã hết hạn sử dụng.',
  VOUCHER_NOT_STARTED: 'Voucher chưa đến thời gian bắt đầu áp dụng.',
  VOUCHER_INACTIVE: 'Voucher hiện đang tạm ngưng hoạt động.',
  VOUCHER_MIN_ORDER_NOT_MET: 'Giá trị đơn hàng chưa đạt mức tối thiểu của voucher.',
  VOUCHER_USAGE_LIMIT_REACHED: 'Voucher đã hết lượt sử dụng.',
  VOUCHER_USER_LIMIT_REACHED: 'Bạn đã dùng hết số lượt cho phép của voucher này.',
  VOUCHER_STORE_MISMATCH: 'Voucher này không áp dụng cho cửa hàng đã chọn.',
  INVALID_VOUCHER_SCOPE: 'Loại voucher không phù hợp với vị trí áp dụng.',
  INVALID_DISCOUNT_VALUE: 'Giá trị giảm giá không hợp lệ.',
  INVALID_MAX_DISCOUNT: 'Mức giảm tối đa chỉ áp dụng cho voucher phần trăm và phải lớn hơn 0.',
  INVALID_MIN_ORDER_AMOUNT: 'Đơn hàng tối thiểu không được âm.',
  INVALID_USAGE_LIMIT: 'Giới hạn lượt sử dụng phải lớn hơn 0 và không nhỏ hơn số lượt đã dùng.',
  INVALID_VOUCHER_DATES: 'Thời gian kết thúc phải sau thời gian bắt đầu.',
  UNSUPPORTED_VOUCHER_SCOPE: 'Voucher vận chuyển chưa được hỗ trợ trong bước thanh toán hiện tại.',
  DUPLICATE_STORE_VOUCHER: 'Mỗi cửa hàng chỉ được áp dụng tối đa 1 Shop Voucher.',
}

export function mapVoucherErrorMessage(error, fallback = 'Không thể áp dụng voucher này.') {
  const code = error?.errorCode || error?.response?.data?.errorCode
  if (code && VOUCHER_ERROR_MESSAGES[code]) {
    return VOUCHER_ERROR_MESSAGES[code]
  }
  return error?.message || error?.response?.data?.message || fallback
}
