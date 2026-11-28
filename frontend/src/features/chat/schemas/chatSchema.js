import { z } from 'zod'

export const sendMessageSchema = z.object({
  content: z
    .string()
    .trim()
    .min(1, 'Vui lòng nhập nội dung tin nhắn')
    .max(5000, 'Tin nhắn tối đa 5000 ký tự'),
})
