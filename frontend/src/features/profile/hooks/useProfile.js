import { useQuery } from '@tanstack/react-query'
import { profileApi } from '@/features/profile/api/profileApi'

export const profileKeys = {
  all: ['profile'],
  detail: (userId) => ['profile', 'detail', String(userId)],
}

export function usePublicProfileQuery(userId) {
  const numericId = Number(userId)
  const isValidId = Number.isInteger(numericId) && numericId > 0

  return useQuery({
    queryKey: profileKeys.detail(userId),
    queryFn: async () => {
      const res = await profileApi.getPublicProfile(numericId)
      return res.data
    },
    enabled: isValidId,
    retry: false,
  })
}
