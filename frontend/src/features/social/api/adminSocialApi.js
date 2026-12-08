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

  async deletePost(postId, { reason } = {}) {
    const payload = {}
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.delete(`/admin/social/posts/${postId}`, {
      data: payload,
    })
    return res.data
  },

  async deleteComment(commentId, { reason } = {}) {
    const payload = {}
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.delete(`/admin/social/comments/${commentId}`, {
      data: payload,
    })
    return res.data
  },

  async updatePostPin(postId, { pinned, priorityUntil, clearPriorityUntil, reason } = {}) {
    const payload = { pinned: Boolean(pinned) }
    if (priorityUntil !== undefined && priorityUntil !== null && priorityUntil !== '') {
      payload.priorityUntil = priorityUntil
    }
    if (clearPriorityUntil !== undefined) {
      payload.clearPriorityUntil = Boolean(clearPriorityUntil)
    }
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.put(`/admin/social/posts/${postId}/pin`, payload)
    return res.data
  },

  async updatePostPriority(
    postId,
    { pinned, priorityLevel, priorityUntil, clearPriorityUntil, reason } = {},
  ) {
    const payload = {}
    if (pinned !== undefined && pinned !== null) {
      payload.pinned = Boolean(pinned)
    }
    if (priorityLevel !== undefined && priorityLevel !== null && priorityLevel !== '') {
      payload.priorityLevel = Number(priorityLevel)
    }
    if (priorityUntil !== undefined && priorityUntil !== null && priorityUntil !== '') {
      payload.priorityUntil = priorityUntil
    }
    if (clearPriorityUntil !== undefined) {
      payload.clearPriorityUntil = Boolean(clearPriorityUntil)
    }
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.put(`/admin/social/posts/${postId}/priority`, payload)
    return res.data
  },

  async resetPostPriority(postId, { reason } = {}) {
    const payload = {}
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.post(`/admin/social/posts/${postId}/priority/reset`, payload)
    return res.data
  },
}
