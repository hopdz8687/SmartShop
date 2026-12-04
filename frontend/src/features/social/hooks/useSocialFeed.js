import {
  keepPreviousData,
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
  myPosts: ({ page = 0, size = 10 } = {}) => ['social', 'my-posts', page, size],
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

export function useMySocialPostsQuery({ page = 0, size = 10 } = {}) {
  return useQuery({
    queryKey: socialKeys.myPosts({ page, size }),
    queryFn: async () => {
      const res = await socialApi.getMyPosts({ page, size })
      return res.data
    },
    placeholderData: keepPreviousData,
  })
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
    if (!old?.content) return old
    return {
      ...old,
      content: old.content.map((item) =>
        String(item.id) === targetId ? updater(item) : item,
      ),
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
      await queryClient.cancelQueries({ queryKey: socialKeys.all })

      const feedSnapshots = queryClient.getQueriesData({ queryKey: socialKeys.feeds() })
      const myPostsSnapshots = queryClient.getQueriesData({ queryKey: socialKeys.myPostsList() })
      const detailSnapshot = queryClient.getQueryData(socialKeys.detail(postId))

      patchPostInCaches(queryClient, postId, (post) =>
        applyOptimisticReaction(post, reactionType),
      )

      return { postId, feedSnapshots, myPostsSnapshots, detailSnapshot }
    },
    onError: (_err, _vars, context) => {
      if (!context) return
      for (const [key, data] of context.feedSnapshots || []) {
        queryClient.setQueryData(key, data)
      }
      for (const [key, data] of context.myPostsSnapshots || []) {
        queryClient.setQueryData(key, data)
      }
      if (context.detailSnapshot !== undefined) {
        queryClient.setQueryData(socialKeys.detail(context.postId), context.detailSnapshot)
      }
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
