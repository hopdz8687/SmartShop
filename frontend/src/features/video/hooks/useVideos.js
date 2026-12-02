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
  comments: (videoId, page = 0, size = 20) => [
    'videos',
    'comments',
    String(videoId),
    page,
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

export function useVideoCommentsQuery(videoId, { page = 0, size = 20, enabled = true } = {}) {
  return useQuery({
    queryKey: videoKeys.comments(videoId, page, size),
    queryFn: async () => {
      const res = await videoApi.getComments(videoId, { page, size })
      return res.data
    },
    enabled: Boolean(videoId) && enabled,
    placeholderData: keepPreviousData,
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

export function useCreateCommentMutation(videoId) {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: async (content) => {
      const res = await videoApi.createComment(videoId, content)
      return res.data
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['videos', 'comments', String(videoId)] })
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
    mutationFn: async (commentId) => {
      const res = await videoApi.deleteComment(videoId, commentId)
      return res.data
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['videos', 'comments', String(videoId)] })
      patchVideoInCaches(queryClient, videoId, (item) => ({
        ...item,
        commentCount: Math.max(0, (item.commentCount || 0) - 1),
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
    },
  })
}
