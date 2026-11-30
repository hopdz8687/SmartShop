import { useMutation, useQuery } from '@tanstack/react-query'
import { vnpayApi } from '@/features/payment/api/vnpayApi'

export const vnpayKeys = {
  all: ['vnpay'],
  returnVerify: (txnRef, secureHash) => [...vnpayKeys.all, 'return-verify', txnRef, secureHash],
}

export function useCreateVnPayPaymentMutation() {
  return useMutation({
    mutationFn: (orderId) => vnpayApi.createPayment(orderId),
  })
}

export function useRetryVnPayPaymentMutation() {
  return useMutation({
    mutationFn: (orderId) => vnpayApi.retryPayment(orderId),
  })
}

export function useVnPayReturnVerifyQuery(params, { enabled = true } = {}) {
  const txnRef = params?.vnp_TxnRef || ''
  const secureHash = params?.vnp_SecureHash || ''

  return useQuery({
    queryKey: vnpayKeys.returnVerify(txnRef, secureHash),
    queryFn: () => vnpayApi.verifyReturn(params),
    enabled: Boolean(enabled && txnRef && secureHash),
    retry: false,
    refetchInterval: (query) => {
      const data = query.state.data
      if (data?.pendingConfirmation && query.state.dataUpdateCount < 6) {
        return 3000
      }
      return false
    },
  })
}
