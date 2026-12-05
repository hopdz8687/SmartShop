import { useState } from 'react'
import { motion, useReducedMotion } from 'framer-motion'
import { SocialPostHeader } from '@/features/social/components/SocialPostHeader'
import { SocialPostMediaGrid } from '@/features/social/components/SocialPostMediaGrid'
import { SocialProductTags } from '@/features/social/components/SocialProductTags'
import { SocialReactionBar } from '@/features/social/components/SocialReactionBar'

const CONTENT_COLLAPSE_THRESHOLD = 320

export function SocialPostCard({
  post,
  currentUserId = null,
  isAuthenticated = false,
  showStatusBadge = false,
  expandContentByDefault = false,
  isReacting = false,
  isSharing = false,
  onAuthorClick,
  onRequireAuth,
  onReact,
  onShare,
  onCommentClick,
  onReportPost,
  onDeletePost,
}) {
  const [expanded, setExpanded] = useState(expandContentByDefault)
  const shouldReduceMotion = useReducedMotion()

  const content = post?.content || ''
  const shouldTruncate = !expanded && content.length > CONTENT_COLLAPSE_THRESHOLD
  const displayContent = shouldTruncate
    ? `${content.slice(0, CONTENT_COLLAPSE_THRESHOLD).trimEnd()}...`
    : content

  const isOwner =
    Boolean(currentUserId) &&
    Boolean(post?.author?.id) &&
    String(currentUserId) === String(post.author.id)

  return (
    <motion.article
      initial={shouldReduceMotion ? false : { opacity: 0, y: 10 }}
      animate={{ opacity: 1, y: 0 }}
      transition={shouldReduceMotion ? { duration: 0 } : { duration: 0.2, ease: 'easeOut' }}
      className="rounded-2xl border border-border bg-card p-4 text-card-foreground shadow-xs transition-shadow duration-200 hover:shadow-md sm:p-5"
    >
      <SocialPostHeader
        post={post}
        showStatusBadge={showStatusBadge}
        isOwner={isOwner}
        isAuthenticated={isAuthenticated}
        onAuthorClick={onAuthorClick}
        onReportPost={onReportPost}
        onDeletePost={onDeletePost}
      />

      {content && (
        <div className="mt-3.5 text-sm leading-relaxed text-foreground sm:text-[15px]">
          <p className="whitespace-pre-line break-words">{displayContent}</p>
          {content.length > CONTENT_COLLAPSE_THRESHOLD && !expandContentByDefault && (
            <button
              type="button"
              onClick={() => setExpanded((prev) => !prev)}
              className="mt-1 cursor-pointer text-xs font-semibold text-primary hover:underline"
            >
              {expanded ? 'Thu gọn' : 'Xem thêm'}
            </button>
          )}
        </div>
      )}

      <SocialPostMediaGrid media={post?.media || []} />
      <SocialProductTags products={post?.products || []} />

      <SocialReactionBar
        post={post}
        isAuthenticated={isAuthenticated}
        isReacting={isReacting}
        isSharing={isSharing}
        onRequireAuth={onRequireAuth}
        onReact={onReact}
        onShare={onShare}
        commentLinkTo={`/feed/posts/${post.id}`}
        onCommentClick={onCommentClick}
      />
    </motion.article>
  )
}
