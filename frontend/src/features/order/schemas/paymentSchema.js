import { z } from 'zod'

export const adminMarkCodNoteSchema = z.object({
  note: z
    .string()
    .max(1000, 'Ghi chú tối đa 1000 ký tự')
    .optional()
    .or(z.literal('')),
})
