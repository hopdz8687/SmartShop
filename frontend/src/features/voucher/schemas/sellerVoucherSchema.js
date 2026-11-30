import { z } from 'zod'

function optionalPositiveNumber(fieldLabel, isInteger = false) {
  return z.preprocess(
    (val) => {
      if (val === '' || val === null || val === undefined) return null
      const num = Number(val)
      return Number.isNaN(num) ? val : num
    },
    isInteger
      ? z
          .number({ invalid_type_error: `${fieldLabel} phải là số nguyên` })
          .int(`${fieldLabel} phải là số nguyên`)
          .min(1, `${fieldLabel} phải lớn hơn hoặc bằng 1`)
          .nullable()
      : z
          .number({ invalid_type_error: `${fieldLabel} phải là số hợp lệ` })
          .positive(`${fieldLabel} phải lớn hơn 0`)
          .nullable(),
  )
}

export const sellerVoucherSchema = z
  .object({
    code: z
      .string()
      .trim()
      .min(1, 'Vui lòng nhập mã voucher')
      .max(40, 'Mã voucher tối đa 40 ký tự')
      .regex(/^[A-Za-z0-9_-]+$/, 'Mã voucher chỉ được chứa chữ, số, dấu gạch dưới (_) và gạch ngang (-)'),
    name: z
      .string()
      .trim()
      .min(1, 'Vui lòng nhập tên voucher')
      .max(150, 'Tên voucher tối đa 150 ký tự'),
    description: z
      .string()
      .max(500, 'Mô tả tối đa 500 ký tự')
      .optional()
      .or(z.literal('')),
    discountType: z.enum(['FIXED_AMOUNT', 'PERCENTAGE']),
    discountValue: z.coerce
      .number({ invalid_type_error: 'Giá trị giảm phải là số hợp lệ' })
      .positive('Giá trị giảm phải lớn hơn 0'),
    maxDiscountAmount: optionalPositiveNumber('Mức giảm tối đa', false),
    minOrderAmount: z.coerce
      .number({ invalid_type_error: 'Đơn tối thiểu phải là số hợp lệ' })
      .min(0, 'Đơn tối thiểu không được âm'),
    usageLimit: optionalPositiveNumber('Tổng lượt sử dụng', true),
    usageLimitPerUser: z.coerce
      .number({ invalid_type_error: 'Giới hạn mỗi khách phải là số nguyên' })
      .int('Giới hạn mỗi khách phải là số nguyên')
      .min(1, 'Giới hạn mỗi khách phải tối thiểu 1'),
    startAt: z.string().min(1, 'Vui lòng chọn thời gian bắt đầu'),
    endAt: z.string().min(1, 'Vui lòng chọn thời gian kết thúc'),
    status: z.enum(['ACTIVE', 'INACTIVE']),
  })
  .superRefine((data, ctx) => {
    if (data.discountType === 'PERCENTAGE' && data.discountValue > 100) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ['discountValue'],
        message: 'Giảm theo phần trăm không được vượt quá 100%',
      })
    }

    if (data.discountType === 'FIXED_AMOUNT' && data.maxDiscountAmount != null) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        path: ['maxDiscountAmount'],
        message: 'Mức giảm tối đa chỉ áp dụng cho voucher giảm theo phần trăm',
      })
    }

    if (data.startAt && data.endAt) {
      const start = new Date(data.startAt)
      const end = new Date(data.endAt)
      if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime()) || end <= start) {
        ctx.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['endAt'],
          message: 'Thời gian kết thúc phải sau thời gian bắt đầu',
        })
      }
    }
  })
