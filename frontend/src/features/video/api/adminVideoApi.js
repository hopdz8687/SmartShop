import { apiClient } from '@/services/apiClient'

export const adminVideoApi = {
  async getVideos({
    keyword,
    userId,
    productId,
    pinnedOnly,
    page = 0,
    size = 20,
    sort = 'newest',
  } = {}) {
    const params = {
      page,
      size: Math.min(50, Math.max(1, Number(size) || 20)),
      sort: sort || 'newest',
    }
    if (keyword && String(keyword).trim()) {
      params.keyword = String(keyword).trim()
    }
    if (userId !== null && userId !== undefined && String(userId).trim() !== '') {
      params.userId = Number(userId)
    }
    if (productId !== null && productId !== undefined && String(productId).trim() !== '') {
      params.productId = Number(productId)
    }
    if (pinnedOnly === true || pinnedOnly === 'true') {
      params.pinnedOnly = true
    } else if (pinnedOnly === false || pinnedOnly === 'false') {
      params.pinnedOnly = false
    }

    const res = await apiClient.get('/admin/videos', { params })
    return res.data
  },

  async getVideoDetail(videoId) {
    const res = await apiClient.get(`/admin/videos/${videoId}`)
    return res.data
  },

  async getVideoComments(videoId, { page = 0, size = 20 } = {}) {
    const params = {
      page,
      size: Math.min(50, Math.max(1, Number(size) || 20)),
    }
    const res = await apiClient.get(`/admin/videos/${videoId}/comments`, { params })
    return res.data
  },

  async getCommentReplies(videoId, commentId, { page = 0, size = 20 } = {}) {
    const params = {
      page,
      size: Math.min(50, Math.max(1, Number(size) || 20)),
    }
    const res = await apiClient.get(`/videos/${videoId}/comments/${commentId}/replies`, { params })
    return res.data
  },

  async getModerationLogs({
    targetType,
    targetId,
    actorUserId,
    action,
    page = 0,
    size = 20,
  } = {}) {
    const params = {
      page,
      size: Math.min(50, Math.max(1, Number(size) || 20)),
    }
    if (targetType) {
      params.targetType = targetType
    }
    if (targetId !== null && targetId !== undefined && String(targetId).trim() !== '') {
      params.targetId = Number(targetId)
    }
    if (actorUserId !== null && actorUserId !== undefined && String(actorUserId).trim() !== '') {
      params.actorUserId = Number(actorUserId)
    }
    if (action) {
      params.action = action
    }

    const res = await apiClient.get('/admin/videos/moderation-logs', { params })
    return res.data
  },

  async deleteVideo(videoId, { reason } = {}) {
    const payload = {}
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.delete(`/admin/videos/${videoId}`, {
      data: payload,
    })
    return res.data
  },

  async deleteComment(videoId, commentId, { reason } = {}) {
    const payload = {}
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.delete(`/admin/videos/${videoId}/comments/${commentId}`, {
      data: payload,
    })
    return res.data
  },

  async updateVideoPriority(
    videoId,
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
    const res = await apiClient.put(`/admin/videos/${videoId}/priority`, payload)
    return res.data
  },

  async resetVideoPriority(videoId, { reason } = {}) {
    const payload = {}
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.post(`/admin/videos/${videoId}/priority/reset`, payload)
    return res.data
  },
}
