import { apiClient } from '@/services/apiClient'

export const mediaApi = {
  async getMediaAccessUrl(mediaId) {
    const res = await apiClient.get(`/media/${mediaId}/access-url`)
    return res.data
  },
}
