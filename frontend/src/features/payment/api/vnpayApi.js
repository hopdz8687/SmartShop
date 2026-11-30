import { apiClient } from '@/services/apiClient'

export const vnpayApi = {
  async createPayment(orderId) {
    const response = await apiClient.post('/payments/vnpay/create', { orderId })
    return response.data?.data
  },

  async retryPayment(orderId) {
    const response = await apiClient.post('/payments/vnpay/retry', { orderId })
    return response.data?.data
  },

  async verifyReturn(params) {
    const response = await apiClient.get('/payments/vnpay/return-verify', { params })
    return response.data?.data
  },
}
