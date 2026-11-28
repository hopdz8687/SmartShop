import { z } from 'zod'

export const addressSchema = z.object({
  recipientName: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập họ tên người nhận')
    .max(150, 'Họ tên tối đa 150 ký tự'),
  phone: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập số điện thoại')
    .max(20, 'Số điện thoại tối đa 20 ký tự'),
  province: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập Tỉnh / Thành phố')
    .max(100, 'Tỉnh / Thành phố tối đa 100 ký tự'),
  district: z
    .string()
    .trim()
    .max(100, 'Quận / Huyện tối đa 100 ký tự')
    .optional()
    .or(z.literal('')),
  ward: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập Phường / Xã')
    .max(100, 'Phường / Xã tối đa 100 ký tự'),
  addressDetail: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập địa chỉ chi tiết')
    .max(500, 'Địa chỉ chi tiết tối đa 500 ký tự'),
  isDefault: z.boolean().optional(),
})
