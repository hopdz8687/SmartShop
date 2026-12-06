import { apiClient } from '@/services/apiClient'

export const profileApi = {
  async getPublicProfile(userId) {
    const res = await apiClient.get(`/users/${userId}/profile`)
    return res.data
  },
}
