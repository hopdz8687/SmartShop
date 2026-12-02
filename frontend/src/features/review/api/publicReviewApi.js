import { apiClient } from '@/services/apiClient'

function cleanParams(params = {}) {
  const cleaned = {}
  if (params.rating !== null && params.rating !== undefined && params.rating !== '') {
    cleaned.rating = params.rating
  }
  if (params.mediaFilter) {
    cleaned.mediaFilter = params.mediaFilter
  }
  if (typeof params.hasComment === 'boolean') {
    cleaned.hasComment = params.hasComment
  }
  if (params.sort) {
    cleaned.sort = params.sort
  }
  if (typeof params.page === 'number') {
    cleaned.page = params.page
  }
  if (typeof params.size === 'number') {
    cleaned.size = params.size
  }
  return cleaned
}

export const publicReviewApi = {
  async getProductReviews(productId, params = {}) {
    const response = await apiClient.get(`/products/${productId}/reviews`, {
      params: cleanParams(params),
    })
    return response.data
  },

  async getProductReviewSummary(productId) {
    const response = await apiClient.get(`/products/${productId}/reviews/summary`)
    return response.data
  },

  async getStoreReviews(storeId, params = {}) {
    const response = await apiClient.get(`/stores/${storeId}/reviews`, {
      params: cleanParams(params),
    })
    return response.data
  },

  async getStoreReviewSummary(storeId) {
    const response = await apiClient.get(`/stores/${storeId}/reviews/summary`)
    return response.data
  },
}
