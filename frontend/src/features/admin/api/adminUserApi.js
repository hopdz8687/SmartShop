import { apiClient } from '@/services/apiClient'

export const adminUserApi = {
  async listUsers({
    keyword,
    role,
    status,
    includeDeleted = false,
    deletedOnly = false,
    page = 0,
    size = 10,
  } = {}) {
    const params = { page, size, includeDeleted, deletedOnly }
    if (keyword) params.keyword = keyword
    if (role) params.role = role
    if (status) params.status = status
    const { data } = await apiClient.get('/admin/users', { params })
    return data
  },

  async getUserDetail(userId) {
    const { data } = await apiClient.get(`/admin/users/${userId}`)
    return data
  },

  async updateUser(userId, payload) {
    const { data } = await apiClient.patch(`/admin/users/${userId}`, payload)
    return data
  },

  async resetPassword(userId, payload) {
    const { data } = await apiClient.patch(`/admin/users/${userId}/password`, payload)
    return data
  },

  async lockUser(userId) {
    const { data } = await apiClient.patch(`/admin/users/${userId}/lock`)
    return data
  },

  async unlockUser(userId) {
    const { data } = await apiClient.patch(`/admin/users/${userId}/unlock`)
    return data
  },

  async softDeleteUser(userId) {
    const { data } = await apiClient.delete(`/admin/users/${userId}`)
    return data
  },
}
