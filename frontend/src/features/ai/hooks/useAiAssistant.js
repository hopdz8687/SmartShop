import { useMutation } from '@tanstack/react-query'
import { aiApi } from '@/features/ai/api/aiApi'

export function useAiChatMutation() {
  return useMutation({
    mutationFn: (message) => aiApi.chat(message),
  })
}

export function useAiSearchMutation() {
  return useMutation({
    mutationFn: (query) => aiApi.search(query),
  })
}
