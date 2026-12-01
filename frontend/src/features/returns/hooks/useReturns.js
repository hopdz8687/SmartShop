import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { returnApi } from '@/features/returns/api/returnApi'

// ─── Customer Hooks ───────────────────────────────────────────────────────────

export function useMyReturnsQuery({ page = 0, size = 10 } = {}) {
  return useQuery({
    queryKey: ['returns', 'my', { page, size }],
    queryFn: async () => {
      const res = await returnApi.getMyReturns({ page, size })
      return res?.data
    },
  })
}

export function useMyReturnDetailQuery(id, enabled = true) {
  return useQuery({
    queryKey: ['returns', 'my', 'detail', id],
    queryFn: async () => {
      const res = await returnApi.getMyReturnDetail(id)
      return res?.data
    },
    enabled: Boolean(id) && enabled,
  })
}

export function useCustomerReturnEvidenceMediaQuery(id, enabled = true) {
  return useQuery({
    queryKey: ['returns', 'customer', 'evidence-media', id],
    queryFn: async () => {
      const res = await returnApi.getCustomerReturnEvidenceMedia(id)
      return Array.isArray(res?.data) ? res.data : []
    },
    enabled: Boolean(id) && enabled,
  })
}

export function useCreateReturnMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ sellerOrderId, payload }) =>
      returnApi.createReturnRequest(sellerOrderId, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['returns', 'my'] })
      queryClient.invalidateQueries({ queryKey: ['orders'] })
    },
  })
}

export function useCancelReturnMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (id) => returnApi.cancelReturn(id),
    onSuccess: (_res, id) => {
      queryClient.invalidateQueries({ queryKey: ['returns', 'my'] })
      queryClient.invalidateQueries({ queryKey: ['returns', 'my', 'detail', id] })
    },
  })
}

export function useDisputeReturnMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => returnApi.disputeReturn(id, payload),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['returns', 'my'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['returns', 'my', 'detail', vars.id] })
      }
    },
  })
}

// ─── Seller Hooks ─────────────────────────────────────────────────────────────

export function useSellerReturnsQuery({ status = '', page = 0, size = 10 } = {}) {
  return useQuery({
    queryKey: ['seller', 'returns', { status, page, size }],
    queryFn: async () => {
      const res = await returnApi.getSellerReturns({
        status: status || undefined,
        page,
        size,
      })
      return res?.data
    },
  })
}

export function useSellerReturnDetailQuery(id, enabled = true) {
  return useQuery({
    queryKey: ['seller', 'returns', 'detail', id],
    queryFn: async () => {
      const res = await returnApi.getSellerReturnDetail(id)
      return res?.data
    },
    enabled: Boolean(id) && enabled,
  })
}

export function useSellerReturnEvidenceMediaQuery(id, enabled = true) {
  return useQuery({
    queryKey: ['returns', 'seller', 'evidence-media', id],
    queryFn: async () => {
      const res = await returnApi.getSellerReturnEvidenceMedia(id)
      return Array.isArray(res?.data) ? res.data : []
    },
    enabled: Boolean(id) && enabled,
  })
}

export function useApproveReturnMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => returnApi.approveReturn(id, payload),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['seller', 'returns'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['seller', 'returns', 'detail', vars.id] })
      }
    },
  })
}

export function useRejectReturnMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => returnApi.rejectReturn(id, payload),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['seller', 'returns'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['seller', 'returns', 'detail', vars.id] })
      }
    },
  })
}

export function useShipReturnMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => returnApi.shipReturn(id, payload),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['seller', 'returns'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['seller', 'returns', 'detail', vars.id] })
      }
    },
  })
}

export function useSellerReceiveReturnMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => returnApi.receiveReturnBySeller(id, payload),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['seller', 'returns'] })
      queryClient.invalidateQueries({ queryKey: ['public', 'products'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['seller', 'returns', 'detail', vars.id] })
      }
    },
  })
}

// ─── Admin Hooks ──────────────────────────────────────────────────────────────

export function useAdminReturnsQuery({ status = '', keyword = '', page = 0, size = 10 } = {}) {
  return useQuery({
    queryKey: ['admin', 'returns', { status, keyword, page, size }],
    queryFn: async () => {
      const res = await returnApi.getAdminReturns({
        status: status || undefined,
        keyword: keyword || undefined,
        page,
        size,
      })
      return res?.data
    },
  })
}

export function useAdminReturnDetailQuery(id, enabled = true) {
  return useQuery({
    queryKey: ['admin', 'returns', 'detail', id],
    queryFn: async () => {
      const res = await returnApi.getAdminReturnDetail(id)
      return res?.data
    },
    enabled: Boolean(id) && enabled,
  })
}

export function useAdminReturnEvidenceMediaQuery(id, enabled = true) {
  return useQuery({
    queryKey: ['returns', 'admin', 'evidence-media', id],
    queryFn: async () => {
      const res = await returnApi.getAdminReturnEvidenceMedia(id)
      return Array.isArray(res?.data) ? res.data : []
    },
    enabled: Boolean(id) && enabled,
  })
}

export function useResolveDisputeMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => returnApi.resolveDispute(id, payload),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'returns'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['admin', 'returns', 'detail', vars.id] })
      }
    },
  })
}

export function useAdminReceiveReturnMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => returnApi.receiveReturnByAdmin(id, payload),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'returns'] })
      queryClient.invalidateQueries({ queryKey: ['public', 'products'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['admin', 'returns', 'detail', vars.id] })
      }
    },
  })
}

export function useConfirmRefundMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ id, payload }) => returnApi.confirmRefund(id, payload),
    onSuccess: (_res, vars) => {
      queryClient.invalidateQueries({ queryKey: ['admin', 'returns'] })
      queryClient.invalidateQueries({ queryKey: ['admin-pending-payments'] })
      if (vars?.id) {
        queryClient.invalidateQueries({ queryKey: ['admin', 'returns', 'detail', vars.id] })
      }
    },
  })
}
