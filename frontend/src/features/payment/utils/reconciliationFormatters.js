export const TRANSACTION_STATUS_FILTER_OPTIONS = [
  { value: 'RECONCILIATION_REQUIRED', label: 'Cần đối soát' },
  { value: 'RECONCILED', label: 'Đã đối soát' },
  { value: 'SUCCEEDED', label: 'Thành công' },
  { value: 'PENDING', label: 'Đang chờ' },
  { value: 'FAILED', label: 'Thất bại' },
  { value: 'EXPIRED', label: 'Hết hạn' },
  { value: 'CANCELLED', label: 'Đã hủy' },
]

export const TRANSACTION_STATUS_META = {
  RECONCILIATION_REQUIRED: {
    label: 'Cần đối soát',
    className: 'border-amber-200 bg-amber-50 text-amber-800',
  },
  RECONCILED: {
    label: 'Đã đối soát',
    className: 'border-emerald-200 bg-emerald-50 text-emerald-800',
  },
  SUCCEEDED: {
    label: 'Thành công',
    className: 'border-emerald-200 bg-emerald-50 text-emerald-700',
  },
  PENDING: {
    label: 'Đang chờ',
    className: 'border-blue-200 bg-blue-50 text-blue-700',
  },
  FAILED: {
    label: 'Thất bại',
    className: 'border-red-200 bg-red-50 text-red-700',
  },
  EXPIRED: {
    label: 'Hết hạn',
    className: 'border-slate-200 bg-slate-100 text-slate-700',
  },
  CANCELLED: {
    label: 'Đã hủy',
    className: 'border-slate-200 bg-slate-100 text-slate-600',
  },
}

export const RECONCILIATION_OUTCOME_META = {
  NONE: {
    label: 'Chưa xử lý',
    className: 'border-slate-200 bg-slate-50 text-slate-600',
  },
  SETTLED_MANUALLY: {
    label: 'Xác nhận đã thanh toán',
    className: 'border-emerald-200 bg-emerald-50 text-emerald-800',
  },
  REFUNDED_TO_CUSTOMER: {
    label: 'Đã hoàn tiền thủ công',
    className: 'border-blue-200 bg-blue-50 text-blue-800',
  },
  DUPLICATE_OR_INVALID: {
    label: 'Trùng / Không hợp lệ',
    className: 'border-slate-300 bg-slate-100 text-slate-700',
  },
}

export function mapReconciliationErrorMessage(error) {
  const code = error?.errorCode
  switch (code) {
    case 'INVALID_TRANSACTION_STATE':
      return 'Giao dịch không còn ở trạng thái Cần đối soát (có thể đã được Admin khác xử lý).'
    case 'RECONCILIATION_SETTLEMENT_INELIGIBLE':
      return (
        error?.message ||
        'Không thể xác nhận thanh toán thủ công vì có SellerOrder đã hủy hoặc Payment không còn PENDING.'
      )
    case 'INVALID_REFUND_AMOUNT':
      return 'Số tiền hoàn không hợp lệ (phải lớn hơn 0 và không vượt quá số tiền giao dịch).'
    case 'INVALID_RECONCILIATION_REQUEST':
    case 'INVALID_RECONCILIATION_OUTCOME':
      return error?.message || 'Dữ liệu đối soát không hợp lệ. Vui lòng kiểm tra lại.'
    case 'PAYMENT_TRANSACTION_NOT_FOUND':
      return 'Không tìm thấy giao dịch thanh toán yêu cầu.'
    case 'ACCESS_DENIED':
      return 'Bạn không có quyền truy cập chức năng đối soát Admin.'
    default:
      return error?.message || 'Không thể xử lý yêu cầu. Vui lòng thử lại.'
  }
}
