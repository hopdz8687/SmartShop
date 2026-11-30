import { z } from 'zod'

export const createReturnSchema = z.object({
  reasonType: z.enum(
    ['DEFECTIVE', 'WRONG_ITEM', 'MISSING_ITEM', 'DAMAGED_IN_TRANSIT', 'OTHER'],
    { required_error: 'Vui lòng chọn lý do trả hàng' },
  ),
  reasonDetail: z
    .string()
    .trim()
    .min(1, 'Vui lòng mô tả chi tiết lý do trả hàng')
    .max(1000, 'Mô tả tối đa 1000 ký tự'),
  evidenceUrls: z
    .string()
    .max(2000, 'Đường dẫn minh chứng tối đa 2000 ký tự')
    .optional()
    .or(z.literal('')),
  refundBankName: z
    .string()
    .max(150, 'Tên ngân hàng tối đa 150 ký tự')
    .optional()
    .or(z.literal('')),
  refundBankAccount: z
    .string()
    .max(100, 'Số tài khoản tối đa 100 ký tự')
    .optional()
    .or(z.literal('')),
  refundAccountHolder: z
    .string()
    .max(150, 'Tên chủ tài khoản tối đa 150 ký tự')
    .optional()
    .or(z.literal('')),
})

export const rejectReturnSchema = z.object({
  reason: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập lý do từ chối')
    .max(1000, 'Lý do từ chối tối đa 1000 ký tự'),
})

export const disputeReturnSchema = z.object({
  reason: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập lý do khiếu nại')
    .max(1000, 'Lý do khiếu nại tối đa 1000 ký tự'),
})

export const approveNoteSchema = z.object({
  note: z
    .string()
    .max(1000, 'Ghi chú tối đa 1000 ký tự')
    .optional()
    .or(z.literal('')),
})

export const shipReturnSchema = z.object({
  returnProviderId: z
    .string()
    .trim()
    .min(1, 'Vui lòng chọn đơn vị vận chuyển')
    .refine((v) => /^\d+$/.test(v) && Number(v) > 0, 'Đơn vị vận chuyển không hợp lệ'),
  returnTrackingCode: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập mã vận đơn chiều về')
    .max(100, 'Mã vận đơn tối đa 100 ký tự'),
  note: z
    .string()
    .max(1000, 'Ghi chú tối đa 1000 ký tự')
    .optional()
    .or(z.literal('')),
})

export const receiveReturnSchema = z.object({
  restock: z.boolean(),
  note: z
    .string()
    .max(1000, 'Ghi chú tối đa 1000 ký tự')
    .optional()
    .or(z.literal('')),
})

export const resolveDisputeSchema = z.object({
  approved: z.boolean(),
  includeShippingFee: z.boolean().optional(),
  note: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập ghi chú xử lý tranh chấp')
    .max(1000, 'Ghi chú tối đa 1000 ký tự'),
})

export const confirmRefundSchema = z.object({
  includeShippingFee: z.boolean().optional(),
  refundReference: z
    .string()
    .max(120, 'Mã tham chiếu tối đa 120 ký tự')
    .optional()
    .or(z.literal('')),
  note: z
    .string()
    .max(1000, 'Ghi chú tối đa 1000 ký tự')
    .optional()
    .or(z.literal('')),
})
