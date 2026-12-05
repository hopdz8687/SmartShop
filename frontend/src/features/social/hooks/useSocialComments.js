import {
  useInfiniteQuery,
  useMutation,
  useQueryClient,
} from '@tanstack/react-query'
import { socialApi } from '@/features/social/api/socialApi'
import { socialKeys } from '@/features/social/hooks/useSocialFeed'

function normalizeCommentId(value) {
  if (value === null || value === undefined || value === '') return null
  return String(value)
}

function shouldRetryCommentQuery(failureCount, error) {
  const status = error?.status
  if (status && status >= 400 && status < 500) {
    return false
  }
  return failureCount < 1
}

export const socialCommentKeys = {
  all: ['social', 'comments'],
  rootsGroup: () => ['social', 'comments', 'roots'],
  rootsList: (postId) => [
    'social',
    'comments',
    'roots',
    normalizeCommentId(postId) || 'none',
  ],
  roots: (postId, { size = 10, replyLimit = 2 } = {}) => [
    'social',
    'comments',
    'roots',
    normalizeCommentId(postId) || 'none',
    size,
    replyLimit,
  ],
  repliesGroup: () => ['social', 'comments', 'replies'],
  repliesList: (commentId) => [
    'social',
    'comments',
    'replies',
    normalizeCommentId(commentId) || 'none',
  ],
  replies: (commentId, { size = 10 } = {}) => [
    'social',
    'comments',
    'replies',
    normalizeCommentId(commentId) || 'none',
    size,
  ],
}

export function flattenCommentPages(data) {
  if (!data?.pages?.length) return []
  const seenIds = new Set()
  const result = []

  for (const page of data.pages) {
    for (const comment of page?.content || []) {
      const key = normalizeCommentId(comment?.id)
      if (!key || seenIds.has(key)) continue
      seenIds.add(key)
      result.push(comment)
    }
  }

  return result
}

function patchCommentNodeRecursively(node, targetId, updatedNode) {
  if (!node) return node
  const isTarget = normalizeCommentId(node.id) === targetId
  const existingReplies = Array.isArray(node.replies) ? node.replies : []

  let nextReplies = existingReplies
  let repliesChanged = false
  if (existingReplies.length > 0) {
    nextReplies = existingReplies.map((reply) => {
      const patchedReply = patchCommentNodeRecursively(reply, targetId, updatedNode)
      if (patchedReply !== reply) {
        repliesChanged = true
      }
      return patchedReply
    })
  }

  if (!isTarget && !repliesChanged) {
    return node
  }

  if (!isTarget) {
    return {
      ...node,
      replies: nextReplies,
    }
  }

  // Backend updateComment returns replies: []; preserve existing replies in cache.
  const nextDirectReplyCount =
    updatedNode.directReplyCount ?? node.directReplyCount ?? 0

  return {
    ...node,
    content: updatedNode.content ?? node.content,
    editedAt: updatedNode.editedAt ?? node.editedAt,
    myReaction:
      updatedNode.myReaction !== undefined ? updatedNode.myReaction : node.myReaction,
    reactionCount:
      updatedNode.reactionCount !== undefined ? updatedNode.reactionCount : node.reactionCount,
    reactionBreakdown:
      updatedNode.reactionBreakdown !== undefined
        ? updatedNode.reactionBreakdown
        : node.reactionBreakdown,
    media: updatedNode.media !== undefined ? updatedNode.media : node.media,
    directReplyCount: nextDirectReplyCount,
    hasMoreReplies: Number(nextDirectReplyCount) > nextReplies.length,
    replies: nextReplies,
  }
}

function updateCommentNodeRecursively(node, targetId, updater) {
  if (!node) return node
  const isTarget = normalizeCommentId(node.id) === targetId
  const existingReplies = Array.isArray(node.replies) ? node.replies : []

  let nextReplies = existingReplies
  let repliesChanged = false
  if (existingReplies.length > 0) {
    nextReplies = existingReplies.map((reply) => {
      const patchedReply = updateCommentNodeRecursively(reply, targetId, updater)
      if (patchedReply !== reply) {
        repliesChanged = true
      }
      return patchedReply
    })
  }

  if (!isTarget && !repliesChanged) {
    return node
  }

  const nextNode = isTarget ? updater(node) : node
  return repliesChanged ? { ...nextNode, replies: nextReplies } : nextNode
}

function updateCommentInCaches(queryClient, commentId, updater) {
  const targetId = normalizeCommentId(commentId)
  if (!targetId) return

  queryClient.setQueriesData({ queryKey: socialCommentKeys.all }, (oldData) => {
    if (!oldData?.pages) return oldData

    let pagesChanged = false
    const nextPages = oldData.pages.map((page) => {
      if (!Array.isArray(page?.content)) return page
      let contentChanged = false
      const nextContent = page.content.map((item) => {
        const patched = updateCommentNodeRecursively(item, targetId, updater)
        if (patched !== item) {
          contentChanged = true
        }
        return patched
      })
      if (!contentChanged) return page
      pagesChanged = true
      return {
        ...page,
        content: nextContent,
      }
    })

    return pagesChanged ? { ...oldData, pages: nextPages } : oldData
  })
}

function patchCommentInCaches(queryClient, commentId, updatedNode) {
  const targetId = normalizeCommentId(commentId)
  if (!targetId || !updatedNode) return

  queryClient.setQueriesData({ queryKey: socialCommentKeys.all }, (oldData) => {
    if (!oldData?.pages) return oldData

    let pagesChanged = false
    const nextPages = oldData.pages.map((page) => {
      if (!Array.isArray(page?.content)) return page
      let contentChanged = false
      const nextContent = page.content.map((item) => {
        const patched = patchCommentNodeRecursively(item, targetId, updatedNode)
        if (patched !== item) {
          contentChanged = true
        }
        return patched
      })
      if (!contentChanged) return page
      pagesChanged = true
      return {
        ...page,
        content: nextContent,
      }
    })

    return pagesChanged ? { ...oldData, pages: nextPages } : oldData
  })
}

export function useRootCommentsInfiniteQuery(
  postId,
  { size = 10, replyLimit = 2, enabled = true } = {},
) {
  const normalizedPostId = normalizeCommentId(postId)

  return useInfiniteQuery({
    queryKey: socialCommentKeys.roots(normalizedPostId, { size, replyLimit }),
    queryFn: async ({ pageParam }) => {
      const res = await socialApi.getRootComments(normalizedPostId, {
        page: pageParam,
        size,
        replyLimit,
      })
      return res.data
    },
    enabled: Boolean(normalizedPostId) && Boolean(enabled),
    initialPageParam: 0,
    getNextPageParam: (lastPage) => {
      if (!lastPage || lastPage.last) return undefined
      return Number(lastPage.number ?? 0) + 1
    },
    retry: shouldRetryCommentQuery,
  })
}

export function useCommentRepliesInfiniteQuery(
  commentId,
  { size = 10, enabled = false } = {},
) {
  const normalizedCommentId = normalizeCommentId(commentId)

  return useInfiniteQuery({
    queryKey: socialCommentKeys.replies(normalizedCommentId, { size }),
    queryFn: async ({ pageParam }) => {
      const res = await socialApi.getCommentReplies(normalizedCommentId, {
        page: pageParam,
        size,
      })
      return res.data
    },
    enabled: Boolean(normalizedCommentId) && Boolean(enabled),
    initialPageParam: 0,
    getNextPageParam: (lastPage) => {
      if (!lastPage || lastPage.last) return undefined
      return Number(lastPage.number ?? 0) + 1
    },
    retry: shouldRetryCommentQuery,
  })
}

export function useCreateSocialCommentMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ postId, content, parentCommentId = null, mediaIds = [] }) =>
      socialApi.createComment(postId, { content, parentCommentId, mediaIds }),
    onSuccess: (_response, { postId, parentCommentId = null }) => {
      const normalizedPostId = normalizeCommentId(postId)
      const normalizedParentId = normalizeCommentId(parentCommentId)

      if (normalizedPostId) {
        queryClient.invalidateQueries({
          queryKey: socialCommentKeys.rootsList(normalizedPostId),
        })
        queryClient.invalidateQueries({
          queryKey: socialKeys.detail(normalizedPostId),
        })
      }

      if (normalizedParentId) {
        queryClient.invalidateQueries({
          queryKey: socialCommentKeys.repliesList(normalizedParentId),
        })
      }

      queryClient.invalidateQueries({ queryKey: socialKeys.feeds() })
      queryClient.invalidateQueries({ queryKey: socialKeys.myPostsList() })
    },
  })
}

export function useUpdateSocialCommentMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ commentId, content }) =>
      socialApi.updateComment(commentId, { content }),
    onSuccess: (response, { commentId, postId, parentCommentId = null }) => {
      const updatedNode = response?.data
      if (updatedNode) {
        patchCommentInCaches(queryClient, commentId, updatedNode)
      }

      const normalizedPostId = normalizeCommentId(postId ?? updatedNode?.postId)
      const normalizedParentId = normalizeCommentId(
        parentCommentId ?? updatedNode?.parentCommentId,
      )

      if (normalizedPostId) {
        queryClient.invalidateQueries({
          queryKey: socialCommentKeys.rootsList(normalizedPostId),
        })
      }

      if (normalizedParentId) {
        queryClient.invalidateQueries({
          queryKey: socialCommentKeys.repliesList(normalizedParentId),
        })
      }
    },
  })
}

export function useDeleteSocialCommentMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ commentId }) => socialApi.deleteComment(commentId),
    onSuccess: (_response, { postId, parentCommentId = null }) => {
      const normalizedPostId = normalizeCommentId(postId)
      const normalizedParentId = normalizeCommentId(parentCommentId)

      if (normalizedPostId) {
        queryClient.invalidateQueries({
          queryKey: socialCommentKeys.rootsList(normalizedPostId),
        })
        queryClient.invalidateQueries({
          queryKey: socialKeys.detail(normalizedPostId),
        })
      } else {
        queryClient.invalidateQueries({
          queryKey: socialCommentKeys.rootsGroup(),
        })
      }

      // Deleting a comment removes its entire descendant subtree, so invalidate cached reply threads.
      if (normalizedParentId) {
        queryClient.invalidateQueries({
          queryKey: socialCommentKeys.repliesList(normalizedParentId),
        })
      }
      queryClient.invalidateQueries({
        queryKey: socialCommentKeys.repliesGroup(),
      })

      queryClient.invalidateQueries({ queryKey: socialKeys.feeds() })
      queryClient.invalidateQueries({ queryKey: socialKeys.myPostsList() })
    },
  })
}

export function useToggleSocialCommentReactionMutation() {
  const queryClient = useQueryClient()

  return useMutation({
    mutationFn: ({ commentId, reactionType, currentReaction }) => {
      if (!reactionType || reactionType === currentReaction) {
        return socialApi.deleteCommentReaction(commentId)
      }
      return socialApi.putCommentReaction(commentId, reactionType)
    },
    onMutate: async ({ commentId, reactionType, currentReaction }) => {
      await queryClient.cancelQueries({ queryKey: socialCommentKeys.all })

      const previousQueries = queryClient.getQueriesData({
        queryKey: socialCommentKeys.all,
      })

      const isRemoving = !reactionType || reactionType === currentReaction
      const nextReaction = isRemoving ? null : reactionType

      updateCommentInCaches(queryClient, commentId, (comment) => {
        const prevCount = Number(comment.reactionCount || 0)
        const prevReaction = comment.myReaction || null
        const nextBreakdown = { ...(comment.reactionBreakdown || {}) }

        if (prevReaction && nextBreakdown[prevReaction] != null) {
          nextBreakdown[prevReaction] = Math.max(0, Number(nextBreakdown[prevReaction]) - 1)
          if (nextBreakdown[prevReaction] === 0) {
            delete nextBreakdown[prevReaction]
          }
        }
        if (nextReaction) {
          nextBreakdown[nextReaction] = Number(nextBreakdown[nextReaction] || 0) + 1
        }

        let nextCount = prevCount
        if (isRemoving && prevReaction) {
          nextCount = Math.max(0, prevCount - 1)
        } else if (!isRemoving && !prevReaction) {
          nextCount = prevCount + 1
        }

        return {
          ...comment,
          myReaction: nextReaction,
          reactionCount: nextCount,
          reactionBreakdown: nextBreakdown,
        }
      })

      return { previousQueries }
    },
    onError: (_err, _vars, context) => {
      if (context?.previousQueries) {
        for (const [key, data] of context.previousQueries) {
          queryClient.setQueryData(key, data)
        }
      }
    },
    onSuccess: (response, { commentId }) => {
      const summary = response?.data
      if (!summary) return
      updateCommentInCaches(queryClient, commentId, (comment) => ({
        ...comment,
        myReaction: summary.myReaction ?? null,
        reactionCount: summary.reactionCount ?? comment.reactionCount ?? 0,
        reactionBreakdown: summary.reactionBreakdown ?? comment.reactionBreakdown ?? {},
      }))
    },
  })
}

export function useCreateSocialReportMutation() {
  return useMutation({
    mutationFn: ({ targetType, targetId, reasonCode, reasonDetail }) =>
      socialApi.createReport({
        targetType,
        targetId,
        reasonCode,
        reasonDetail,
      }),
  })
}
