import { z } from 'zod'

export const REVIEW_REPORT_REASONS = [
  { value: 'SPAM', label: 'Spam hoặc quảng cáo rác' },
  { value: 'OFFENSIVE', label: 'Ngôn từ xúc phạm, công kích' },
  { value: 'FAKE_REVIEW', label: 'Đánh giá giả mạo, sai sự thật' },
  { value: 'INAPPROPRIATE_MEDIA', label: 'Hình ảnh / video không phù hợp' },
  { value: 'OTHER', label: 'Lý do khác' },
]

export const PRODUCT_REVIEW_WRITING_HINTS = [
  'Chất lượng sản phẩm',
  'Đúng mô tả',
  'Đóng gói sản phẩm',
  'Giá trị so với giá tiền',
]

export const STORE_REVIEW_WRITING_HINTS = [
  'Tư vấn và hỗ trợ khách hàng',
  'Thái độ phục vụ',
  'Tốc độ xử lý đơn hàng',
  'Đóng gói và chuẩn bị hàng',
]

export const reviewFormSchema = z.object({
  rating: z
    .number({
      required_error: 'Vui lòng chọn số sao đánh giá.',
      invalid_type_error: 'Vui lòng chọn số sao từ 1 đến 5.',
    })
    .int()
    .min(1, 'Vui lòng chọn từ 1 đến 5 sao.')
    .max(5, 'Số sao tối đa là 5.'),
  comment: z
    .string()
    .max(2000, 'Nhận xét không được vượt quá 2000 ký tự.')
    .optional()
    .or(z.literal('')),
})

export const reviewReportSchema = z.object({
  reasonCode: z.enum(
    ['SPAM', 'OFFENSIVE', 'FAKE_REVIEW', 'INAPPROPRIATE_MEDIA', 'OTHER'],
    {
      required_error: 'Vui lòng chọn lý do báo cáo.',
    },
  ),
  reasonDetail: z
    .string()
    .max(1000, 'Chi tiết báo cáo không được vượt quá 1000 ký tự.')
    .optional()
    .or(z.literal('')),
})

export const sellerReplySchema = z.object({
  replyText: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập nội dung phản hồi.')
    .max(2000, 'Nội dung phản hồi không được vượt quá 2000 ký tự.'),
})

export const adminModerationNoteSchema = z.object({
  note: z
    .string()
    .max(1000, 'Ghi chú / lý do không được vượt quá 1000 ký tự.')
    .optional()
    .or(z.literal('')),
})
