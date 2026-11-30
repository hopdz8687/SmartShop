import { z } from 'zod'
import { sellerVoucherSchema } from '@/features/voucher/schemas/sellerVoucherSchema'

const adminUsageLimitSchema = z.preprocess(
  (val) => {
    if (val === '' || val === null || val === undefined) return null
    if (typeof val === 'string') {
      const trimmed = val.trim()
      if (trimmed === '') return null
      return Number(trimmed)
    }
    return val
  },
  z
    .number({ invalid_type_error: 'Tổng lượt sử dụng phải là số nguyên hợp lệ' })
    .refine((val) => !Number.isNaN(val), 'Tổng lượt sử dụng phải là số nguyên hợp lệ')
    .refine((val) => Number.isInteger(val), 'Tổng lượt sử dụng phải là số nguyên')
    .refine((val) => val >= 1, 'Tổng lượt sử dụng phải lớn hơn hoặc bằng 1')
    .nullable(),
)

export function createAdminVoucherSchema(currentUsedCount = 0) {
  return sellerVoucherSchema
    .safeExtend({
      scopeType: z.enum(['PLATFORM', 'SHIPPING'], {
        required_error: 'Vui lòng chọn loại voucher',
      }),
      usageLimit: adminUsageLimitSchema,
    })
    .superRefine((data, ctx) => {
      if (data.usageLimit != null && data.usageLimit < currentUsedCount) {
        ctx.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['usageLimit'],
          message: `Tổng lượt sử dụng không được nhỏ hơn số lượt đã dùng (${currentUsedCount})`,
        })
      }
    })
}
