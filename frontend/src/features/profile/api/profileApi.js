import { apiClient } from '@/services/apiClient'

export const profileApi = {
  async getPublicProfile(userId) {
    const res = await apiClient.get(`/users/${userId}/profile`)
    return res.data
  },

  async followUser(userId) {
    const res = await apiClient.post(`/users/${userId}/follow`)
    return res.data
  },

  async unfollowUser(userId) {
    const res = await apiClient.delete(`/users/${userId}/follow`)
    return res.data
  },
}
