import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { adminReviewApi } from '@/features/review/api/adminReviewApi'
import { publicReviewKeys } from '@/features/review/hooks/usePublicReviews'

export const adminReviewKeys = {
  all: ['admin', 'reviews', 'reports'],
  reports: ({ status = '', page = 0, size = 10 } = {}) => [
    'admin',
    'reviews',
    'reports',
    { status, page, size },
  ],
}

export function useAdminReviewReports({ status = '', page = 0, size = 10 } = {}) {
  return useQuery({
    queryKey: adminReviewKeys.reports({ status, page, size }),
    queryFn: async () => {
      const res = await adminReviewApi.getReports({ status, page, size })
      return res.data
    },
    placeholderData: keepPreviousData,
    retry: 1,
  })
}

export function useHandleReviewReportMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ reportId, payload }) => adminReviewApi.handleReport(reportId, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: adminReviewKeys.all })
      queryClient.invalidateQueries({ queryKey: publicReviewKeys.all })
    },
  })
}

export function useModerateReviewMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ reviewType, reviewId, payload }) =>
      adminReviewApi.moderateReview(reviewType, reviewId, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: adminReviewKeys.all })
      queryClient.invalidateQueries({ queryKey: publicReviewKeys.all })
    },
  })
}
