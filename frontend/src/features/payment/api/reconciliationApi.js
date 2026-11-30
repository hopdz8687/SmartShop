import { apiClient } from '@/services/apiClient'

export const reconciliationApi = {
  async getTransactions({ status, orderId, keyword, page = 0, size = 10 } = {}) {
    const params = { page, size }
    if (status) params.status = status
    if (orderId) params.orderId = orderId
    if (keyword) params.keyword = keyword

    const response = await apiClient.get('/admin/payments/reconciliation', { params })
    return response.data?.data
  },

  async getTransactionDetail(id) {
    const response = await apiClient.get(`/admin/payments/transactions/${id}`)
    return response.data?.data
  },

  async reconcileTransaction(id, payload) {
    const response = await apiClient.put(`/admin/payments/transactions/${id}/reconcile`, payload)
    return response.data?.data
  },
}
