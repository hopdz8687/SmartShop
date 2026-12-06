import {
  keepPreviousData,
  useInfiniteQuery,
  useMutation,
  useQuery,
  useQueryClient,
} from '@tanstack/react-query'
import { videoApi } from '@/features/video/api/videoApi'

export const videoKeys = {
  all: ['videos'],
  feed: (size = 6) => ['videos', 'feed', size],
  detail: (videoId) => ['videos', 'detail', String(videoId)],
  myVideos: (page = 0, size = 12) => ['videos', 'me', page, size],
  userVideosGroup: (userId) => ['videos', 'user', String(userId)],
  userVideos: (userId, size = 12) => ['videos', 'user', String(userId), size],
  comments: (videoId, page = 0, size = 20, replyLimit = 2) => [
    'videos',
    'comments',
    String(videoId),
    page,
    size,
    replyLimit,
  ],
  commentRepliesGroup: (videoId, commentId) => [
    'videos',
    'comment-replies',
    String(videoId),
    String(commentId),
  ],
  commentReplies: (videoId, commentId, size = 10) => [
    'videos',
    'comment-replies',
    String(videoId),
    String(commentId),
    size,
  ],
}

export function useVideoFeed({ size = 6 } = {}) {
  return useInfiniteQuery({
    queryKey: videoKeys.feed(size),
    queryFn: async ({ pageParam }) => {
      const res = await videoApi.getFeed({ cursor: pageParam, size })
      return res.data
    },
    initialPageParam: null,
    getNextPageParam: (lastPage) => (lastPage?.hasNext ? lastPage.nextCursor : undefined),
  })
}

export function useVideoDetail(videoId) {
  return useQuery({
    queryKey: videoKeys.detail(videoId),
    queryFn: async () => {
      const res = await videoApi.getVideoDetail(videoId)
      return res.data
    },
    enabled: Boolean(videoId),
  })
}

export function useMyVideosQuery({ page = 0, size = 12 } = {}) {
  return useQuery({
    queryKey: videoKeys.myVideos(page, size),
    queryFn: async () => {
      const res = await videoApi.getMyVideos({ page, size })
      return res.data
    },
    placeholderData: keepPreviousData,
  })
}

export function usePublicUserVideosInfiniteQuery(userId, { size = 12 } = {}) {
  const numericId = Number(userId)
  const isValidId = Number.isInteger(numericId) && numericId > 0

  return useInfiniteQuery({
    queryKey: videoKeys.userVideos(userId, size),
    queryFn: async ({ pageParam }) => {
      const res = await videoApi.getUserVideos(numericId, {
        page: pageParam,
        size,
      })
      return res.data
    },
    initialPageParam: 0,
    getNextPageParam: (lastPage) => {
      if (!lastPage || lastPage.last) return undefined
      return Number(lastPage.number ?? 0) + 1
    },
    enabled: isValidId,
  })
}

export function useVideoCommentsQuery(
  videoId,
  { page = 0, size = 20, replyLimit = 2, enabled = true } = {},
) {
  return useQuery({
    queryKey: videoKeys.comments(videoId, page, size, replyLimit),
    queryFn: async () => {
      const res = await videoApi.getComments(videoId, { page, size, replyLimit })
      return res.data
    },
    enabled: Boolean(videoId) && enabled,
    placeholderData: keepPreviousData,
  })
}

export function useVideoCommentRepliesInfiniteQuery(
  videoId,
  commentId,
  { size = 10, enabled = false } = {},
) {
  return useInfiniteQuery({
    queryKey: videoKeys.commentReplies(videoId, commentId, size),
    queryFn: async ({ pageParam }) => {
      const res = await videoApi.getCommentReplies(videoId, commentId, {
        page: pageParam,
        size,
      })
      return res.data
    },
    initialPageParam: 0,
    getNextPageParam: (lastPage) => {
      if (!lastPage || lastPage.last) return undefined
      return Number(lastPage.number ?? 0) + 1
    },
    enabled: Boolean(videoId) && Boolean(commentId) && enabled,
  })
}

function patchVideoInCaches(queryClient, videoId, updater) {
  queryClient.setQueriesData({ queryKey: ['videos', 'feed'] }, (old) => {
    if (!old?.pages) return old
    return {
      ...old,
      pages: old.pages.map((page) => ({
        ...page,
        items: (page.items || []).map((item) =>
          String(item.id) === String(videoId) ? updater(item) : item,
        ),
      })),
    }
  })

  queryClient.setQueryData(videoKeys.detail(videoId), (old) => {
    if (!old) return old
    return updater(old)
  })
}

export function useToggleLikeMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async ({ videoId, currentlyLiked }) => {
      const res = currentlyLiked
        ? await videoApi.unlikeVideo(videoId)
        : await videoApi.likeVideo(videoId)
      return res.data
    },
    onMutate: async ({ videoId, currentlyLiked }) => {
      await queryClient.cancelQueries({ queryKey: ['videos', 'feed'] })
      await queryClient.cancelQueries({ queryKey: videoKeys.detail(videoId) })

      const prevFeeds = queryClient.getQueriesData({ queryKey: ['videos', 'feed'] })
      const prevDetail = queryClient.getQueryData(videoKeys.detail(videoId))

      patchVideoInCaches(queryClient, videoId, (item) => ({
        ...item,
        likedByMe: !currentlyLiked,
        likeCount: Math.max(0, (item.likeCount || 0) + (currentlyLiked ? -1 : 1)),
      }))

      return { prevFeeds, prevDetail }
    },
    onError: (_err, { videoId }, context) => {
      if (context?.prevFeeds) {
        for (const [key, data] of context.prevFeeds) {
          queryClient.setQueryData(key, data)
        }
      }
      if (context?.prevDetail !== undefined) {
        queryClient.setQueryData(videoKeys.detail(videoId), context.prevDetail)
      }
    },
    onSuccess: (data, { videoId }) => {
      if (!data) return
      patchVideoInCaches(queryClient, videoId, (item) => ({
        ...item,
        likedByMe: Boolean(data.likedByMe),
        likeCount: data.likeCount ?? item.likeCount,
      }))
    },
  })
}

function patchVideoCommentInCaches(queryClient, videoId, commentId, updater) {
  const targetId = String(commentId)

  queryClient.setQueriesData({ queryKey: ['videos', 'comments', String(videoId)] }, (old) => {
    if (!old?.content) return old
    let changed = false
    const nextContent = old.content.map((item) => {
      let nextItem = item
      if (String(item.id) === targetId) {
        changed = true
        nextItem = updater(item)
      }
      if (Array.isArray(nextItem.replies) && nextItem.replies.length > 0) {
        let repliesChanged = false
        const nextReplies = nextItem.replies.map((reply) => {
          if (String(reply.id) === targetId) {
            repliesChanged = true
            changed = true
            return updater(reply)
          }
          return reply
        })
        if (repliesChanged) {
          nextItem = { ...nextItem, replies: nextReplies }
        }
      }
      return nextItem
    })
    return changed ? { ...old, content: nextContent } : old
  })

  queryClient.setQueriesData(
    { queryKey: ['videos', 'comment-replies', String(videoId)] },
    (old) => {
      if (!old?.pages) return old
      let changed = false
      const nextPages = old.pages.map((page) => {
        const content = page?.content || []
        let pageChanged = false
        const nextContent = content.map((reply) => {
          if (String(reply.id) === targetId) {
            pageChanged = true
            changed = true
            return updater(reply)
          }
          return reply
        })
        return pageChanged ? { ...page, content: nextContent } : page
      })
      return changed ? { ...old, pages: nextPages } : old
    },
  )
}

export function useToggleVideoCommentLikeMutation(videoId) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async ({ commentId, currentlyLiked }) => {
      const res = currentlyLiked
        ? await videoApi.unlikeComment(videoId, commentId)
        : await videoApi.likeComment(videoId, commentId)
      return res.data
    },
    onMutate: async ({ commentId, currentlyLiked }) => {
      await queryClient.cancelQueries({ queryKey: ['videos', 'comments', String(videoId)] })
      await queryClient.cancelQueries({ queryKey: ['videos', 'comment-replies', String(videoId)] })

      const prevComments = queryClient.getQueriesData({
        queryKey: ['videos', 'comments', String(videoId)],
      })
      const prevReplies = queryClient.getQueriesData({
        queryKey: ['videos', 'comment-replies', String(videoId)],
      })

      patchVideoCommentInCaches(queryClient, videoId, commentId, (item) => ({
        ...item,
        likedByMe: !currentlyLiked,
        likeCount: Math.max(0, Number(item.likeCount ?? 0) + (currentlyLiked ? -1 : 1)),
      }))

      return { prevComments, prevReplies }
    },
    onError: (_err, _vars, context) => {
      if (context?.prevComments) {
        for (const [key, data] of context.prevComments) {
          queryClient.setQueryData(key, data)
        }
      }
      if (context?.prevReplies) {
        for (const [key, data] of context.prevReplies) {
          queryClient.setQueryData(key, data)
        }
      }
    },
    onSuccess: (data, { commentId }) => {
      if (!data) return
      patchVideoCommentInCaches(queryClient, videoId, commentId, (item) => ({
        ...item,
        likedByMe: Boolean(data.likedByMe),
        likeCount: Math.max(0, Number(data.likeCount ?? item.likeCount ?? 0)),
      }))
    },
  })
}

export function useCreateCommentMutation(videoId) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async (payload) => {
      const res = await videoApi.createComment(videoId, payload)
      return res.data
    },
    onSuccess: (_data, variables) => {
      queryClient.invalidateQueries({ queryKey: ['videos', 'comments', String(videoId)] })
      const parentCommentId =
        typeof variables === 'object' ? variables?.parentCommentId : null
      if (parentCommentId != null) {
        queryClient.invalidateQueries({
          queryKey: videoKeys.commentRepliesGroup(videoId, parentCommentId),
        })
      }
      patchVideoInCaches(queryClient, videoId, (item) => ({
        ...item,
        commentCount: (item.commentCount || 0) + 1,
      }))
    },
  })
}

export function useDeleteCommentMutation(videoId) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async (arg) => {
      const commentId = typeof arg === 'object' ? arg.commentId : arg
      const res = await videoApi.deleteComment(videoId, commentId)
      return res.data
    },
    onSuccess: (_data, arg) => {
      const deletedCount = typeof arg === 'object' ? Math.max(1, Number(arg.deletedCount || 1)) : 1
      queryClient.invalidateQueries({ queryKey: ['videos', 'comments', String(videoId)] })
      queryClient.invalidateQueries({ queryKey: ['videos', 'comment-replies', String(videoId)] })
      patchVideoInCaches(queryClient, videoId, (item) => ({
        ...item,
        commentCount: Math.max(0, (item.commentCount || 0) - deletedCount),
      }))
    },
  })
}

export function useDeleteVideoMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async (videoId) => {
      const res = await videoApi.deleteVideo(videoId)
      return res.data
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: videoKeys.all })
      queryClient.invalidateQueries({ queryKey: ['profile', 'detail'] })
    },
  })
}

export function usePublishVideoMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async ({ mediaId, caption, productId }) => {
      const res = await videoApi.publishVideo({ mediaId, caption, productId })
      return res.data
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: videoKeys.all })
      queryClient.invalidateQueries({ queryKey: ['profile', 'detail'] })
    },
  })
}
