import { apiClient } from '@/services/apiClient'

export const sellerReviewApi = {
  async upsertReply(reviewType, reviewId, payload) {
    const response = await apiClient.put(
      `/seller/reviews/${reviewType}/${reviewId}/reply`,
      payload,
    )
    return response.data
  },

  async deleteReply(reviewType, reviewId) {
    const response = await apiClient.delete(
      `/seller/reviews/${reviewType}/${reviewId}/reply`,
    )
    return response.data
  },
}
