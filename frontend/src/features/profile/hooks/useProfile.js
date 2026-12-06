import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { authApi } from '@/features/auth/api/authApi'
import { profileApi } from '@/features/profile/api/profileApi'
import { useAuth } from '@/hooks/useAuth'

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

export function useUpdateSocialProfileMutation(userId) {
  const queryClient = useQueryClient()
  const { updateCurrentUser } = useAuth()

  return useMutation({
    mutationFn: async (payload) => {
      const res = await authApi.updateProfile(payload)
      return res.data
    },
    onSuccess: (updatedUser) => {
      if (updatedUser) {
        updateCurrentUser(updatedUser)
        queryClient.setQueryData(profileKeys.detail(userId), (prev) =>
          prev
            ? {
                ...prev,
                fullName: updatedUser.fullName,
                username: updatedUser.username,
                avatarUrl: updatedUser.avatarUrl,
                bio: updatedUser.bio ?? null,
              }
            : prev,
        )
      }
      queryClient.invalidateQueries({ queryKey: profileKeys.detail(userId) })
    },
  })
}
