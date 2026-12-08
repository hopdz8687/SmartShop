import { apiClient } from '@/services/apiClient'

export const adminSocialApi = {
  async getReports({ status, page = 0, size = 20 } = {}) {
    const params = { page, size }
    if (status) {
      params.status = status
    }
    const res = await apiClient.get('/admin/social/reports', { params })
    return res.data
  },

  async handleReport(reportId, { action, note } = {}) {
    const payload = { action }
    if (note !== undefined) {
      payload.note = note
    }
    const res = await apiClient.post(`/admin/social/reports/${reportId}/handle`, payload)
    return res.data
  },

  async moderatePost(postId, { action, reason } = {}) {
    const payload = { action }
    if (reason !== undefined) {
      payload.reason = reason
    }
    const res = await apiClient.post(`/admin/social/posts/${postId}/moderate`, payload)
    return res.data
  },

  async moderateComment(commentId, { action, reason } = {}) {
    const payload = { action }
    if (reason !== undefined) {
      payload.reason = reason
    }
    const res = await apiClient.post(`/admin/social/comments/${commentId}/moderate`, payload)
    return res.data
  },

  async getModerationLogs({ targetType, targetId, actorUserId, page = 0, size = 20 } = {}) {
    const params = { page, size }
    if (targetType) params.targetType = targetType
    if (targetId !== null && targetId !== undefined && targetId !== '') {
      params.targetId = targetId
    }
    if (actorUserId !== null && actorUserId !== undefined && actorUserId !== '') {
      params.actorUserId = actorUserId
    }
    const res = await apiClient.get('/admin/social/moderation-logs', { params })
    return res.data
  },

  async getPosts({
    keyword,
    status,
    authorUserId,
    hasMedia,
    page = 0,
    size = 20,
    sort = 'newest',
  } = {}) {
    const params = { page, size }
    const normalizedKeyword = typeof keyword === 'string' ? keyword.trim() : ''
    if (normalizedKeyword) params.keyword = normalizedKeyword
    if (status) params.status = status
    if (authorUserId !== null && authorUserId !== undefined && authorUserId !== '') {
      params.authorUserId = authorUserId
    }
    if (hasMedia === true || hasMedia === false || hasMedia === 'true' || hasMedia === 'false') {
      params.hasMedia = hasMedia === true || hasMedia === 'true'
    }
    if (sort) params.sort = sort
    const res = await apiClient.get('/admin/social/posts', { params })
    return res.data
  },

  async getPostDetail(postId) {
    const res = await apiClient.get(`/admin/social/posts/${postId}`)
    return res.data
  },

  async getPostComments(postId, { page = 0, size = 20 } = {}) {
    const res = await apiClient.get(`/admin/social/posts/${postId}/comments`, {
      params: { page, size },
    })
    return res.data
  },
}
