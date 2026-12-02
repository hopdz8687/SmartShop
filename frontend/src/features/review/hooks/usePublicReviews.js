import { useQuery } from '@tanstack/react-query'
import { publicReviewApi } from '@/features/review/api/publicReviewApi'

export const publicReviewKeys = {
  all: ['public-reviews'],
  summary: (targetType, targetId) => ['public-reviews', targetType, String(targetId), 'summary'],
  list: (targetType, targetId, filters) => [
    'public-reviews',
    targetType,
    String(targetId),
    'list',
    filters,
  ],
}

export function usePublicReviewSummary({ targetType, targetId }) {
  return useQuery({
    queryKey: publicReviewKeys.summary(targetType, targetId),
    queryFn: async () => {
      const res =
        targetType === 'PRODUCT'
          ? await publicReviewApi.getProductReviewSummary(targetId)
          : await publicReviewApi.getStoreReviewSummary(targetId)
      return res.data
    },
    enabled: Boolean(targetId),
    staleTime: 30_000,
    retry: 1,
  })
}

export function usePublicReviewList({ targetType, targetId, filters }) {
  return useQuery({
    queryKey: publicReviewKeys.list(targetType, targetId, filters),
    queryFn: async () => {
      const res =
        targetType === 'PRODUCT'
          ? await publicReviewApi.getProductReviews(targetId, filters)
          : await publicReviewApi.getStoreReviews(targetId, filters)
      return res.data
    },
    enabled: Boolean(targetId),
    placeholderData: (previousData, previousQuery) =>
      previousQuery?.queryKey?.[2] === String(targetId) ? previousData : undefined,
    staleTime: 30_000,
    retry: 1,
  })
}
