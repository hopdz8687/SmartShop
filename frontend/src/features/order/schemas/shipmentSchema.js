import { z } from 'zod'

export const shipOrderSchema = z.object({
  providerId: z
    .string()
    .trim()
    .refine(
      (val) => val === '' || (/^\d+$/.test(val) && Number(val) > 0),
      'ID đơn vị vận chuyển phải là số nguyên dương',
    )
    .optional()
    .or(z.literal('')),
  trackingCode: z
    .string()
    .max(100, 'Mã vận đơn tối đa 100 ký tự')
    .optional()
    .or(z.literal('')),
  note: z
    .string()
    .max(1000, 'Ghi chú tối đa 1000 ký tự')
    .optional()
    .or(z.literal('')),
})

export const adminDeliverSchema = z.object({
  shipmentId: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập Shipment ID')
    .refine(
      (val) => /^\d+$/.test(val) && Number(val) > 0,
      'Shipment ID phải là số nguyên dương',
    ),
})
