import { apiClient } from '@/services/apiClient'

export const voucherApi = {
  async getAvailableVouchers({ scopeType, storeId, page = 0, size = 50 } = {}) {
    const params = { page, size }
    if (scopeType) {
      params.scopeType = scopeType
    }
    if (storeId != null) {
      params.storeId = storeId
    }
    const res = await apiClient.get('/vouchers', { params })
    return res.data
  },

  async getVoucherByCode(code) {
    const normalized = typeof code === 'string' ? code.trim().toUpperCase() : ''
    const res = await apiClient.get(`/vouchers/${encodeURIComponent(normalized)}`)
    return res.data
  },

  async getSellerVouchers({ status, keyword, page = 0, size = 10 } = {}) {
    const params = { page, size }
    if (status) {
      params.status = status
    }
    if (keyword && keyword.trim()) {
      params.keyword = keyword.trim()
    }
    const res = await apiClient.get('/seller/vouchers', { params })
    return res.data
  },

  async getSellerVoucherById(id) {
    const res = await apiClient.get(`/seller/vouchers/${id}`)
    return res.data
  },

  async createSellerVoucher(payload) {
    const res = await apiClient.post('/seller/vouchers', {
      ...payload,
      scopeType: 'STORE',
    })
    return res.data
  },

  async updateSellerVoucher(id, payload) {
    const res = await apiClient.put(`/seller/vouchers/${id}`, {
      ...payload,
      scopeType: 'STORE',
    })
    return res.data
  },

  async updateSellerVoucherStatus(id, status) {
    const res = await apiClient.patch(`/seller/vouchers/${id}/status`, { status })
    return res.data
  },

  async getAdminVouchers({ scopeType, status, keyword, page = 0, size = 10 } = {}) {
    const params = { page, size }
    if (scopeType) {
      params.scopeType = scopeType
    }
    if (status) {
      params.status = status
    }
    if (keyword && keyword.trim()) {
      params.keyword = keyword.trim()
    }
    const res = await apiClient.get('/admin/vouchers', { params })
    return res.data
  },

  async getAdminVoucherById(id) {
    const res = await apiClient.get(`/admin/vouchers/${id}`)
    return res.data
  },

  async createAdminVoucher(payload) {
    const res = await apiClient.post('/admin/vouchers', payload)
    return res.data
  },

  async updateAdminVoucher(id, payload) {
    const res = await apiClient.put(`/admin/vouchers/${id}`, payload)
    return res.data
  },

  async updateAdminVoucherStatus(id, status) {
    const res = await apiClient.patch(`/admin/vouchers/${id}/status`, { status })
    return res.data
  },
}
