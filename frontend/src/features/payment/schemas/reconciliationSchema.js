import { z } from 'zod'

export const RECONCILIATION_OUTCOMES = [
  'SETTLED_MANUALLY',
  'REFUNDED_TO_CUSTOMER',
  'DUPLICATE_OR_INVALID',
]

export function createReconcileSchema(maxTransactionAmount) {
  return z
    .object({
      outcome: z.enum(RECONCILIATION_OUTCOMES, {
        errorMap: () => ({ message: 'Vui lòng chọn kết quả đối soát hợp lệ' }),
      }),
      refundAmount: z.string().optional().default(''),
      reconciliationReference: z
        .string()
        .max(120, 'Mã tham chiếu không được vượt quá 120 ký tự')
        .optional()
        .default(''),
      reconciliationNote: z
        .string()
        .trim()
        .min(1, 'Vui lòng nhập ghi chú đối soát')
        .max(1000, 'Ghi chú đối soát không được vượt quá 1000 ký tự'),
    })
    .superRefine((data, ctx) => {
      const ref = (data.reconciliationReference || '').trim()
      const refundRaw = (data.refundAmount || '').trim()

      if (data.outcome === 'SETTLED_MANUALLY' && !ref) {
        ctx.addIssue({
          code: z.ZodIssueCode.custom,
          path: ['reconciliationReference'],
          message: 'Vui lòng nhập mã tham chiếu xác minh từ VNPay Merchant Portal',
        })
      }

      if (data.outcome === 'REFUNDED_TO_CUSTOMER') {
        if (!ref) {
          ctx.addIssue({
            code: z.ZodIssueCode.custom,
            path: ['reconciliationReference'],
            message: 'Vui lòng nhập mã tham chiếu hoàn tiền',
          })
        }

        if (!refundRaw) {
          ctx.addIssue({
            code: z.ZodIssueCode.custom,
            path: ['refundAmount'],
            message: 'Vui lòng nhập số tiền đã hoàn cho khách',
          })
          return
        }

        const parsed = Number(refundRaw)
        if (!Number.isFinite(parsed) || parsed <= 0) {
          ctx.addIssue({
            code: z.ZodIssueCode.custom,
            path: ['refundAmount'],
            message: 'Số tiền hoàn phải lớn hơn 0',
          })
          return
        }

        if (typeof maxTransactionAmount === 'number' && parsed > maxTransactionAmount) {
          ctx.addIssue({
            code: z.ZodIssueCode.custom,
            path: ['refundAmount'],
            message: 'Số tiền hoàn không được vượt quá số tiền giao dịch',
          })
        }
      }
    })
}
