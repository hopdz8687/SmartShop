import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { authApi } from '@/features/auth/api/authApi'
import { profileApi } from '@/features/profile/api/profileApi'
import { useAuth } from '@/hooks/useAuth'

export const profileKeys = {
  all: ['profile'],
  detail: (userId) => ['profile', 'detail', String(userId)],
  followers: (userId, size = 20) => ['profile', 'followers', String(userId), size],
  following: (userId, size = 20) => ['profile', 'following', String(userId), size],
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

function patchFollowStatusInListCaches(queryClient, targetUserId, followingByMe) {
  const patchPages = (old) => {
    if (!old?.pages) return old
    return {
      ...old,
      pages: old.pages.map((page) => ({
        ...page,
        content: (page.content || []).map((item) =>
          String(item.id) === String(targetUserId)
            ? { ...item, followingByMe }
            : item,
        ),
      })),
    }
  }
  queryClient.setQueriesData({ queryKey: ['profile', 'followers'] }, patchPages)
  queryClient.setQueriesData({ queryKey: ['profile', 'following'] }, patchPages)
}

function useFollowListInfiniteQuery(userId, type, { size = 20, enabled = true } = {}) {
  const numericId = Number(userId)
  const isValidId = Number.isInteger(numericId) && numericId > 0
  const isFollowers = type === 'followers'

  return useInfiniteQuery({
    queryKey: isFollowers
      ? profileKeys.followers(userId, size)
      : profileKeys.following(userId, size),
    queryFn: async ({ pageParam }) => {
      const res = isFollowers
        ? await profileApi.getFollowers(numericId, { page: pageParam, size })
        : await profileApi.getFollowing(numericId, { page: pageParam, size })
      return res.data
    },
    initialPageParam: 0,
    getNextPageParam: (lastPage) => {
      if (!lastPage || lastPage.last) return undefined
      return Number(lastPage.number ?? 0) + 1
    },
    enabled: isValidId && enabled,
  })
}

export function useFollowersInfiniteQuery(userId, options = {}) {
  return useFollowListInfiniteQuery(userId, 'followers', options)
}

export function useFollowingInfiniteQuery(userId, options = {}) {
  return useFollowListInfiniteQuery(userId, 'following', options)
}

export function useFollowUserMutation(defaultUserId) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async (overrideUserId) => {
      const targetId = Number(overrideUserId ?? defaultUserId)
      const res = await profileApi.followUser(targetId)
      return res.data
    },
    onSuccess: (statusData, overrideUserId) => {
      const targetId = statusData?.targetUserId ?? overrideUserId ?? defaultUserId
      if (statusData && targetId != null) {
        queryClient.setQueryData(profileKeys.detail(targetId), (prev) =>
          prev
            ? {
                ...prev,
                followingByMe: Boolean(statusData.followingByMe),
                followerCount: Number(statusData.followerCount ?? prev.followerCount ?? 0),
              }
            : prev,
        )
        patchFollowStatusInListCaches(queryClient, targetId, Boolean(statusData.followingByMe))
      }
      queryClient.invalidateQueries({ queryKey: ['profile', 'detail'] })
      queryClient.invalidateQueries({ queryKey: ['profile', 'followers'] })
      queryClient.invalidateQueries({ queryKey: ['profile', 'following'] })
    },
  })
}

export function useUnfollowUserMutation(defaultUserId) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async (overrideUserId) => {
      const targetId = Number(overrideUserId ?? defaultUserId)
      const res = await profileApi.unfollowUser(targetId)
      return res.data
    },
    onSuccess: (statusData, overrideUserId) => {
      const targetId = statusData?.targetUserId ?? overrideUserId ?? defaultUserId
      if (statusData && targetId != null) {
        queryClient.setQueryData(profileKeys.detail(targetId), (prev) =>
          prev
            ? {
                ...prev,
                followingByMe: Boolean(statusData.followingByMe),
                followerCount: Number(statusData.followerCount ?? prev.followerCount ?? 0),
              }
            : prev,
        )
        patchFollowStatusInListCaches(queryClient, targetId, Boolean(statusData.followingByMe))
      }
      queryClient.invalidateQueries({ queryKey: ['profile', 'detail'] })
      queryClient.invalidateQueries({ queryKey: ['profile', 'followers'] })
      queryClient.invalidateQueries({ queryKey: ['profile', 'following'] })
    },
  })
}
