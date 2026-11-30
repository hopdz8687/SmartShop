import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { voucherApi } from '@/features/voucher/api/voucherApi'

export function usePublicVouchersQuery({ scopeType, storeId, enabled = true } = {}) {
  return useQuery({
    queryKey: ['vouchers', 'public', scopeType || 'ALL', storeId ?? null],
    queryFn: async () => {
      const res = await voucherApi.getAvailableVouchers({
        scopeType,
        storeId,
        page: 0,
        size: 50,
      })
      return res?.data?.content ?? []
    },
    enabled,
    staleTime: 30 * 1000,
  })
}

export function useSellerVouchersQuery({ status = '', keyword = '', page = 0, size = 10 } = {}) {
  return useQuery({
    queryKey: ['seller', 'vouchers', { status, keyword, page, size }],
    queryFn: async () => {
      const res = await voucherApi.getSellerVouchers({
        status: status || undefined,
        keyword: keyword || undefined,
        page,
        size,
      })
      return res?.data
    },
  })
}

export function useSellerVoucherDetailQuery(id, enabled = true) {
  return useQuery({
    queryKey: ['seller', 'vouchers', 'detail', id],
    queryFn: async () => {
      const res = await voucherApi.getSellerVoucherById(id)
      return res?.data
    },
    enabled: Boolean(id) && enabled,
  })
}

export function useCreateSellerVoucherMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload) => voucherApi.createSellerVoucher(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['seller', 'vouchers'] })
      queryClient.invalidateQueries({ queryKey: ['vouchers', 'public'] })
    },
  })
}

export function useUpdateSellerVoucherMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => voucherApi.updateSellerVoucher(id, payload),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['seller', 'vouchers'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['seller', 'vouchers', 'detail', vars.id] })
      }
      queryClient.invalidateQueries({ queryKey: ['vouchers', 'public'] })
    },
  })
}

export function useUpdateSellerVoucherStatusMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, status }) => voucherApi.updateSellerVoucherStatus(id, status),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['seller', 'vouchers'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['seller', 'vouchers', 'detail', vars.id] })
      }
      queryClient.invalidateQueries({ queryKey: ['vouchers', 'public'] })
    },
  })
}

export function useAdminVouchersQuery({
  scopeType = '',
  status = '',
  keyword = '',
  page = 0,
  size = 10,
} = {}) {
  return useQuery({
    queryKey: ['admin', 'vouchers', { scopeType, status, keyword, page, size }],
    queryFn: async () => {
      const res = await voucherApi.getAdminVouchers({
        scopeType: scopeType || undefined,
        status: status || undefined,
        keyword: keyword || undefined,
        page,
        size,
      })
      return res?.data
    },
  })
}

export function useAdminVoucherDetailQuery(id, enabled = true) {
  return useQuery({
    queryKey: ['admin', 'vouchers', 'detail', id],
    queryFn: async () => {
      const res = await voucherApi.getAdminVoucherById(id)
      return res?.data
    },
    enabled: Boolean(id) && enabled,
  })
}

export function useCreateAdminVoucherMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload) => voucherApi.createAdminVoucher(payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'vouchers'] })
      queryClient.invalidateQueries({ queryKey: ['vouchers', 'public'] })
    },
  })
}

export function useUpdateAdminVoucherMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => voucherApi.updateAdminVoucher(id, payload),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'vouchers'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['admin', 'vouchers', 'detail', vars.id] })
      }
      queryClient.invalidateQueries({ queryKey: ['vouchers', 'public'] })
    },
  })
}

export function useUpdateAdminVoucherStatusMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, status }) => voucherApi.updateAdminVoucherStatus(id, status),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'vouchers'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['admin', 'vouchers', 'detail', vars.id] })
      }
      queryClient.invalidateQueries({ queryKey: ['vouchers', 'public'] })
    },
  })
}
