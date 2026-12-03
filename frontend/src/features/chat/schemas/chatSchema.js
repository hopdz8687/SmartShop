import { z } from 'zod'

export const sendMessageSchema = z
  .object({
    content: z
      .string()
      .trim()
      .max(5000, 'Tin nhắn tối đa 5000 ký tự')
      .optional()
      .default(''),
    mediaIds: z
      .array(z.number().int().positive())
      .max(5, 'Mỗi tin nhắn chỉ được đính kèm tối đa 5 tệp')
      .optional()
      .default([]),
  })
  .refine((data) => data.content.length > 0 || data.mediaIds.length > 0, {
    message: 'Vui lòng nhập nội dung tin nhắn hoặc chọn ảnh/video',
    path: ['content'],
  })
