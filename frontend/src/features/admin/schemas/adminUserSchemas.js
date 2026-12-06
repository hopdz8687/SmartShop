import { z } from 'zod'

export const adminUpdateUserSchema = z.object({
  fullName: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập họ và tên')
    .max(150, 'Họ và tên không vượt quá 150 ký tự'),
  email: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập email')
    .email('Email không đúng định dạng')
    .max(255, 'Email không vượt quá 255 ký tự'),
})

export const adminResetPasswordSchema = z
  .object({
    newPassword: z
      .string()
      .min(8, 'Mật khẩu mới phải có ít nhất 8 ký tự')
      .max(72, 'Mật khẩu mới không vượt quá 72 ký tự')
      .refine((value) => value.trim().length > 0, {
        message: 'Mật khẩu mới không được chỉ gồm khoảng trắng',
      }),
    confirmPassword: z.string().min(1, 'Vui lòng xác nhận mật khẩu mới'),
  })
  .refine((data) => data.newPassword === data.confirmPassword, {
    message: 'Mật khẩu xác nhận không khớp',
    path: ['confirmPassword'],
  })
