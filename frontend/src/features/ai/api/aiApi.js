import { apiClient } from '@/services/apiClient'

const AI_REQUEST_TIMEOUT_MS = 25000

export const aiApi = {
  async chat(message) {
    const res = await apiClient.post(
      '/ai/chat',
      { message },
      { timeout: AI_REQUEST_TIMEOUT_MS },
    )
    return res.data
  },

  async search(query) {
    const res = await apiClient.post(
      '/ai/search',
      { query },
      { timeout: AI_REQUEST_TIMEOUT_MS },
    )
    return res.data
  },
}
