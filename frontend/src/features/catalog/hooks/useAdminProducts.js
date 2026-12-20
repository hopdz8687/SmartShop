import {
  keepPreviousData,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { adminProductApi } from '@/features/catalog/api/adminProductApi'

function normalizePositiveId(value) {
  if (value === null || value === undefined || value === '') return null
  const str = String(value).trim()
  if (!/^\d+$/.test(str)) return null
  const num = Number(str)
  return Number.isSafeInteger(num) && num > 0 ? str : null
}

function shouldRetryAdminProductQuery(failureCount, error) {
  const status = error?.status ?? error?.response?.status
  if (status && status >= 400 && status < 500) {
    return false
  }
  return failureCount < 1
}

export const adminProductKeys = {
  all: ['admin', 'products'],
  listGroup: () => ['admin', 'products', 'list'],
  list: ({
    status = '',
    storeId = '',
    categoryId = '',
    keyword = '',
    includeDeleted = false,
    deletedOnly = false,
    pinnedOnly = '',
    page = 0,
    size = 20,
    sort = 'newest',
  } = {}) => [
    'admin',
    'products',
    'list',
    String(status || '').trim().toUpperCase(),
    normalizePositiveId(storeId) || '',
    normalizePositiveId(categoryId) || '',
    typeof keyword === 'string' ? keyword.trim() : '',
    Boolean(includeDeleted),
    Boolean(deletedOnly),
    pinnedOnly === true || pinnedOnly === 'true'
      ? 'true'
      : pinnedOnly === false || pinnedOnly === 'false'
        ? 'false'
        : '',
    Math.max(0, Number(page) || 0),
    Math.min(50, Math.max(1, Number(size) || 20)),
    typeof sort === 'string' && sort.trim() ? sort.trim().toLowerCase() : 'newest',
  ],
  detailGroup: () => ['admin', 'products', 'detail'],
  detail: (productId) => ['admin', 'products', 'detail', normalizePositiveId(productId) || ''],
  logsGroup: () => ['admin', 'products', 'moderation-logs'],
  logs: ({ productId = '', actorUserId = '', action = '', page = 0, size = 20 } = {}) => [
    'admin',
    'products',
    'moderation-logs',
    normalizePositiveId(productId) || '',
    normalizePositiveId(actorUserId) || '',
    String(action || '').trim().toUpperCase() || 'ALL',
    Math.max(0, Number(page) || 0),
    Math.min(50, Math.max(1, Number(size) || 20)),
  ],
  categories: () => ['admin', 'products', 'categories'],
}

export function useAdminProductsQuery({
  status = '',
  storeId = '',
  categoryId = '',
  keyword = '',
  includeDeleted = false,
  deletedOnly = false,
  pinnedOnly = '',
  page = 0,
  size = 20,
  sort = 'newest',
  enabled = true,
} = {}) {
  const trimmedKeyword = typeof keyword === 'string' ? keyword.trim() : ''
  const normalizedStoreId = normalizePositiveId(storeId)
  const normalizedCategoryId = normalizePositiveId(categoryId)
  const isDeletedOnly = Boolean(deletedOnly)
  const normalizedPinnedOnly =
    pinnedOnly === true || pinnedOnly === 'true'
      ? 'true'
      : pinnedOnly === false || pinnedOnly === 'false'
        ? 'false'
        : ''
  const effectivePage = Math.max(0, Number(page) || 0)
  const effectiveSize = Math.min(50, Math.max(1, Number(size) || 20))
  const effectiveSort =
    typeof sort === 'string' && sort.trim() ? sort.trim().toLowerCase() : 'newest'

  return useQuery({
    queryKey: adminProductKeys.list({
      status: isDeletedOnly ? '' : status,
      storeId: normalizedStoreId || '',
      categoryId: normalizedCategoryId || '',
      keyword: trimmedKeyword,
      includeDeleted: isDeletedOnly ? false : includeDeleted,
      deletedOnly: isDeletedOnly,
      pinnedOnly: normalizedPinnedOnly,
      page: effectivePage,
      size: effectiveSize,
      sort: effectiveSort,
    }),
    queryFn: () =>
      adminProductApi.getProducts({
        status: isDeletedOnly ? undefined : status || undefined,
        storeId: normalizedStoreId || undefined,
        categoryId: normalizedCategoryId || undefined,
        keyword: trimmedKeyword || undefined,
        includeDeleted: isDeletedOnly ? false : Boolean(includeDeleted),
        deletedOnly: isDeletedOnly,
        pinnedOnly: normalizedPinnedOnly || undefined,
        page: effectivePage,
        size: effectiveSize,
        sort: effectiveSort,
      }),
    enabled,
    placeholderData: keepPreviousData,
    retry: shouldRetryAdminProductQuery,
  })
}

export function useAdminProductDetailQuery(productId, { enabled = true } = {}) {
  const normalizedId = normalizePositiveId(productId)
  return useQuery({
    queryKey: adminProductKeys.detail(normalizedId),
    queryFn: () => adminProductApi.getProductDetail(normalizedId),
    enabled: Boolean(enabled && normalizedId),
    retry: shouldRetryAdminProductQuery,
  })
}

export function useAdminProductModerationLogsQuery({
  productId = '',
  actorUserId = '',
  action = '',
  page = 0,
  size = 20,
  enabled = true,
} = {}) {
  const normalizedProductId = normalizePositiveId(productId)
  const normalizedActorId = normalizePositiveId(actorUserId)
  const effectivePage = Math.max(0, Number(page) || 0)
  const effectiveSize = Math.min(50, Math.max(1, Number(size) || 20))

  return useQuery({
    queryKey: adminProductKeys.logs({
      productId: normalizedProductId || '',
      actorUserId: normalizedActorId || '',
      action,
      page: effectivePage,
      size: effectiveSize,
    }),
    queryFn: () =>
      adminProductApi.getModerationLogs({
        productId: normalizedProductId || undefined,
        actorUserId: normalizedActorId || undefined,
        action: action || undefined,
        page: effectivePage,
        size: effectiveSize,
      }),
    enabled,
    placeholderData: keepPreviousData,
    retry: shouldRetryAdminProductQuery,
  })
}

export function useAdminProductCategoriesQuery() {
  return useQuery({
    queryKey: adminProductKeys.categories(),
    queryFn: () => adminProductApi.getCategoriesForFilter(),
    staleTime: 60_000,
    retry: shouldRetryAdminProductQuery,
  })
}

export function useUpdateAdminProductStatusMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ productId, status, reason }) =>
      adminProductApi.updateProductStatus(productId, { status, reason }),
    onSuccess: (_data, variables) => {
      queryClient.invalidateQueries({ queryKey: adminProductKeys.listGroup() })
      queryClient.invalidateQueries({ queryKey: adminProductKeys.logsGroup() })
      if (variables?.productId) {
        queryClient.invalidateQueries({ queryKey: adminProductKeys.detail(variables.productId) })
      }
      queryClient.invalidateQueries({ queryKey: ['products'] })
    },
  })
}

export function useDeleteAdminProductMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ productId, reason }) => adminProductApi.deleteProduct(productId, { reason }),
    onSuccess: (_data, variables) => {
      queryClient.invalidateQueries({ queryKey: adminProductKeys.listGroup() })
      queryClient.invalidateQueries({ queryKey: adminProductKeys.logsGroup() })
      if (variables?.productId) {
        queryClient.invalidateQueries({ queryKey: adminProductKeys.detail(variables.productId) })
      }
      queryClient.invalidateQueries({ queryKey: ['products'] })
    },
  })
}

export function useUpdateAdminProductPriorityMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ productId, pinned, priorityLevel, priorityUntil, clearPriorityUntil, reason }) =>
      adminProductApi.updateProductPriority(productId, {
        pinned,
        priorityLevel,
        priorityUntil,
        clearPriorityUntil,
        reason,
      }),
    onSuccess: (_data, variables) => {
      queryClient.invalidateQueries({ queryKey: adminProductKeys.listGroup() })
      queryClient.invalidateQueries({ queryKey: adminProductKeys.logsGroup() })
      if (variables?.productId) {
        queryClient.invalidateQueries({ queryKey: adminProductKeys.detail(variables.productId) })
      }
      queryClient.invalidateQueries({ queryKey: ['products'] })
    },
  })
}

export function useResetAdminProductPriorityMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ productId, reason }) =>
      adminProductApi.resetProductPriority(productId, { reason }),
    onSuccess: (_data, variables) => {
      queryClient.invalidateQueries({ queryKey: adminProductKeys.listGroup() })
      queryClient.invalidateQueries({ queryKey: adminProductKeys.logsGroup() })
      if (variables?.productId) {
        queryClient.invalidateQueries({ queryKey: adminProductKeys.detail(variables.productId) })
      }
      queryClient.invalidateQueries({ queryKey: ['products'] })
    },
  })
}
