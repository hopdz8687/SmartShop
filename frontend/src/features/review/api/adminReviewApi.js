import { apiClient } from '@/services/apiClient'

export const adminReviewApi = {
  async getReports({ status = '', page = 0, size = 10 } = {}) {
    const params = { page, size }
    if (status) {
      params.status = status
    }
    const response = await apiClient.get('/admin/reviews/reports', { params })
    return response.data
  },

  async handleReport(reportId, payload) {
    const response = await apiClient.put(`/admin/reviews/reports/${reportId}`, payload)
    return response.data
  },

  async moderateReview(reviewType, reviewId, payload) {
    const response = await apiClient.put(
      `/admin/reviews/${reviewType}/${reviewId}/moderation`,
      payload,
    )
    return response.data
  },
}
