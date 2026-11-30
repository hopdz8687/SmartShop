import { useMutation } from '@tanstack/react-query'
import { aiApi } from '@/features/ai/api/aiApi'

export function useAiChatMutation() {
  return useMutation({
    mutationFn: (input) => {
      if (typeof input === 'string') {
        return aiApi.chat(input)
      }
      return aiApi.chat(input?.message, input?.history)
    },
  })
}

export function useAiSearchMutation() {
  return useMutation({
    mutationFn: (query) => aiApi.search(query),
  })
}
