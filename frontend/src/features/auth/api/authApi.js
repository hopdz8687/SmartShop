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

  async getGoogleAuthUrl() {
    const { data } = await apiClient.get('/auth/google/url')
    return data
  },

  async googleCallback(payload) {
    const { data } = await apiClient.post('/auth/google/callback', payload)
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

  async requestEmailVerification() {
    const { data } = await apiClient.post('/account/email-verification/request')
    return data
  },

  async confirmEmailVerification(token) {
    const { data } = await apiClient.post('/account/email-verification/confirm', { token })
    return data
  },

  async getEmailChangeStatus() {
    const { data } = await apiClient.get('/account/email-change/status')
    return data
  },

  async requestEmailChange(payload) {
    const { data } = await apiClient.post('/account/email-change/request', payload)
    return data
  },

  async confirmEmailChange(token) {
    const { data } = await apiClient.post('/account/email-change/confirm', { token })
    return data
  },

  async cancelEmailChangeRequest() {
    const { data } = await apiClient.delete('/account/email-change/request')
    return data
  },
}
