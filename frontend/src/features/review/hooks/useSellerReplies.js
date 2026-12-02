import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { catalogApi } from '@/features/catalog/api/catalogApi'
import { sellerReviewApi } from '@/features/review/api/sellerReviewApi'
import { publicReviewKeys } from '@/features/review/hooks/usePublicReviews'
import { storeApi } from '@/features/store/api/storeApi'

export const sellerReviewKeys = {
  myStore: ['seller', 'store', 'me'],
  products: (page, size) => ['seller', 'products', 'review-picker', { page, size }],
}

export function useSellerMyStore(enabled = true) {
  return useQuery({
    queryKey: sellerReviewKeys.myStore,
    queryFn: async () => {
      const res = await storeApi.getMyStore()
      return res.data
    },
    enabled,
    staleTime: 60_000,
    retry: 1,
  })
}

export function useSellerProductsForReview({ page = 0, size = 8, enabled = true } = {}) {
  return useQuery({
    queryKey: sellerReviewKeys.products(page, size),
    queryFn: async () => {
      const res = await catalogApi.getSellerProducts({ page, size })
      return res.data
    },
    enabled,
    placeholderData: keepPreviousData,
    staleTime: 30_000,
    retry: 1,
  })
}

function invalidateReviewQueries(queryClient, targetType, targetId) {
  if (targetType && targetId) {
    queryClient.invalidateQueries({
      queryKey: ['public-reviews', targetType, String(targetId)],
    })
  } else {
    queryClient.invalidateQueries({ queryKey: publicReviewKeys.all })
  }
}

export function useUpsertSellerReplyMutation({ targetType, targetId } = {}) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ reviewType, reviewId, payload }) =>
      sellerReviewApi.upsertReply(reviewType, reviewId, payload),
    onSuccess: () => {
      invalidateReviewQueries(queryClient, targetType, targetId)
    },
  })
}

export function useDeleteSellerReplyMutation({ targetType, targetId } = {}) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ reviewType, reviewId }) =>
      sellerReviewApi.deleteReply(reviewType, reviewId),
    onSuccess: () => {
      invalidateReviewQueries(queryClient, targetType, targetId)
    },
  })
}
