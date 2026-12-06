import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { adminUserApi } from '@/features/admin/api/adminUserApi'

export const adminUserKeys = {
  all: ['admin', 'users'],
  lists: () => [...adminUserKeys.all, 'list'],
  list: (filters) => [...adminUserKeys.lists(), filters],
  details: () => [...adminUserKeys.all, 'detail'],
  detail: (userId) => [...adminUserKeys.details(), userId],
}

export function useAdminUsersQuery(filters) {
  return useQuery({
    queryKey: adminUserKeys.list(filters),
    queryFn: async () => {
      const res = await adminUserApi.listUsers(filters)
      return res.data
    },
    placeholderData: keepPreviousData,
  })
}

export function useAdminUserDetailQuery(userId, enabled = true) {
  return useQuery({
    queryKey: adminUserKeys.detail(userId),
    queryFn: async () => {
      const res = await adminUserApi.getUserDetail(userId)
      return res.data
    },
    enabled: Boolean(userId) && enabled,
  })
}

export function useUpdateAdminUserMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ userId, payload }) => adminUserApi.updateUser(userId, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: adminUserKeys.all })
    },
  })
}

export function useResetAdminUserPasswordMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ userId, payload }) => adminUserApi.resetPassword(userId, payload),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: adminUserKeys.all })
    },
  })
}

export function useLockAdminUserMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (userId) => adminUserApi.lockUser(userId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: adminUserKeys.all })
    },
  })
}

export function useUnlockAdminUserMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (userId) => adminUserApi.unlockUser(userId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: adminUserKeys.all })
    },
  })
}

export function useSoftDeleteAdminUserMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (userId) => adminUserApi.softDeleteUser(userId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: adminUserKeys.all })
    },
  })
}
