import { apiClient } from '@/services/apiClient'

export const socialApi = {
  async getFeed({ page = 0, size = 10, sort = 'RANKED', authorUserId } = {}) {
    const params = { page, size, sort }
    if (authorUserId !== null && authorUserId !== undefined && authorUserId !== '') {
      params.authorUserId = authorUserId
    }
    const res = await apiClient.get('/social/feed', { params })
    return res.data
  },

  async getPostDetail(postId) {
    const res = await apiClient.get(`/social/posts/${postId}`)
    return res.data
  },

  async getMyPosts({ page = 0, size = 10 } = {}) {
    const res = await apiClient.get('/social/posts/me', {
      params: { page, size },
    })
    return res.data
  },

  async createPost({ content, mediaIds, productIds } = {}) {
    const payload = {}
    if (content !== undefined) payload.content = content
    if (mediaIds !== undefined) payload.mediaIds = mediaIds
    if (productIds !== undefined) payload.productIds = productIds
    const res = await apiClient.post('/social/posts', payload)
    return res.data
  },

  async updatePost(postId, { content, mediaIds, productIds } = {}) {
    const payload = {}
    if (content !== undefined) payload.content = content
    if (mediaIds !== undefined) payload.mediaIds = mediaIds
    if (productIds !== undefined) payload.productIds = productIds
    const res = await apiClient.put(`/social/posts/${postId}`, payload)
    return res.data
  },

  async deletePost(postId) {
    const res = await apiClient.delete(`/social/posts/${postId}`)
    return res.data
  },

  async putReaction(postId, reactionType) {
    const res = await apiClient.put(`/social/posts/${postId}/reaction`, {
      reactionType,
    })
    return res.data
  },

  async deleteReaction(postId) {
    const res = await apiClient.delete(`/social/posts/${postId}/reaction`)
    return res.data
  },

  async getRootComments(postId, { page = 0, size = 10, replyLimit = 2 } = {}) {
    const res = await apiClient.get(`/social/posts/${postId}/comments`, {
      params: { page, size, replyLimit },
    })
    return res.data
  },

  async getCommentReplies(commentId, { page = 0, size = 10 } = {}) {
    const res = await apiClient.get(`/social/comments/${commentId}/replies`, {
      params: { page, size },
    })
    return res.data
  },

  async createComment(postId, { content, parentCommentId, mediaIds } = {}) {
    const payload = { content }
    if (parentCommentId !== null && parentCommentId !== undefined) {
      payload.parentCommentId = parentCommentId
    }
    if (Array.isArray(mediaIds) && mediaIds.length > 0) {
      payload.mediaIds = mediaIds
    }
    const res = await apiClient.post(`/social/posts/${postId}/comments`, payload)
    return res.data
  },

  async updateComment(commentId, { content }) {
    const res = await apiClient.put(`/social/comments/${commentId}`, { content })
    return res.data
  },

  async deleteComment(commentId) {
    const res = await apiClient.delete(`/social/comments/${commentId}`)
    return res.data
  },

  async putCommentReaction(commentId, reactionType) {
    const res = await apiClient.put(`/social/comments/${commentId}/reaction`, {
      reactionType,
    })
    return res.data
  },

  async deleteCommentReaction(commentId) {
    const res = await apiClient.delete(`/social/comments/${commentId}/reaction`)
    return res.data
  },

  async sharePost(postId, { channel = 'INTERNAL_LINK' } = {}) {
    const res = await apiClient.post(`/social/posts/${postId}/shares`, { channel })
    return res.data
  },

  async createReport({ targetType, targetId, reasonCode, reasonDetail }) {
    const payload = { targetType, targetId, reasonCode }
    if (reasonDetail !== undefined) {
      payload.reasonDetail = reasonDetail
    }
    const res = await apiClient.post('/social/reports', payload)
    return res.data
  },
}
