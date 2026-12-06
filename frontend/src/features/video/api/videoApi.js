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

  async getUserVideos(userId, { page = 0, size = 12 } = {}) {
    const res = await apiClient.get(`/users/${userId}/videos`, {
      params: { page, size },
    })
    return res.data
  },

  async deleteVideo(videoId) {
    const res = await apiClient.delete(`/videos/${videoId}`)
    return res.data
  },

  async publishVideo({ mediaId, caption, productId }) {
    const payload = { mediaId }
    if (caption && caption.trim()) {
      payload.caption = caption.trim()
    }
    if (productId !== null && productId !== undefined) {
      payload.productId = productId
    }
    const res = await apiClient.post('/videos', payload)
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

  async getComments(videoId, { page = 0, size = 20, replyLimit = 2 } = {}) {
    const res = await apiClient.get(`/videos/${videoId}/comments`, {
      params: { page, size, replyLimit },
    })
    return res.data
  },

  async getCommentReplies(videoId, commentId, { page = 0, size = 10 } = {}) {
    const res = await apiClient.get(`/videos/${videoId}/comments/${commentId}/replies`, {
      params: { page, size },
    })
    return res.data
  },

  async createComment(videoId, payloadOrContent) {
    const payload =
      typeof payloadOrContent === 'string'
        ? { content: payloadOrContent }
        : {
            content: payloadOrContent?.content ?? '',
            ...(payloadOrContent?.parentCommentId != null
              ? { parentCommentId: payloadOrContent.parentCommentId }
              : {}),
            ...(payloadOrContent?.mediaId != null ? { mediaId: payloadOrContent.mediaId } : {}),
          }
    const res = await apiClient.post(`/videos/${videoId}/comments`, payload)
    return res.data
  },

  async deleteComment(videoId, commentId) {
    const res = await apiClient.delete(`/videos/${videoId}/comments/${commentId}`)
    return res.data
  },

  async likeComment(videoId, commentId) {
    const res = await apiClient.post(`/videos/${videoId}/comments/${commentId}/likes`)
    return res.data
  },

  async unlikeComment(videoId, commentId) {
    const res = await apiClient.delete(`/videos/${videoId}/comments/${commentId}/likes`)
    return res.data
  },
}
