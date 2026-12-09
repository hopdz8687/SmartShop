import {
  keepPreviousData,
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { adminVideoApi } from '@/features/video/api/adminVideoApi'
import { videoKeys } from '@/features/video/hooks/useVideos'

function normalizeStringFilter(value) {
  if (typeof value !== 'string') return ''
  return value.trim().toUpperCase()
}

function normalizePositiveId(value) {
  if (value === null || value === undefined || value === '') return null
  const str = String(value).trim()
  if (!/^\d+$/.test(str)) return null
  const num = Number(str)
  return Number.isSafeInteger(num) && num > 0 ? str : null
}

function shouldRetryAdminVideoQuery(failureCount, error) {
  const status = error?.status ?? error?.response?.status
  if (status && status >= 400 && status < 500) {
    return false
  }
  return failureCount < 1
}

export const adminVideoKeys = {
  all: ['admin', 'videos'],
  listGroup: () => ['admin', 'videos', 'list'],
  list: ({
    keyword = '',
    userId = '',
    productId = '',
    pinnedOnly = '',
    page = 0,
    size = 20,
    sort = 'newest',
  } = {}) => [
    'admin',
    'videos',
    'list',
    typeof keyword === 'string' ? keyword.trim() : '',
    normalizePositiveId(userId) || '',
    normalizePositiveId(productId) || '',
    pinnedOnly === true || pinnedOnly === 'true'
      ? 'true'
      : pinnedOnly === false || pinnedOnly === 'false'
        ? 'false'
        : '',
    Math.max(0, Number(page) || 0),
    Math.min(50, Math.max(1, Number(size) || 20)),
    typeof sort === 'string' && sort.trim() ? sort.trim().toLowerCase() : 'newest',
  ],
  detailGroup: () => ['admin', 'videos', 'detail'],
  detail: (videoId) => ['admin', 'videos', 'detail', normalizePositiveId(videoId) || ''],
  commentsGroup: () => ['admin', 'videos', 'comments'],
  comments: (videoId, { page = 0, size = 20 } = {}) => [
    'admin',
    'videos',
    'comments',
    normalizePositiveId(videoId) || '',
    Math.max(0, Number(page) || 0),
    Math.min(50, Math.max(1, Number(size) || 20)),
  ],
  commentRepliesGroup: () => ['admin', 'videos', 'comment-replies'],
  commentReplies: (videoId, commentId, size = 20) => [
    'admin',
    'videos',
    'comment-replies',
    normalizePositiveId(videoId) || '',
    normalizePositiveId(commentId) || '',
    Math.min(50, Math.max(1, Number(size) || 20)),
  ],
  logsGroup: () => ['admin', 'videos', 'moderation-logs'],
  logs: ({
    targetType = '',
    targetId = '',
    actorUserId = '',
    action = '',
    page = 0,
    size = 20,
  } = {}) => [
    'admin',
    'videos',
    'moderation-logs',
    normalizeStringFilter(targetType) || 'ALL',
    normalizePositiveId(targetId) || '',
    normalizePositiveId(actorUserId) || '',
    normalizeStringFilter(action) || 'ALL',
    Math.max(0, Number(page) || 0),
    Math.min(50, Math.max(1, Number(size) || 20)),
  ],
}

export function useAdminVideosQuery({
  keyword = '',
  userId = '',
  productId = '',
  pinnedOnly = '',
  page = 0,
  size = 20,
  sort = 'newest',
  enabled = true,
} = {}) {
  const trimmedKeyword = typeof keyword === 'string' ? keyword.trim() : ''
  const normalizedUserId = normalizePositiveId(userId)
  const normalizedProductId = normalizePositiveId(productId)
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
    queryKey: adminVideoKeys.list({
      keyword: trimmedKeyword,
      userId: normalizedUserId || '',
      productId: normalizedProductId || '',
      pinnedOnly: normalizedPinnedOnly,
      page: effectivePage,
      size: effectiveSize,
      sort: effectiveSort,
    }),
    queryFn: () =>
      adminVideoApi.getVideos({
        keyword: trimmedKeyword || undefined,
        userId: normalizedUserId || undefined,
        productId: normalizedProductId || undefined,
        pinnedOnly: normalizedPinnedOnly || undefined,
        page: effectivePage,
        size: effectiveSize,
        sort: effectiveSort,
      }),
    enabled,
    placeholderData: keepPreviousData,
    retry: shouldRetryAdminVideoQuery,
  })
}

export function useAdminVideoDetailQuery(videoId, { enabled = true } = {}) {
  const normalizedId = normalizePositiveId(videoId)
  return useQuery({
    queryKey: adminVideoKeys.detail(normalizedId),
    queryFn: () => adminVideoApi.getVideoDetail(normalizedId),
    enabled: Boolean(enabled && normalizedId),
    retry: shouldRetryAdminVideoQuery,
  })
}

export function useAdminVideoCommentsQuery(
  videoId,
  { page = 0, size = 20, enabled = true } = {},
) {
  const normalizedId = normalizePositiveId(videoId)
  const effectivePage = Math.max(0, Number(page) || 0)
  const effectiveSize = Math.min(50, Math.max(1, Number(size) || 20))

  return useQuery({
    queryKey: adminVideoKeys.comments(normalizedId, {
      page: effectivePage,
      size: effectiveSize,
    }),
    queryFn: () =>
      adminVideoApi.getVideoComments(normalizedId, {
        page: effectivePage,
        size: effectiveSize,
      }),
    enabled: Boolean(enabled && normalizedId),
    placeholderData: keepPreviousData,
    retry: shouldRetryAdminVideoQuery,
  })
}

export function useAdminVideoCommentRepliesInfiniteQuery(
  videoId,
  commentId,
  { size = 20, enabled = false } = {},
) {
  const normalizedVideoId = normalizePositiveId(videoId)
  const normalizedCommentId = normalizePositiveId(commentId)
  const effectiveSize = Math.min(50, Math.max(1, Number(size) || 20))

  return useInfiniteQuery({
    queryKey: adminVideoKeys.commentReplies(normalizedVideoId, normalizedCommentId, effectiveSize),
    initialPageParam: 0,
    queryFn: ({ pageParam }) =>
      adminVideoApi.getCommentReplies(normalizedVideoId, normalizedCommentId, {
        page: pageParam,
        size: effectiveSize,
      }),
    getNextPageParam: (lastPage) => {
      if (!lastPage) return undefined
      const currentPage = Number(lastPage.number ?? 0)
      const totalPages = Number(lastPage.totalPages ?? 0)
      if (lastPage.last === true || currentPage + 1 >= totalPages) {
        return undefined
      }
      return currentPage + 1
    },
    enabled: Boolean(enabled && normalizedVideoId && normalizedCommentId),
    retry: shouldRetryAdminVideoQuery,
  })
}

export function useAdminVideoModerationLogsQuery({
  targetType = '',
  targetId = '',
  actorUserId = '',
  action = '',
  page = 0,
  size = 20,
  enabled = true,
} = {}) {
  const normalizedTargetType = normalizeStringFilter(targetType)
  const normalizedTargetId = normalizePositiveId(targetId)
  const normalizedActorUserId = normalizePositiveId(actorUserId)
  const normalizedAction = normalizeStringFilter(action)
  const effectivePage = Math.max(0, Number(page) || 0)
  const effectiveSize = Math.min(50, Math.max(1, Number(size) || 20))

  return useQuery({
    queryKey: adminVideoKeys.logs({
      targetType: normalizedTargetType,
      targetId: normalizedTargetId || '',
      actorUserId: normalizedActorUserId || '',
      action: normalizedAction,
      page: effectivePage,
      size: effectiveSize,
    }),
    queryFn: () =>
      adminVideoApi.getModerationLogs({
        targetType: normalizedTargetType || undefined,
        targetId: normalizedTargetId || undefined,
        actorUserId: normalizedActorUserId || undefined,
        action: normalizedAction || undefined,
        page: effectivePage,
        size: effectiveSize,
      }),
    enabled,
    placeholderData: keepPreviousData,
    retry: shouldRetryAdminVideoQuery,
  })
}

export function useDeleteAdminVideoMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ videoId, reason }) => adminVideoApi.deleteVideo(videoId, { reason }),
    onSuccess: (_data, variables) => {
      queryClient.invalidateQueries({ queryKey: adminVideoKeys.listGroup() })
      queryClient.invalidateQueries({ queryKey: adminVideoKeys.logsGroup() })
      if (variables?.videoId) {
        queryClient.removeQueries({ queryKey: adminVideoKeys.detail(variables.videoId) })
        queryClient.removeQueries({
          queryKey: [...adminVideoKeys.commentsGroup(), String(variables.videoId)],
        })
        queryClient.removeQueries({
          queryKey: [...adminVideoKeys.commentRepliesGroup(), String(variables.videoId)],
        })
      }
      queryClient.invalidateQueries({ queryKey: videoKeys.all })
    },
  })
}

export function useDeleteAdminVideoCommentMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ videoId, commentId, reason }) =>
      adminVideoApi.deleteComment(videoId, commentId, { reason }),
    onSuccess: (_data, variables) => {
      queryClient.invalidateQueries({ queryKey: adminVideoKeys.commentsGroup() })
      queryClient.invalidateQueries({ queryKey: adminVideoKeys.commentRepliesGroup() })
      queryClient.invalidateQueries({ queryKey: adminVideoKeys.listGroup() })
      queryClient.invalidateQueries({ queryKey: adminVideoKeys.logsGroup() })
      if (variables?.videoId) {
        queryClient.invalidateQueries({ queryKey: adminVideoKeys.detail(variables.videoId) })
      }
      queryClient.invalidateQueries({ queryKey: videoKeys.all })
    },
  })
}

export function useUpdateAdminVideoPriorityMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ videoId, pinned, priorityLevel, priorityUntil, clearPriorityUntil, reason }) =>
      adminVideoApi.updateVideoPriority(videoId, {
        pinned,
        priorityLevel,
        priorityUntil,
        clearPriorityUntil,
        reason,
      }),
    onSuccess: (_data, variables) => {
      queryClient.invalidateQueries({ queryKey: adminVideoKeys.listGroup() })
      queryClient.invalidateQueries({ queryKey: adminVideoKeys.logsGroup() })
      if (variables?.videoId) {
        queryClient.invalidateQueries({ queryKey: adminVideoKeys.detail(variables.videoId) })
      }
      queryClient.invalidateQueries({ queryKey: videoKeys.all })
    },
  })
}

export function useResetAdminVideoPriorityMutation() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ videoId, reason }) => adminVideoApi.resetVideoPriority(videoId, { reason }),
    onSuccess: (_data, variables) => {
      queryClient.invalidateQueries({ queryKey: adminVideoKeys.listGroup() })
      queryClient.invalidateQueries({ queryKey: adminVideoKeys.logsGroup() })
      if (variables?.videoId) {
        queryClient.invalidateQueries({ queryKey: adminVideoKeys.detail(variables.videoId) })
      }
      queryClient.invalidateQueries({ queryKey: videoKeys.all })
    },
  })
}
