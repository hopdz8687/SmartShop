import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { addressApi } from '@/features/address/api/addressApi'

export const ADDRESSES_QUERY_KEY = ['addresses']

export function useAddressesQuery(options = {}) {
  return useQuery({
    queryKey: ADDRESSES_QUERY_KEY,
    queryFn: addressApi.getAddresses,
    select: (res) => res?.data || [],
    ...options,
  })
}

export function useCreateAddressMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload) => addressApi.createAddress(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ADDRESSES_QUERY_KEY })
    },
  })
}

export function useUpdateAddressMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => addressApi.updateAddress(id, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ADDRESSES_QUERY_KEY })
    },
  })
}

export function useSetDefaultAddressMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id) => addressApi.setDefaultAddress(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ADDRESSES_QUERY_KEY })
    },
  })
}

export function useDeleteAddressMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id) => addressApi.deleteAddress(id),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ADDRESSES_QUERY_KEY })
    },
  })
}
