import { useQuery } from '@tanstack/react-query'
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
