import { apiClient } from '@/services/apiClient'

export function unwrapApiResponse(res) {
  const envelope = res?.data
  if (
    envelope &&
    typeof envelope === 'object' &&
    'data' in envelope &&
    ('success' in envelope || 'message' in envelope)
  ) {
    return envelope.data
  }
  return envelope
}

export const adminProductApi = {
  async getProducts({
    status,
    storeId,
    categoryId,
    keyword,
    includeDeleted,
    deletedOnly,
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
    if (deletedOnly === true) {
      params.deletedOnly = true
    } else {
      if (status) {
        params.status = status
      }
      if (includeDeleted === true) {
        params.includeDeleted = true
      }
    }
    if (storeId !== null && storeId !== undefined && String(storeId).trim() !== '') {
      params.storeId = Number(storeId)
    }
    if (categoryId !== null && categoryId !== undefined && String(categoryId).trim() !== '') {
      params.categoryId = Number(categoryId)
    }
    if (keyword && String(keyword).trim()) {
      params.keyword = String(keyword).trim()
    }
    if (pinnedOnly === true || pinnedOnly === 'true') {
      params.pinnedOnly = true
    } else if (pinnedOnly === false || pinnedOnly === 'false') {
      params.pinnedOnly = false
    }

    const res = await apiClient.get('/admin/products', { params })
    return unwrapApiResponse(res)
  },

  async getProductDetail(productId) {
    const res = await apiClient.get(`/admin/products/${productId}`)
    return unwrapApiResponse(res)
  },

  async updateProductStatus(productId, { status, reason } = {}) {
    const payload = { status }
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.put(`/admin/products/${productId}/status`, payload)
    return unwrapApiResponse(res)
  },

  async deleteProduct(productId, { reason } = {}) {
    const payload = {}
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.delete(`/admin/products/${productId}`, {
      data: payload,
    })
    return unwrapApiResponse(res)
  },

  async updateProductPriority(
    productId,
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
    const res = await apiClient.put(`/admin/products/${productId}/priority`, payload)
    return unwrapApiResponse(res)
  },

  async resetProductPriority(productId, { reason } = {}) {
    const payload = {}
    if (reason !== undefined && reason !== null && String(reason).trim() !== '') {
      payload.reason = String(reason).trim()
    }
    const res = await apiClient.post(`/admin/products/${productId}/priority/reset`, payload)
    return unwrapApiResponse(res)
  },

  async getModerationLogs({ productId, actorUserId, action, page = 0, size = 20 } = {}) {
    const params = {
      page,
      size: Math.min(50, Math.max(1, Number(size) || 20)),
    }
    if (productId !== null && productId !== undefined && String(productId).trim() !== '') {
      params.productId = Number(productId)
    }
    if (actorUserId !== null && actorUserId !== undefined && String(actorUserId).trim() !== '') {
      params.actorUserId = Number(actorUserId)
    }
    if (action) {
      params.action = action
    }
    const res = await apiClient.get('/admin/products/moderation-logs', { params })
    return unwrapApiResponse(res)
  },

  async getCategoriesForFilter() {
    const res = await apiClient.get('/admin/categories')
    return unwrapApiResponse(res)
  },
}
