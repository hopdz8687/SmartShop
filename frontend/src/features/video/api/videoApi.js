import { apiClient } from '@/services/apiClient'

export const videoApi = {
  async getFeed({ cursor, size = 6 } = {}) {
    const params = { size }
    if (cursor) {
      params.cursor = cursor
    }
    const res = await apiClient.get('/videos/feed', { params })
    return res.data
  },

  async getVideoDetail(videoId) {
    const res = await apiClient.get(`/videos/${videoId}`)
    return res.data
  },

  async getMyVideos({ page = 0, size = 12 } = {}) {
    const res = await apiClient.get('/users/me/videos', {
      params: { page, size },
    })
    return res.data
  },

  async deleteVideo(videoId) {
    const res = await apiClient.delete(`/videos/${videoId}`)
    return res.data
  },

  async likeVideo(videoId) {
    const res = await apiClient.post(`/videos/${videoId}/likes`)
    return res.data
  },

  async unlikeVideo(videoId) {
    const res = await apiClient.delete(`/videos/${videoId}/likes`)
    return res.data
  },

  async getComments(videoId, { page = 0, size = 20 } = {}) {
    const res = await apiClient.get(`/videos/${videoId}/comments`, {
      params: { page, size },
    })
    return res.data
  },

  async createComment(videoId, content) {
    const res = await apiClient.post(`/videos/${videoId}/comments`, { content })
    return res.data
  },

  async deleteComment(videoId, commentId) {
    const res = await apiClient.delete(`/videos/${videoId}/comments/${commentId}`)
    return res.data
  },
}
