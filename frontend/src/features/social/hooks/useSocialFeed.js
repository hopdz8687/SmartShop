import {
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { socialApi } from '@/features/social/api/socialApi'

export const socialKeys = {
  all: ['social'],
  feeds: () => ['social', 'feed'],
  feed: ({ sort = 'RANKED', size = 10, authorUserId = null } = {}) => [
    'social',
    'feed',
    sort,
    size,
    authorUserId ? String(authorUserId) : 'all',
  ],
  detail: (postId) => ['social', 'post', String(postId)],
  myPostsList: () => ['social', 'my-posts'],
  myPosts: ({ size = 20 } = {}) => ['social', 'my-posts', size],
}

export function flattenSocialFeedPages(data) {
  if (!data?.pages?.length) return []
  const seenIds = new Set()
  const result = []
  for (const page of data.pages) {
    for (const post of page?.content || []) {
      const key = String(post.id)
      if (!seenIds.has(key)) {
        seenIds.add(key)
        result.push(post)
      }
    }
  }
  return result
}

export function useSocialFeedInfiniteQuery({ sort = 'RANKED', size = 10, authorUserId = null } = {}) {
  return useInfiniteQuery({
    queryKey: socialKeys.feed({ sort, size, authorUserId }),
    queryFn: async ({ pageParam }) => {
      const res = await socialApi.getFeed({
        page: pageParam,
        size,
        sort,
        authorUserId: authorUserId || undefined,
      })
      return res.data
    },
    initialPageParam: 0,
    getNextPageParam: (lastPage) => {
      if (!lastPage || lastPage.last) return undefined
      return Number(lastPage.number ?? 0) + 1
    },
  })
}

export function useSocialPostDetailQuery(postId) {
  return useQuery({
    queryKey: socialKeys.detail(postId),
    queryFn: async () => {
      const res = await socialApi.getPostDetail(postId)
      return res.data
    },
    enabled: Boolean(postId),
    retry: (failureCount, error) => error?.status !== 404 && failureCount < 1,
  })
}

export function useMySocialPostsInfiniteQuery({ size = 20 } = {}) {
  return useInfiniteQuery({
    queryKey: socialKeys.myPosts({ size }),
    queryFn: async ({ pageParam }) => {
      const res = await socialApi.getMyPosts({ page: pageParam, size })
      return res.data
    },
    initialPageParam: 0,
    getNextPageParam: (lastPage) => {
      if (!lastPage || lastPage.last) return undefined
      return Number(lastPage.number ?? 0) + 1
    },
  })
}

function findPostInCaches(queryClient, postId) {
  const targetId = String(postId)
  const detail = queryClient.getQueryData(socialKeys.detail(postId))
  if (detail) return detail

  for (const [, data] of queryClient.getQueriesData({ queryKey: socialKeys.feeds() })) {
    for (const page of data?.pages || []) {
      const found = (page?.content || []).find((item) => String(item.id) === targetId)
      if (found) return found
    }
  }

  for (const [, data] of queryClient.getQueriesData({ queryKey: socialKeys.myPostsList() })) {
    for (const page of data?.pages || []) {
      const found = (page?.content || []).find((item) => String(item.id) === targetId)
      if (found) return found
    }
  }

  return null
}

function patchPostInCaches(queryClient, postId, updater) {
  const targetId = String(postId)

  queryClient.setQueriesData({ queryKey: socialKeys.feeds() }, (old) => {
    if (!old?.pages) return old
    return {
      ...old,
      pages: old.pages.map((page) => ({
        ...page,
        content: (page.content || []).map((item) =>
          String(item.id) === targetId ? updater(item) : item,
        ),
      })),
    }
  })

  queryClient.setQueriesData({ queryKey: socialKeys.myPostsList() }, (old) => {
    if (!old?.pages) return old
    return {
      ...old,
      pages: old.pages.map((page) => ({
        ...page,
        content: (page.content || []).map((item) =>
          String(item.id) === targetId ? updater(item) : item,
        ),
      })),
    }
  })

  queryClient.setQueryData(socialKeys.detail(postId), (old) => {
    if (!old) return old
    return updater(old)
  })
}

function applyOptimisticReaction(post, nextReactionType) {
  const prevType = post.myReaction || null
  const isUnreact = !nextReactionType || nextReactionType === prevType
  const targetType = isUnreact ? null : nextReactionType

  const nextBreakdown = { ...(post.reactionBreakdown || {}) }
  let nextCount = Number(post.reactionCount ?? 0)

  if (prevType) {
    const prevTypeCount = Number(nextBreakdown[prevType] ?? 0)
    if (prevTypeCount <= 1) {
      delete nextBreakdown[prevType]
    } else {
      nextBreakdown[prevType] = prevTypeCount - 1
    }
    nextCount = Math.max(0, nextCount - 1)
  }

  if (targetType) {
    nextBreakdown[targetType] = Number(nextBreakdown[targetType] ?? 0) + 1
    nextCount += 1
  }

  return {
    ...post,
    myReaction: targetType,
    reactionCount: Math.max(0, nextCount),
    reactionBreakdown: nextBreakdown,
  }
}

export function useToggleSocialReactionMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async ({ postId, reactionType, currentReaction }) => {
      const shouldDelete = !reactionType || reactionType === currentReaction
      if (shouldDelete) {
        return socialApi.deleteReaction(postId)
      }
      return socialApi.putReaction(postId, reactionType)
    },
    onMutate: async ({ postId, reactionType }) => {
      await queryClient.cancelQueries({ queryKey: socialKeys.detail(postId) })

      // Isolate snapshot per postId so concurrent mutations on other posts never clobber each other on rollback.
      const existing = findPostInCaches(queryClient, postId)
      const prevReactionState = existing
        ? {
            myReaction: existing.myReaction ?? null,
            reactionCount: Math.max(0, Number(existing.reactionCount ?? 0)),
            reactionBreakdown: { ...(existing.reactionBreakdown || {}) },
          }
        : null

      patchPostInCaches(queryClient, postId, (post) =>
        applyOptimisticReaction(post, reactionType),
      )

      return { postId, prevReactionState }
    },
    onError: (_err, _vars, context) => {
      if (!context?.prevReactionState) return
      patchPostInCaches(queryClient, context.postId, (post) => ({
        ...post,
        myReaction: context.prevReactionState.myReaction,
        reactionCount: context.prevReactionState.reactionCount,
        reactionBreakdown: context.prevReactionState.reactionBreakdown,
      }))
    },
    onSuccess: (response, { postId }) => {
      const summary = response?.data
      if (!summary) return
      patchPostInCaches(queryClient, postId, (post) => ({
        ...post,
        myReaction: summary.myReaction ?? null,
        reactionCount: Math.max(0, Number(summary.reactionCount ?? post.reactionCount ?? 0)),
        reactionBreakdown: summary.reactionBreakdown ?? {},
      }))
    },
  })
}

export function useShareSocialPostMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async ({ postId }) => socialApi.sharePost(postId, { channel: 'INTERNAL_LINK' }),
    onSuccess: (response, { postId }) => {
      const shareData = response?.data
      if (!shareData) return
      patchPostInCaches(queryClient, postId, (post) => ({
        ...post,
        shareCount: Math.max(0, Number(shareData.shareCount ?? post.shareCount ?? 0)),
      }))
    },
  })
}

function normalizeEntityId(value) {
  if (value === null || value === undefined || value === '') return null
  return String(value).trim()
}

function getSocialPostAuthorId(post) {
  return normalizeEntityId(post?.author?.id ?? post?.author?.userId ?? post?.authorUserId)
}

export function useEditableSocialPostQuery(postId, currentUserId) {
  const queryClient = useQueryClient()
  const normalizedCurrentUserId = normalizeEntityId(currentUserId)

  return useQuery({
    queryKey: [
      'social',
      'editable-post',
      normalizeEntityId(postId) || 'none',
      normalizedCurrentUserId || 'anon',
    ],
    enabled: Boolean(normalizeEntityId(postId) && normalizedCurrentUserId),
    retry: false,
    queryFn: async () => {
      const targetId = normalizeEntityId(postId)
      const cached = findPostInCaches(queryClient, targetId)
      if (cached) {
        if (cached.status === 'DELETED') {
          throw {
            status: 410,
            message: 'Bài viết đã bị xóa và không thể chỉnh sửa.',
          }
        }
        const cachedAuthorId = getSocialPostAuthorId(cached)
        if (cachedAuthorId && cachedAuthorId === normalizedCurrentUserId) {
          return cached
        }
        // Do not deny from stale or incomplete feed/detail cache; verify via My Posts API below.
      }

      let page = 0
      const maxPages = 50
      while (page < maxPages) {
        const res = await socialApi.getMyPosts({ page, size: 20 })
        const pageData = res?.data
        const found = (pageData?.content || []).find(
          (item) => normalizeEntityId(item.id) === targetId,
        )
        if (found) {
          if (found.status === 'DELETED') {
            throw {
              status: 410,
              message: 'Bài viết đã bị xóa và không thể chỉnh sửa.',
            }
          }
          return found
        }
        if (!pageData || pageData.last) break
        page += 1
      }

      try {
        const detailRes = await socialApi.getPostDetail(targetId)
        const publicPost = detailRes?.data
        if (publicPost) {
          if (publicPost.status === 'DELETED') {
            throw {
              status: 410,
              message: 'Bài viết đã bị xóa và không thể chỉnh sửa.',
            }
          }
          const publicAuthorId = getSocialPostAuthorId(publicPost)
          if (publicAuthorId !== normalizedCurrentUserId) {
            throw {
              status: 403,
              message: 'Bạn không có quyền chỉnh sửa bài viết của người khác.',
            }
          }
          return publicPost
        }
      } catch (err) {
        if (err?.status === 403 || err?.status === 410) throw err
      }

      throw {
        status: 404,
        message: 'Không tìm thấy bài viết hoặc bạn không có quyền chỉnh sửa.',
      }
    },
  })
}

export function useCreateSocialPostMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (payload) => socialApi.createPost(payload),
    onSuccess: (response) => {
      const created = response?.data
      if (created?.id) {
        queryClient.setQueryData(socialKeys.detail(created.id), created)
      }
      queryClient.invalidateQueries({ queryKey: socialKeys.feeds() })
      queryClient.invalidateQueries({ queryKey: socialKeys.myPostsList() })
    },
  })
}

export function useUpdateSocialPostMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ postId, payload }) => socialApi.updatePost(postId, payload),
    onSuccess: (response, { postId }) => {
      const updated = response?.data
      if (updated?.id) {
        queryClient.setQueryData(socialKeys.detail(updated.id), updated)
        patchPostInCaches(queryClient, updated.id, () => updated)
      }
      queryClient.invalidateQueries({ queryKey: socialKeys.detail(postId) })
      queryClient.invalidateQueries({ queryKey: socialKeys.feeds() })
      queryClient.invalidateQueries({ queryKey: socialKeys.myPostsList() })
    },
  })
}

function removePostFromInfiniteCaches(queryClient, queryKeyPrefix, targetPostId) {
  queryClient.setQueriesData({ queryKey: queryKeyPrefix }, (oldData) => {
    if (!oldData?.pages?.length) return oldData
    let changed = false
    const nextPages = oldData.pages.map((page) => {
      const content = page?.content || []
      const filtered = content.filter((item) => String(item.id) !== targetPostId)
      if (filtered.length === content.length) return page
      changed = true
      return {
        ...page,
        content: filtered,
        totalElements:
          typeof page.totalElements === 'number'
            ? Math.max(0, page.totalElements - (content.length - filtered.length))
            : page.totalElements,
      }
    })
    return changed ? { ...oldData, pages: nextPages } : oldData
  })
}

export function useDeleteSocialPostMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: (postId) => socialApi.deletePost(postId),
    onSuccess: (_response, postId) => {
      const targetId = String(postId)
      removePostFromInfiniteCaches(queryClient, socialKeys.feeds(), targetId)
      removePostFromInfiniteCaches(queryClient, socialKeys.myPostsList(), targetId)
      queryClient.removeQueries({ queryKey: socialKeys.detail(postId), exact: true })
      queryClient.removeQueries({ queryKey: ['social', 'editable-post', targetId] })
      queryClient.invalidateQueries({ queryKey: socialKeys.feeds() })
      queryClient.invalidateQueries({ queryKey: socialKeys.myPostsList() })
    },
  })
}
