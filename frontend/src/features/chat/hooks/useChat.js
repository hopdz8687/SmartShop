import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { chatApi } from '@/features/chat/api/chatApi'

export const CONVERSATIONS_QUERY_KEY = ['chat', 'conversations']
export const TOTAL_UNREAD_COUNT_QUERY_KEY = ['chat', 'unread-count']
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

export function useTotalUnreadCountQuery({ enabled = true } = {}) {
  return useQuery({
    queryKey: TOTAL_UNREAD_COUNT_QUERY_KEY,
    queryFn: () => chatApi.getTotalUnreadCount(),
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
      queryClient.invalidateQueries({ queryKey: TOTAL_UNREAD_COUNT_QUERY_KEY })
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
      queryClient.invalidateQueries({ queryKey: TOTAL_UNREAD_COUNT_QUERY_KEY })
    },
  })
}

export function useDeleteMessageForMeMutation(conversationId) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (messageId) => chatApi.deleteMessageForMe(conversationId, messageId),
    onSuccess: (_, messageId) => {
      if (conversationId) {
        queryClient.setQueryData(conversationMessagesQueryKey(conversationId), (old) => {
          const content = old?.data?.content
          if (!Array.isArray(content)) return old
          return {
            ...old,
            data: {
              ...old.data,
              content: content.filter((m) => m.id !== messageId),
            },
          }
        })
        queryClient.invalidateQueries({
          queryKey: conversationMessagesQueryKey(conversationId),
        })
      }
      queryClient.invalidateQueries({ queryKey: CONVERSATIONS_QUERY_KEY })
      queryClient.invalidateQueries({ queryKey: TOTAL_UNREAD_COUNT_QUERY_KEY })
    },
  })
}

export function useRecallMessageMutation(conversationId) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (messageId) => chatApi.recallMessage(conversationId, messageId),
    onSuccess: (res) => {
      const updated = res?.data
      if (conversationId) {
        if (updated?.id) {
          queryClient.setQueryData(conversationMessagesQueryKey(conversationId), (old) => {
            const content = old?.data?.content
            if (!Array.isArray(content)) return old
            return {
              ...old,
              data: {
                ...old.data,
                content: content.map((m) => (m.id === updated.id ? updated : m)),
              },
            }
          })
        }
        queryClient.invalidateQueries({
          queryKey: conversationMessagesQueryKey(conversationId),
        })
      }
      queryClient.invalidateQueries({ queryKey: CONVERSATIONS_QUERY_KEY })
      queryClient.invalidateQueries({ queryKey: TOTAL_UNREAD_COUNT_QUERY_KEY })
    },
  })
}

export function useDeleteConversationMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (conversationId) => chatApi.deleteConversation(conversationId),
    onSuccess: (_, conversationId) => {
      if (conversationId) {
        queryClient.removeQueries({
          queryKey: conversationMessagesQueryKey(conversationId),
        })
        queryClient.setQueriesData({ queryKey: CONVERSATIONS_QUERY_KEY }, (old) => {
          const content = old?.data?.content
          if (!Array.isArray(content)) return old
          return {
            ...old,
            data: {
              ...old.data,
              content: content.filter((c) => String(c.id) !== String(conversationId)),
            },
          }
        })
      }
      queryClient.invalidateQueries({ queryKey: CONVERSATIONS_QUERY_KEY })
      queryClient.invalidateQueries({ queryKey: TOTAL_UNREAD_COUNT_QUERY_KEY })
    },
  })
}

export function useMarkConversationAsReadMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ conversationId, lastReadMessageId }) =>
      chatApi.markConversationAsRead(conversationId, lastReadMessageId),
    onSuccess: (res, variables) => {
      const targetConversationId = variables?.conversationId
      const lastReadMessageId = variables?.lastReadMessageId
      const currentUserId = variables?.currentUserId
      const markedCount = res?.data?.markedCount ?? 0
      const readAt = res?.data?.readAt || new Date().toISOString()

      if (targetConversationId) {
        if (markedCount > 0) {
          queryClient.setQueriesData({ queryKey: CONVERSATIONS_QUERY_KEY }, (old) => {
            const content = old?.data?.content
            if (!Array.isArray(content)) return old
            return {
              ...old,
              data: {
                ...old.data,
                content: content.map((conv) =>
                  String(conv.id) === String(targetConversationId)
                    ? {
                        ...conv,
                        unreadCount: Math.max(0, (conv.unreadCount ?? 0) - markedCount),
                      }
                    : conv,
                ),
              },
            }
          })

          queryClient.setQueryData(TOTAL_UNREAD_COUNT_QUERY_KEY, (old) => {
            const currentTotal = old?.data?.totalUnreadCount
            if (typeof currentTotal !== 'number') return old
            return {
              ...old,
              data: {
                ...old.data,
                totalUnreadCount: Math.max(0, currentTotal - markedCount),
              },
            }
          })
        }

        if (lastReadMessageId != null) {
          queryClient.setQueryData(
            conversationMessagesQueryKey(targetConversationId),
            (old) => {
              const content = old?.data?.content
              if (!Array.isArray(content)) return old
              return {
                ...old,
                data: {
                  ...old.data,
                  content: content.map((m) =>
                    m.id <= lastReadMessageId &&
                    (currentUserId == null || m.senderId !== currentUserId) &&
                    m.messageType !== 'SYSTEM' &&
                    !m.recalled &&
                    !m.read &&
                    m.readAt == null
                      ? { ...m, read: true, readAt }
                      : m,
                  ),
                },
              }
            },
          )
        }
      }

      queryClient.invalidateQueries({ queryKey: CONVERSATIONS_QUERY_KEY })
      queryClient.invalidateQueries({ queryKey: TOTAL_UNREAD_COUNT_QUERY_KEY })
    },
  })
}
