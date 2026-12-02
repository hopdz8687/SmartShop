import { publicReviewApi } from '@/features/review/api/publicReviewApi'
import { apiClient } from '@/services/apiClient'

export const customerReviewApi = {
  async getOrderReviewStatus(orderId) {
    const response = await apiClient.get(`/orders/${orderId}/review-status`)
    return response.data
  },

  async createProductReview(payload) {
    const response = await apiClient.post('/reviews/products', payload)
    return response.data
  },

  async updateProductReview(reviewId, payload) {
    const response = await apiClient.put(`/reviews/products/${reviewId}`, payload)
    return response.data
  },

  async deleteProductReview(reviewId) {
    const response = await apiClient.delete(`/reviews/products/${reviewId}`)
    return response.data
  },

  async createStoreReview(payload) {
    const response = await apiClient.post('/reviews/stores', payload)
    return response.data
  },

  async updateStoreReview(reviewId, payload) {
    const response = await apiClient.put(`/reviews/stores/${reviewId}`, payload)
    return response.data
  },

  async deleteStoreReview(reviewId) {
    const response = await apiClient.delete(`/reviews/stores/${reviewId}`)
    return response.data
  },

  async reportReview(reviewType, reviewId, payload) {
    const response = await apiClient.post(`/reviews/${reviewType}/${reviewId}/reports`, payload)
    return response.data
  },

  async findExistingReviewForEdit({ targetType, targetId, reviewId }) {
    if (!targetId || !reviewId) return null
    let page = 0
    const size = 50
    while (true) {
      const res =
        targetType === 'PRODUCT'
          ? await publicReviewApi.getProductReviews(targetId, { page, size, sort: 'newest' })
          : await publicReviewApi.getStoreReviews(targetId, { page, size, sort: 'newest' })
      const pageData = res?.data
      const list = pageData?.content || []
      const match = list.find((item) => item.id === reviewId)
      if (match) return match
      if (!pageData || pageData.last || page + 1 >= (pageData.totalPages ?? 0)) {
        return null
      }
      page += 1
    }
  },
}
