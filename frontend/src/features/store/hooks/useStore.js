import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { storeApi } from '@/features/store/api/storeApi'

export const storeKeys = {
  all: ['stores'],
  publicDetail: (id) => ['public', 'stores', String(id)],
  myStore: () => ['seller', 'store', 'me'],
  followerCount: (storeId) => ['public', 'stores', String(storeId), 'followers', 'count'],
  followStatus: (storeId, userId) => [
    'stores',
    String(storeId),
    'follow-status',
    userId ? String(userId) : 'guest',
  ],
}

export function usePublicStoreQuery(storeId) {
  return useQuery({
    queryKey: storeKeys.publicDetail(storeId),
    queryFn: async () => {
      const res = await storeApi.getPublicStore(storeId)
      return res.data
    },
    enabled: Boolean(storeId),
    retry: (failureCount, error) => {
      if (error?.status === 404 || error?.status === 403) return false
      return failureCount < 1
    },
  })
}

export function useMyStoreQuery(enabled = true) {
  return useQuery({
    queryKey: storeKeys.myStore(),
    queryFn: async () => {
      const res = await storeApi.getMyStore()
      return res.data
    },
    enabled: Boolean(enabled),
  })
}

export function useStoreFollowerCountQuery(storeId, enabled = true) {
  return useQuery({
    queryKey: storeKeys.followerCount(storeId),
    queryFn: async () => {
      const res = await storeApi.getStoreFollowerCount(storeId)
      return res.data
    },
    enabled: Boolean(storeId) && Boolean(enabled),
  })
}

export function useStoreFollowStatusQuery(storeId, { userId = null, enabled = false } = {}) {
  return useQuery({
    queryKey: storeKeys.followStatus(storeId, userId),
    queryFn: async () => {
      const res = await storeApi.getStoreFollowStatus(storeId)
      return res.data
    },
    enabled: Boolean(storeId) && Boolean(userId) && Boolean(enabled),
    retry: (failureCount, error) => {
      if (error?.status === 401 || error?.status === 403 || error?.status === 404 || error?.status === 409) {
        return false
      }
      return failureCount < 1
    },
  })
}

export function useFollowStoreMutation(storeId, userId = null) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: () => storeApi.followStore(storeId),
    onSuccess: (response) => {
      const data = response?.data
      if (data) {
        queryClient.setQueryData(storeKeys.followerCount(storeId), {
          storeId: data.storeId,
          followerCount: data.followerCount,
        })
        if (userId) {
          queryClient.setQueryData(storeKeys.followStatus(storeId, userId), data)
        }
      }
      queryClient.invalidateQueries({ queryKey: storeKeys.followerCount(storeId) })
      if (userId) {
        queryClient.invalidateQueries({ queryKey: storeKeys.followStatus(storeId, userId) })
      }
    },
  })
}

export function useUnfollowStoreMutation(storeId, userId = null) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: () => storeApi.unfollowStore(storeId),
    onSuccess: (response) => {
      const data = response?.data
      if (data) {
        queryClient.setQueryData(storeKeys.followerCount(storeId), {
          storeId: data.storeId,
          followerCount: data.followerCount,
        })
        if (userId) {
          queryClient.setQueryData(storeKeys.followStatus(storeId, userId), data)
        }
      }
      queryClient.invalidateQueries({ queryKey: storeKeys.followerCount(storeId) })
      if (userId) {
        queryClient.invalidateQueries({ queryKey: storeKeys.followStatus(storeId, userId) })
      }
    },
  })
}

export function useUpdateMyStoreCoverMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (mediaId) => storeApi.updateMyStoreCover(mediaId),
    onSuccess: (response) => {
      const updated = response?.data
      if (updated) {
        queryClient.setQueryData(storeKeys.myStore(), updated)
        if (updated.id) {
          queryClient.setQueryData(storeKeys.publicDetail(updated.id), updated)
          queryClient.invalidateQueries({ queryKey: ['public', 'store', updated.id] })
        }
      }
    },
  })
}
