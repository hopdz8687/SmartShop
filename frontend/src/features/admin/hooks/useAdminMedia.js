import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { adminMediaApi } from '@/features/admin/api/adminMediaApi';

export function isValidPositiveId(value) {
  if (typeof value === 'boolean') {
    return false;
  }
  const parsed = Number(value);
  return Number.isInteger(parsed) && parsed > 0;
}

export const adminMediaKeys = {
  all: ['admin-media'],
  stats: () => [...adminMediaKeys.all, 'stats'],
  lists: () => [...adminMediaKeys.all, 'list'],
  list: (params = {}) => [...adminMediaKeys.lists(), params],
  details: () => [...adminMediaKeys.all, 'detail'],
  detail: (mediaId) => [...adminMediaKeys.details(), Number(mediaId)],
  outboxLists: () => [...adminMediaKeys.all, 'outbox'],
  outboxList: (params = {}) => [...adminMediaKeys.outboxLists(), params],
};

export function useAdminMediaStatsQuery(options = {}) {
  return useQuery({
    queryKey: adminMediaKeys.stats(),
    queryFn: async () => {
      const res = await adminMediaApi.getStats();
      return res.data;
    },
    ...options,
  });
}

export function useAdminMediaListQuery(params = {}, options = {}) {
  return useQuery({
    queryKey: adminMediaKeys.list(params),
    queryFn: async () => {
      const res = await adminMediaApi.getMediaList(params);
      return res.data;
    },
    placeholderData: keepPreviousData,
    ...options,
  });
}

export function useAdminMediaDetailQuery(mediaId, enabled = true, options = {}) {
  return useQuery({
    ...options,
    queryKey: adminMediaKeys.detail(mediaId),
    queryFn: async () => {
      const res = await adminMediaApi.getMediaDetail(mediaId);
      return res.data;
    },
    enabled: isValidPositiveId(mediaId) && Boolean(enabled) && options?.enabled !== false,
  });
}

export function useAdminMediaOutboxQuery(params = {}, options = {}) {
  return useQuery({
    queryKey: adminMediaKeys.outboxList(params),
    queryFn: async () => {
      const res = await adminMediaApi.getOutboxList(params);
      return res.data;
    },
    placeholderData: keepPreviousData,
    ...options,
  });
}

export function useRetryAdminMediaOutboxMutation(options = {}) {
  const queryClient = useQueryClient();
  const { onSuccess, ...restOptions } = options;

  return useMutation({
    ...restOptions,
    mutationFn: async (outboxId) => {
      const res = await adminMediaApi.retryOutbox(outboxId);
      return res.data;
    },
    retry: false,
    onSuccess: async (data, variables, onMutateResult, context) => {
      await queryClient.invalidateQueries({ queryKey: adminMediaKeys.all });
      if (onSuccess) {
        await onSuccess(data, variables, onMutateResult, context);
      }
    },
  });
}
