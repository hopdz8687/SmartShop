import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { storeApi } from '@/features/store/api/storeApi'

export const storeKeys = {
  all: ['stores'],
  publicDetail: (id) => ['public', 'stores', String(id)],
  myStore: () => ['seller', 'store', 'me'],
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
