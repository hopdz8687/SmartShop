import { z } from 'zod'

export const USERNAME_REGEX = /^[a-z0-9._]{3,30}$/

export const editProfileSchema = z.object({
  fullName: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập tên hiển thị.')
    .max(150, 'Tên hiển thị tối đa 150 ký tự.'),
  username: z
    .string()
    .trim()
    .toLowerCase()
    .min(3, 'Username phải có ít nhất 3 ký tự.')
    .max(30, 'Username tối đa 30 ký tự.')
    .regex(
      USERNAME_REGEX,
      'Username chỉ gồm chữ thường (a-z), số (0-9), dấu chấm (.) và gạch dưới (_).',
    ),
  bio: z
    .string()
    .max(500, 'Tiểu sử tối đa 500 ký tự.')
    .optional()
    .default(''),
})
