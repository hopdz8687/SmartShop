import { apiClient } from '@/services/apiClient'

export const addressApi = {
  async getAddresses() {
    const res = await apiClient.get('/addresses')
    return res.data
  },

  async createAddress(payload) {
    const res = await apiClient.post('/addresses', payload)
    return res.data
  },

  async updateAddress(id, payload) {
    const res = await apiClient.put(`/addresses/${id}`, payload)
    return res.data
  },

  async setDefaultAddress(id) {
    const res = await apiClient.put(`/addresses/${id}/default`)
    return res.data
  },

  async deleteAddress(id) {
    const res = await apiClient.delete(`/addresses/${id}`)
    return res.data
  },
}
