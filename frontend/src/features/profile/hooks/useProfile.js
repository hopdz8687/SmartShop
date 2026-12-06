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

export function useFollowUserMutation(userId) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async () => {
      const res = await profileApi.followUser(Number(userId))
      return res.data
    },
    onSuccess: (statusData) => {
      if (statusData) {
        queryClient.setQueryData(profileKeys.detail(userId), (prev) =>
          prev
            ? {
                ...prev,
                followingByMe: Boolean(statusData.followingByMe),
                followerCount: Number(statusData.followerCount ?? prev.followerCount ?? 0),
              }
            : prev,
        )
      }
      queryClient.invalidateQueries({ queryKey: profileKeys.detail(userId) })
    },
  })
}

export function useUnfollowUserMutation(userId) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async () => {
      const res = await profileApi.unfollowUser(Number(userId))
      return res.data
    },
    onSuccess: (statusData) => {
      if (statusData) {
        queryClient.setQueryData(profileKeys.detail(userId), (prev) =>
          prev
            ? {
                ...prev,
                followingByMe: Boolean(statusData.followingByMe),
                followerCount: Number(statusData.followerCount ?? prev.followerCount ?? 0),
              }
            : prev,
        )
      }
      queryClient.invalidateQueries({ queryKey: profileKeys.detail(userId) })
    },
  })
}
