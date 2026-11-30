import { apiClient } from '@/services/apiClient'

const AI_REQUEST_TIMEOUT_MS = 45000

export const aiApi = {
  async chat(message, history = []) {
    const payload = { message }
    if (Array.isArray(history) && history.length > 0) {
      payload.history = history
    }
    const res = await apiClient.post('/ai/chat', payload, {
      timeout: AI_REQUEST_TIMEOUT_MS,
    })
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
