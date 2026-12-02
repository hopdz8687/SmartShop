import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { customerReviewApi } from '@/features/review/api/customerReviewApi'
import { publicReviewKeys } from '@/features/review/hooks/usePublicReviews'

export const customerReviewKeys = {
  orderStatus: (orderId) => ['orders', 'review-status', String(orderId)],
}

export function useOrderReviewStatus(orderId, enabled = true) {
  return useQuery({
    queryKey: customerReviewKeys.orderStatus(orderId),
    queryFn: async () => {
      const res = await customerReviewApi.getOrderReviewStatus(orderId)
      return res.data
    },
    enabled: Boolean(orderId) && enabled,
    retry: 1,
  })
}

function invalidateAfterReviewMutation(queryClient, { orderId, targetType, targetId }) {
  if (orderId) {
    queryClient.invalidateQueries({ queryKey: customerReviewKeys.orderStatus(orderId) })
    queryClient.invalidateQueries({ queryKey: ['orders', 'detail', String(orderId)] })
  }
  if (targetType && targetId) {
    queryClient.invalidateQueries({
      queryKey: ['public-reviews', targetType, String(targetId)],
    })
  } else {
    queryClient.invalidateQueries({ queryKey: publicReviewKeys.all })
  }
}

export function useCreateProductReviewMutation({ orderId, productId } = {}) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload) => customerReviewApi.createProductReview(payload),
    onSuccess: () => {
      invalidateAfterReviewMutation(queryClient, {
        orderId,
        targetType: 'PRODUCT',
        targetId: productId,
      })
    },
  })
}

export function useUpdateProductReviewMutation({ orderId, productId } = {}) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ reviewId, payload }) =>
      customerReviewApi.updateProductReview(reviewId, payload),
    onSuccess: () => {
      invalidateAfterReviewMutation(queryClient, {
        orderId,
        targetType: 'PRODUCT',
        targetId: productId,
      })
    },
  })
}

export function useDeleteProductReviewMutation({ orderId, productId } = {}) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (reviewId) => customerReviewApi.deleteProductReview(reviewId),
    onSuccess: () => {
      invalidateAfterReviewMutation(queryClient, {
        orderId,
        targetType: 'PRODUCT',
        targetId: productId,
      })
    },
  })
}

export function useCreateStoreReviewMutation({ orderId, storeId } = {}) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload) => customerReviewApi.createStoreReview(payload),
    onSuccess: () => {
      invalidateAfterReviewMutation(queryClient, {
        orderId,
        targetType: 'STORE',
        targetId: storeId,
      })
    },
  })
}

export function useUpdateStoreReviewMutation({ orderId, storeId } = {}) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ reviewId, payload }) =>
      customerReviewApi.updateStoreReview(reviewId, payload),
    onSuccess: () => {
      invalidateAfterReviewMutation(queryClient, {
        orderId,
        targetType: 'STORE',
        targetId: storeId,
      })
    },
  })
}

export function useDeleteStoreReviewMutation({ orderId, storeId } = {}) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (reviewId) => customerReviewApi.deleteStoreReview(reviewId),
    onSuccess: () => {
      invalidateAfterReviewMutation(queryClient, {
        orderId,
        targetType: 'STORE',
        targetId: storeId,
      })
    },
  })
}

export function useReportReviewMutation() {
  return useMutation({
    mutationFn: ({ reviewType, reviewId, payload }) =>
      customerReviewApi.reportReview(reviewType, reviewId, payload),
  })
}
