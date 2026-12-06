import { apiClient } from '@/services/apiClient'

export const storeApi = {
  async submitSellerApplication(payload) {
    const response = await apiClient.post('/seller-applications', payload)
    return response.data
  },

  async getMySellerApplications() {
    const response = await apiClient.get('/seller-applications/me')
    return response.data
  },

  async cancelSellerApplication(id) {
    const response = await apiClient.put(`/seller-applications/${id}/cancel`)
    return response.data
  },

  async getAdminSellerApplications({ status, page = 0, size = 10 } = {}) {
    const params = { page, size }
    if (status) {
      params.status = status
    }
    const response = await apiClient.get('/admin/seller-applications', { params })
    return response.data
  },

  async getAdminSellerApplicationById(id) {
    const response = await apiClient.get(`/admin/seller-applications/${id}`)
    return response.data
  },

  async approveSellerApplication(id) {
    const response = await apiClient.put(`/admin/seller-applications/${id}/approve`)
    return response.data
  },

  async rejectSellerApplication(id, payload) {
    const response = await apiClient.put(`/admin/seller-applications/${id}/reject`, payload)
    return response.data
  },

  async getPublicStore(id) {
    const response = await apiClient.get(`/stores/${id}`)
    return response.data
  },

  async getMyStore() {
    const response = await apiClient.get('/seller/stores/me')
    return response.data
  },

  async updateMyStore(payload) {
    const response = await apiClient.put('/seller/stores/me', payload)
    return response.data
  },

  async updateMyStoreLogo(mediaId) {
    const response = await apiClient.put('/seller/stores/me/logo', { mediaId })
    return response.data
  },

  async updateMyStoreCover(mediaId) {
    const response = await apiClient.put('/seller/stores/me/cover', { mediaId })
    return response.data
  },

  async getStoreFollowerCount(storeId) {
    const response = await apiClient.get(`/stores/${storeId}/followers/count`)
    return response.data
  },

  async getStoreFollowStatus(storeId) {
    const response = await apiClient.get(`/stores/${storeId}/follow/status`)
    return response.data
  },

  async followStore(storeId) {
    const response = await apiClient.post(`/stores/${storeId}/follow`)
    return response.data
  },

  async unfollowStore(storeId) {
    const response = await apiClient.delete(`/stores/${storeId}/follow`)
    return response.data
  },
}
