import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { chatApi } from '@/features/chat/api/chatApi'

export const CONVERSATIONS_QUERY_KEY = ['chat', 'conversations']
export const conversationMessagesQueryKey = (conversationId) => [
  'chat',
  'messages',
  String(conversationId),
]

export function useConversationsQuery({ page = 0, size = 20, enabled = true } = {}) {
  return useQuery({
    queryKey: [...CONVERSATIONS_QUERY_KEY, { page, size }],
    queryFn: () => chatApi.getConversations({ page, size }),
    enabled,
    refetchInterval: 8000,
    refetchIntervalInBackground: false,
  })
}

export function useConversationMessagesQuery(conversationId, { size = 30 } = {}) {
  return useQuery({
    queryKey: conversationMessagesQueryKey(conversationId),
    queryFn: () => chatApi.getConversationMessages(conversationId, { page: 0, size }),
    enabled: Boolean(conversationId),
    refetchInterval: 4000,
    refetchIntervalInBackground: false,
  })
}

export function useChatTargetsQuery({
  keyword = '',
  type = 'ALL',
  senderIdentityType = 'USER',
  page = 0,
  size = 20,
  enabled = false,
} = {}) {
  const cleanKeyword = keyword.trim()
  return useQuery({
    queryKey: ['chat', 'targets', { keyword: cleanKeyword, type, senderIdentityType, page, size }],
    queryFn: () =>
      chatApi.getTargets({
        keyword: cleanKeyword,
        type,
        senderIdentityType,
        page,
        size,
      }),
    enabled,
  })
}

export function useOpenConversationMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload) => chatApi.openOrCreateConversation(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: CONVERSATIONS_QUERY_KEY })
    },
  })
}

export function useSendMessageMutation(conversationId) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (content) => chatApi.sendMessage(conversationId, content),
    onSuccess: () => {
      if (conversationId) {
        queryClient.invalidateQueries({
          queryKey: conversationMessagesQueryKey(conversationId),
        })
      }
      queryClient.invalidateQueries({ queryKey: CONVERSATIONS_QUERY_KEY })
    },
  })
}
