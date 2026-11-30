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
}
