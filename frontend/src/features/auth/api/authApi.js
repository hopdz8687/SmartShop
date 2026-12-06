import { apiClient } from '@/services/apiClient'

export const authApi = {
  async register(payload) {
    const { data } = await apiClient.post('/auth/register', payload)
    return data
  },

  async login(payload) {
    const { data } = await apiClient.post('/auth/login', payload)
    return data
  },

  async logout() {
    const { data } = await apiClient.post('/auth/logout')
    return data
  },

  async getCurrentUser() {
    const { data } = await apiClient.get('/users/me')
    return data
  },

  async updateProfile(payload) {
    const { data } = await apiClient.put('/users/me', payload)
    return data
  },

  async updateAvatar(mediaId) {
    const { data } = await apiClient.put('/users/me/avatar', { mediaId })
    return data
  },

  async changePassword(payload) {
    const { data } = await apiClient.put('/users/me/password', payload)
    return data
  },

  async forgotPassword(payload) {
    const { data } = await apiClient.post('/auth/forgot-password', payload)
    return data
  },

  async verifyResetToken(token) {
    const { data } = await apiClient.get('/auth/reset-password/verify', {
      params: { token },
    })
    return data
  },

  async resetPassword(payload) {
    const { data } = await apiClient.post('/auth/reset-password', payload)
    return data
  },
}
