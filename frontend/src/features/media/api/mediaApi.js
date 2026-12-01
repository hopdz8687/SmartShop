import { apiClient } from '@/services/apiClient'

export const mediaApi = {
  async getMediaAccessUrl(mediaId) {
    const res = await apiClient.get(`/media/${mediaId}/access-url`)
    return res.data
  },

  async uploadMedia(file, purpose, { onUploadProgress, signal } = {}) {
    const formData = new FormData()
    formData.append('file', file)
    formData.append('purpose', purpose)

    const res = await apiClient.post('/media/upload', formData, {
      headers: {
        'Content-Type': undefined,
      },
      timeout: 300000,
      onUploadProgress,
      signal,
    })
    return res.data
  },
}
