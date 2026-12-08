import {
  keepPreviousData,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { adminSocialApi } from '@/features/social/api/adminSocialApi'
import { socialCommentKeys } from '@/features/social/hooks/useSocialComments'
import { socialKeys } from '@/features/social/hooks/useSocialFeed'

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

function shouldRetryAdminSocialQuery(failureCount, error) {
  const status = error?.status
  if (status && status >= 400 && status < 500) {
    return false
  }
  return failureCount < 1
}

function invalidateModerationCaches(queryClient, { targetType, targetId, postId } = {}) {
  queryClient.invalidateQueries({ queryKey: adminSocialKeys.reportsGroup() })
  queryClient.invalidateQueries({ queryKey: adminSocialKeys.logsGroup() })
  queryClient.invalidateQueries({ queryKey: adminSocialKeys.postsGroup() })
  queryClient.invalidateQueries({ queryKey: adminSocialKeys.postDetailGroup() })
  queryClient.invalidateQueries({ queryKey: adminSocialKeys.postCommentsGroup() })
  queryClient.invalidateQueries({ queryKey: socialKeys.feeds() })

  const normalizedType = normalizeStringFilter(targetType)
  const normalizedTargetId = normalizePositiveId(targetId)
  const normalizedPostId = normalizePositiveId(postId)

  if (normalizedType === 'POST') {
    const effectivePostId = normalizedPostId || normalizedTargetId
    if (effectivePostId) {
      queryClient.invalidateQueries({ queryKey: socialKeys.detail(effectivePostId) })
    }
    return
  }

  if (normalizedType === 'COMMENT') {
    queryClient.invalidateQueries({ queryKey: socialCommentKeys.all })
    if (normalizedPostId) {
      queryClient.invalidateQueries({ queryKey: socialKeys.detail(normalizedPostId) })
    }
  }
}

export const adminSocialKeys = {
  all: ['admin', 'social'],
  reportsGroup: () => ['admin', 'social', 'reports'],
  reports: ({ status = '', page = 0, size = 20 } = {}) => [
    'admin',
    'social',
    'reports',
    normalizeStringFilter(status) || 'ALL',
    Math.max(0, Number(page) || 0),
    Math.max(1, Number(size) || 20),
  ],
  logsGroup: () => ['admin', 'social', 'moderation-logs'],
  logs: ({ targetType = '', targetId = '', actorUserId = '', page = 0, size = 20 } = {}) => [
    'admin',
    'social',
    'moderation-logs',
    normalizeStringFilter(targetType) || 'ALL',
    normalizePositiveId(targetId) || '',
    normalizePositiveId(actorUserId) || '',
    Math.max(0, Number(page) || 0),
    Math.max(1, Number(size) || 20),
  ],
  postsGroup: () => ['admin', 'social', 'posts'],
  posts: ({
    keyword = '',
    status = '',
    authorUserId = '',
    hasMedia = '',
    page = 0,
    size = 20,
    sort = 'newest',
  } = {}) => [
    'admin',
    'social',
    'posts',
    typeof keyword === 'string' ? keyword.trim() : '',
    normalizeStringFilter(status) || 'ALL',
    normalizePositiveId(authorUserId) || '',
    hasMedia === '' || hasMedia === null || hasMedia === undefined ? 'ALL' : String(hasMedia),
    Math.max(0, Number(page) || 0),
    Math.min(50, Math.max(1, Number(size) || 20)),
    typeof sort === 'string' && sort.trim() ? sort.trim().toLowerCase() : 'newest',
  ],
  postDetailGroup: () => ['admin', 'social', 'post-detail'],
  postDetail: (postId) => [
    'admin',
    'social',
    'post-detail',
    normalizePositiveId(postId) || '',
  ],
  postCommentsGroup: () => ['admin', 'social', 'post-comments'],
  postComments: (postId, { page = 0, size = 20 } = {}) => [
    'admin',
    'social',
    'post-comments',
    normalizePositiveId(postId) || '',
    Math.max(0, Number(page) || 0),
    Math.min(50, Math.max(1, Number(size) || 20)),
  ],
}

export function useAdminSocialPostsQuery({
  keyword = '',
  status = '',
  authorUserId = '',
  hasMedia = '',
  page = 0,
  size = 20,
  sort = 'newest',
  enabled = true,
} = {}) {
  const trimmedKeyword = typeof keyword === 'string' ? keyword.trim() : ''
  const normalizedStatus = normalizeStringFilter(status)
  const normalizedAuthorId = normalizePositiveId(authorUserId)
  const normalizedHasMedia =
    hasMedia === true || hasMedia === 'true'
      ? 'true'
      : hasMedia === false || hasMedia === 'false'
        ? 'false'
        : ''
  const effectivePage = Math.max(0, Number(page) || 0)
  const effectiveSize = Math.min(50, Math.max(1, Number(size) || 20))
  const effectiveSort =
    typeof sort === 'string' && sort.trim() ? sort.trim().toLowerCase() : 'newest'

  return useQuery({
    queryKey: adminSocialKeys.posts({
      keyword: trimmedKeyword,
      status: normalizedStatus,
      authorUserId: normalizedAuthorId || '',
      hasMedia: normalizedHasMedia,
      page: effectivePage,
      size: effectiveSize,
      sort: effectiveSort,
    }),
    queryFn: async () => {
      const res = await adminSocialApi.getPosts({
        keyword: trimmedKeyword || undefined,
        status: normalizedStatus || undefined,
        authorUserId: normalizedAuthorId || undefined,
        hasMedia: normalizedHasMedia || undefined,
        page: effectivePage,
        size: effectiveSize,
        sort: effectiveSort,
      })
      return res.data
    },
    enabled: Boolean(enabled),
    placeholderData: keepPreviousData,
    retry: shouldRetryAdminSocialQuery,
  })
}

export function useAdminSocialPostDetailQuery(postId, { enabled = true } = {}) {
  const normalizedPostId = normalizePositiveId(postId)

  return useQuery({
    queryKey: adminSocialKeys.postDetail(normalizedPostId),
    queryFn: async () => {
      const res = await adminSocialApi.getPostDetail(normalizedPostId)
      return res.data
    },
    enabled: Boolean(normalizedPostId) && Boolean(enabled),
    retry: shouldRetryAdminSocialQuery,
  })
}

export function useAdminSocialPostCommentsQuery(
  postId,
  { page = 0, size = 20, enabled = true } = {},
) {
  const normalizedPostId = normalizePositiveId(postId)
  const effectivePage = Math.max(0, Number(page) || 0)
  const effectiveSize = Math.min(50, Math.max(1, Number(size) || 20))

  return useQuery({
    queryKey: adminSocialKeys.postComments(normalizedPostId, {
      page: effectivePage,
      size: effectiveSize,
    }),
    queryFn: async () => {
      const res = await adminSocialApi.getPostComments(normalizedPostId, {
        page: effectivePage,
        size: effectiveSize,
      })
      return res.data
    },
    enabled: Boolean(normalizedPostId) && Boolean(enabled),
    placeholderData: keepPreviousData,
    retry: shouldRetryAdminSocialQuery,
  })
}

export function useAdminSocialReportsQuery({ status = '', page = 0, size = 20 } = {}) {
  const normalizedStatus = normalizeStringFilter(status)
  const effectivePage = Math.max(0, Number(page) || 0)
  const effectiveSize = Math.max(1, Number(size) || 20)

  return useQuery({
    queryKey: adminSocialKeys.reports({
      status: normalizedStatus,
      page: effectivePage,
      size: effectiveSize,
    }),
    queryFn: async () => {
      const res = await adminSocialApi.getReports({
        status: normalizedStatus || undefined,
        page: effectivePage,
        size: effectiveSize,
      })
      return res.data
    },
    retry: shouldRetryAdminSocialQuery,
  })
}

export function useAdminSocialModerationLogsQuery({
  targetType = '',
  targetId = '',
  actorUserId = '',
  page = 0,
  size = 20,
} = {}) {
  const normalizedTargetType = normalizeStringFilter(targetType)
  const normalizedTargetId = normalizePositiveId(targetId)
  const normalizedActorUserId = normalizePositiveId(actorUserId)
  const effectivePage = Math.max(0, Number(page) || 0)
  const effectiveSize = Math.max(1, Number(size) || 20)

  return useQuery({
    queryKey: adminSocialKeys.logs({
      targetType: normalizedTargetType,
      targetId: normalizedTargetId || '',
      actorUserId: normalizedActorUserId || '',
      page: effectivePage,
      size: effectiveSize,
    }),
    queryFn: async () => {
      const res = await adminSocialApi.getModerationLogs({
        targetType: normalizedTargetType || undefined,
        targetId: normalizedTargetId || undefined,
        actorUserId: normalizedActorUserId || undefined,
        page: effectivePage,
        size: effectiveSize,
      })
      return res.data
    },
    retry: shouldRetryAdminSocialQuery,
  })
}

export function useHandleSocialReportMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ reportId, action, note }) =>
      adminSocialApi.handleReport(reportId, { action, note }),
    onSuccess: (response, variables) => {
      const handled = response?.data
      invalidateModerationCaches(queryClient, {
        targetType: handled?.targetType ?? variables?.targetType,
        targetId: handled?.targetId ?? variables?.targetId,
        postId: variables?.postId,
      })
    },
    onError: (error) => {
      if (error?.status === 409) {
        queryClient.invalidateQueries({ queryKey: adminSocialKeys.reportsGroup() })
      }
    },
  })
}

export function useModerateSocialPostMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ postId, action, reason }) =>
      adminSocialApi.moderatePost(postId, { action, reason }),
    onSuccess: (_response, { postId }) => {
      invalidateModerationCaches(queryClient, {
        targetType: 'POST',
        targetId: postId,
        postId,
      })
    },
    onError: (error) => {
      if (error?.status === 409) {
        queryClient.invalidateQueries({ queryKey: adminSocialKeys.reportsGroup() })
      }
    },
  })
}

export function useModerateSocialCommentMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ commentId, action, reason }) =>
      adminSocialApi.moderateComment(commentId, { action, reason }),
    onSuccess: (_response, { commentId, postId = null }) => {
      invalidateModerationCaches(queryClient, {
        targetType: 'COMMENT',
        targetId: commentId,
        postId,
      })
    },
    onError: (error) => {
      if (error?.status === 409) {
        queryClient.invalidateQueries({ queryKey: adminSocialKeys.reportsGroup() })
      }
    },
  })
}

export function useAdminDeleteSocialPostMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ postId, reason }) => adminSocialApi.deletePost(postId, { reason }),
    retry: false,
    onSuccess: (_response, { postId }) => {
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.postsGroup() })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.postDetail(postId) })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.postCommentsGroup() })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.reportsGroup() })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.logsGroup() })
      queryClient.invalidateQueries({ queryKey: socialKeys.feeds() })
      const normalizedPostId = normalizePositiveId(postId)
      if (normalizedPostId) {
        queryClient.invalidateQueries({ queryKey: socialKeys.detail(normalizedPostId) })
      }
    },
    onError: (error, { postId }) => {
      if (error?.status === 409 || error?.status === 404) {
        queryClient.invalidateQueries({ queryKey: adminSocialKeys.postsGroup() })
        queryClient.invalidateQueries({ queryKey: adminSocialKeys.postDetail(postId) })
      }
    },
  })
}

export function useAdminDeleteSocialCommentMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ commentId, reason }) => adminSocialApi.deleteComment(commentId, { reason }),
    retry: false,
    onSuccess: (_response, { postId }) => {
      const normalizedPostId = normalizePositiveId(postId)
      if (normalizedPostId) {
        queryClient.invalidateQueries({
          queryKey: ['admin', 'social', 'post-comments', normalizedPostId],
        })
        queryClient.invalidateQueries({ queryKey: adminSocialKeys.postDetail(normalizedPostId) })
        queryClient.invalidateQueries({ queryKey: socialKeys.detail(normalizedPostId) })
      } else {
        queryClient.invalidateQueries({ queryKey: adminSocialKeys.postCommentsGroup() })
        queryClient.invalidateQueries({ queryKey: adminSocialKeys.postDetailGroup() })
      }
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.postsGroup() })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.reportsGroup() })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.logsGroup() })
      queryClient.invalidateQueries({ queryKey: socialCommentKeys.all })
    },
    onError: (error, { postId }) => {
      if (error?.status === 409 || error?.status === 404) {
        const normalizedPostId = normalizePositiveId(postId)
        if (normalizedPostId) {
          queryClient.invalidateQueries({
            queryKey: ['admin', 'social', 'post-comments', normalizedPostId],
          })
          queryClient.invalidateQueries({ queryKey: adminSocialKeys.postDetail(normalizedPostId) })
        }
      }
    },
  })
}

export function useAdminUpdateSocialPostPinMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ postId, pinned, priorityUntil, clearPriorityUntil, reason }) =>
      adminSocialApi.updatePostPin(postId, {
        pinned,
        priorityUntil,
        clearPriorityUntil,
        reason,
      }),
    retry: false,
    onSuccess: (_response, { postId }) => {
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.postsGroup() })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.postDetail(postId) })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.logsGroup() })
      queryClient.invalidateQueries({ queryKey: socialKeys.feeds() })
    },
  })
}

export function useAdminUpdateSocialPostPriorityMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ postId, pinned, priorityLevel, priorityUntil, clearPriorityUntil, reason }) =>
      adminSocialApi.updatePostPriority(postId, {
        pinned,
        priorityLevel,
        priorityUntil,
        clearPriorityUntil,
        reason,
      }),
    retry: false,
    onSuccess: (_response, { postId }) => {
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.postsGroup() })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.postDetail(postId) })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.logsGroup() })
      queryClient.invalidateQueries({ queryKey: socialKeys.feeds() })
    },
  })
}

export function useAdminResetSocialPostPriorityMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ postId, reason }) => adminSocialApi.resetPostPriority(postId, { reason }),
    retry: false,
    onSuccess: (_response, { postId }) => {
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.postsGroup() })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.postDetail(postId) })
      queryClient.invalidateQueries({ queryKey: adminSocialKeys.logsGroup() })
      queryClient.invalidateQueries({ queryKey: socialKeys.feeds() })
    },
  })
}
