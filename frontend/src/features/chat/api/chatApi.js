import { apiClient } from '@/services/apiClient'

export const chatApi = {
  async getConversations({ page = 0, size = 20 } = {}) {
    const res = await apiClient.get('/conversations', {
      params: { page, size },
    })
    return res.data
  },

  async getTargets({ keyword, type = 'ALL', senderIdentityType = 'USER', page = 0, size = 20 } = {}) {
    const res = await apiClient.get('/conversations/targets', {
      params: {
        keyword: keyword?.trim() || undefined,
        type,
        senderIdentityType,
        page,
        size,
      },
    })
    return res.data
  },

  async openOrCreateConversation(payload) {
    const body =
      typeof payload === 'object' && payload !== null
        ? payload
        : { storeId: payload }
    const res = await apiClient.post('/conversations', body)
    return res.data
  },

  async getConversationMessages(conversationId, { page = 0, size = 30 } = {}) {
    const search = new URLSearchParams()
    search.set('page', String(page))
    search.set('size', String(size))
    search.append('sort', 'createdAt,desc')
    search.append('sort', 'id,desc')

    const res = await apiClient.get(
      `/conversations/${conversationId}/messages?${search.toString()}`,
    )
    return res.data
  },

  async sendMessage(conversationId, payload) {
    const body =
      typeof payload === 'string'
        ? { content: payload }
        : {
            ...(payload?.content ? { content: payload.content } : {}),
            ...(payload?.mediaIds?.length ? { mediaIds: payload.mediaIds } : {}),
          }
    const res = await apiClient.post(`/conversations/${conversationId}/messages`, body)
    return res.data
  },

  async deleteMessageForMe(conversationId, messageId) {
    const res = await apiClient.delete(`/conversations/${conversationId}/messages/${messageId}`)
    return res.data
  },

  async recallMessage(conversationId, messageId) {
    const res = await apiClient.post(`/conversations/${conversationId}/messages/${messageId}/recall`)
    return res.data
  },

  async deleteConversation(conversationId) {
    const res = await apiClient.delete(`/conversations/${conversationId}`)
    return res.data
  },

  async getTotalUnreadCount() {
    const res = await apiClient.get('/conversations/unread-count')
    return res.data
  },

  async markConversationAsRead(conversationId, lastReadMessageId) {
    const body = lastReadMessageId != null ? { lastReadMessageId } : {}
    const res = await apiClient.post(`/conversations/${conversationId}/read`, body)
    return res.data
  },
}
