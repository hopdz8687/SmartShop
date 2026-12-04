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
}
