import { apiClient } from '@/services/apiClient'

export const returnApi = {
  // ─── Customer ───────────────────────────────────────────────────────────────
  async createReturnRequest(sellerOrderId, payload) {
    const res = await apiClient.post(`/seller-orders/${sellerOrderId}/returns`, payload)
    return res.data
  },

  async getMyReturns({ page = 0, size = 10 } = {}) {
    const res = await apiClient.get('/returns/my', { params: { page, size } })
    return res.data
  },

  async getMyReturnDetail(id) {
    const res = await apiClient.get(`/returns/${id}`)
    return res.data
  },

  async getCustomerReturnEvidenceMedia(id) {
    const res = await apiClient.get(`/returns/${id}/evidence-media`)
    return res.data
  },

  async cancelReturn(id) {
    const res = await apiClient.put(`/returns/${id}/cancel`)
    return res.data
  },

  async disputeReturn(id, payload) {
    const res = await apiClient.put(`/returns/${id}/dispute`, payload)
    return res.data
  },

  // ─── Seller ─────────────────────────────────────────────────────────────────
  async getSellerReturns({ status, page = 0, size = 10 } = {}) {
    const params = { page, size }
    if (status) params.status = status
    const res = await apiClient.get('/seller/returns', { params })
    return res.data
  },

  async getSellerReturnDetail(id) {
    const res = await apiClient.get(`/seller/returns/${id}`)
    return res.data
  },

  async getSellerReturnEvidenceMedia(id) {
    const res = await apiClient.get(`/seller/returns/${id}/evidence-media`)
    return res.data
  },

  async approveReturn(id, payload = {}) {
    const res = await apiClient.put(`/seller/returns/${id}/approve`, payload)
    return res.data
  },

  async rejectReturn(id, payload) {
    const res = await apiClient.put(`/seller/returns/${id}/reject`, payload)
    return res.data
  },

  async shipReturn(id, payload) {
    const res = await apiClient.put(`/seller/returns/${id}/ship-return`, {
      returnProviderId: payload.returnProviderId,
      returnTrackingCode: payload.returnTrackingCode,
      note: payload.note ?? null,
    })
    return res.data
  },

  async receiveReturnBySeller(id, payload) {
    const res = await apiClient.put(`/seller/returns/${id}/receive`, payload)
    return res.data
  },

  // ─── Admin ──────────────────────────────────────────────────────────────────
  async getAdminReturns({ status, keyword, page = 0, size = 10 } = {}) {
    const params = { page, size }
    if (status) params.status = status
    if (keyword && keyword.trim()) params.keyword = keyword.trim()
    const res = await apiClient.get('/admin/returns', { params })
    return res.data
  },

  async getAdminReturnDetail(id) {
    const res = await apiClient.get(`/admin/returns/${id}`)
    return res.data
  },

  async getAdminReturnEvidenceMedia(id) {
    const res = await apiClient.get(`/admin/returns/${id}/evidence-media`)
    return res.data
  },

  async resolveDispute(id, payload) {
    const res = await apiClient.put(`/admin/returns/${id}/resolve-dispute`, payload)
    return res.data
  },

  async receiveReturnByAdmin(id, payload) {
    const res = await apiClient.put(`/admin/returns/${id}/receive`, payload)
    return res.data
  },

  async confirmRefund(id, payload = {}) {
    const res = await apiClient.put(`/admin/returns/${id}/refund`, payload)
    return res.data
  },
}
