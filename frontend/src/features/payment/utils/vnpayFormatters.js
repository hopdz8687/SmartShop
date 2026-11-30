export function mapVnPayErrorMessage(error) {
  const code = error?.errorCode
  switch (code) {
    case 'VNPAY_NOT_CONFIGURED':
      return 'Cổng thanh toán VNPay hiện chưa được cấu hình trên hệ thống.'
    case 'ORDER_CANCELLED':
      return 'Đơn hàng đã bị hủy, không thể thực hiện thanh toán.'
    case 'ORDER_PAYMENT_EXPIRED':
      return 'Đơn hàng đã quá thời hạn thanh toán VNPay (30 phút).'
    case 'PAYMENT_ALREADY_CONFIRMED':
      return 'Đơn hàng này đã được thanh toán hoặc đang chờ Admin đối soát.'
    case 'PAYMENT_TRANSACTION_PENDING':
      return 'Đơn hàng đang có giao dịch VNPay chờ xác nhận. Vui lòng dùng "Thanh toán lại (Retry)" nếu bạn muốn tạo giao dịch mới.'
    case 'PAYMENT_TRANSACTION_STATE_CHANGED':
      return 'Trạng thái giao dịch vừa thay đổi. Vui lòng tải lại trang và thử lại.'
    case 'NO_PAYABLE_AMOUNT':
      return 'Đơn hàng không còn khoản thanh toán VNPay nào cần xử lý.'
    case 'INVALID_PAYMENT_METHOD':
      return 'Đơn hàng này không sử dụng phương thức thanh toán VNPay.'
    case 'INVALID_PAYMENT_STATE':
      return 'Trạng thái thanh toán của đơn hàng không còn hợp lệ để khởi tạo giao dịch.'
    case 'INVALID_VNPAY_SIGNATURE':
      return 'Chữ ký xác thực VNPay không hợp lệ. Dữ liệu trả về có thể đã bị thay đổi.'
    case 'INVALID_VNPAY_AMOUNT':
    case 'INVALID_VNPAY_MERCHANT':
    case 'INVALID_VNPAY_CURRENCY':
    case 'INVALID_VNPAY_RETURN':
      return error?.message || 'Tham số trả về từ VNPay không hợp lệ.'
    case 'PAYMENT_TRANSACTION_NOT_FOUND':
      return 'Không tìm thấy giao dịch VNPay tương ứng.'
    case 'ACCESS_DENIED':
      return 'Bạn không có quyền truy cập giao dịch thanh toán này.'
    default:
      return error?.message || 'Không thể xử lý yêu cầu thanh toán VNPay. Vui lòng thử lại.'
  }
}
