import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { reconciliationApi } from '@/features/payment/api/reconciliationApi'

export const reconciliationKeys = {
  all: ['admin-reconciliation'],
  lists: () => [...reconciliationKeys.all, 'list'],
  list: (filters) => [...reconciliationKeys.lists(), filters],
  details: () => [...reconciliationKeys.all, 'detail'],
  detail: (id) => [...reconciliationKeys.details(), String(id)],
}

export function useReconciliationListQuery(filters) {
  return useQuery({
    queryKey: reconciliationKeys.list(filters),
    queryFn: () => reconciliationApi.getTransactions(filters),
    placeholderData: keepPreviousData,
  })
}

export function useReconciliationDetailQuery(id) {
  return useQuery({
    queryKey: reconciliationKeys.detail(id),
    queryFn: () => reconciliationApi.getTransactionDetail(id),
    enabled: Boolean(id),
  })
}

export function useReconcileTransactionMutation(transactionId) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (payload) => reconciliationApi.reconcileTransaction(transactionId, payload),
    onSuccess: (updatedDetail) => {
      queryClient.setQueryData(reconciliationKeys.detail(transactionId), updatedDetail)
      queryClient.invalidateQueries({ queryKey: reconciliationKeys.lists() })
    },
  })
}
