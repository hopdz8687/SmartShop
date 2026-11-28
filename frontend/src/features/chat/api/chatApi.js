import { apiClient } from '@/services/apiClient'

export const chatApi = {
  async getConversations({ page = 0, size = 20 } = {}) {
    const res = await apiClient.get('/conversations', {
      params: { page, size },
    })
    return res.data
  },

  async openOrCreateConversation(storeId) {
    const res = await apiClient.post('/conversations', { storeId })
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

  async sendMessage(conversationId, content) {
    const res = await apiClient.post(`/conversations/${conversationId}/messages`, {
      content,
    })
    return res.data
  },
}
