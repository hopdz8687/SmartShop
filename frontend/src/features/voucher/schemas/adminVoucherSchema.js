import { z } from 'zod'
import { sellerVoucherSchema } from '@/features/voucher/schemas/sellerVoucherSchema'

export function createAdminVoucherSchema(currentUsedCount = 0) {
  return sellerVoucherSchema
    .extend({
      scopeType: z.enum(['PLATFORM', 'SHIPPING'], {
        required_error: 'Vui lòng chọn loại voucher',
      }),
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
