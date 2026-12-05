package com.smartshop.modules.social.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.social.dto.CreateSocialCommentRequest;
import com.smartshop.modules.social.dto.SocialAuthorSummary;
import com.smartshop.modules.social.dto.SocialCommentNodeResponse;
import com.smartshop.modules.social.dto.SocialPostMediaItem;
import com.smartshop.modules.social.dto.UpdateSocialCommentRequest;
import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReactionType;
import com.smartshop.modules.social.repository.SocialCommentReactionRepository;
import com.smartshop.modules.social.repository.SocialCommentRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class SocialCommentService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_COMMENT_LENGTH = 2000;
    private static final int MAX_COMMENT_MEDIA = 2;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 20;
    private static final int DEFAULT_REPLY_LIMIT = 2;
    private static final int MAX_REPLY_LIMIT = 5;

    private final SocialCommentRepository socialCommentRepository;
    private final SocialPostRepository socialPostRepository;
    private final SocialCommentReactionRepository socialCommentReactionRepository;
    private final UserRepository userRepository;
    private final MediaLinkService mediaLinkService;
    private final MediaLinkRepository mediaLinkRepository;
    private final StorageProvider storageProvider;

    public SocialCommentService(
        SocialCommentRepository socialCommentRepository,
        SocialPostRepository socialPostRepository,
        SocialCommentReactionRepository socialCommentReactionRepository,
        UserRepository userRepository,
        MediaLinkService mediaLinkService,
        MediaLinkRepository mediaLinkRepository,
        StorageProvider storageProvider
    ) {
        this.socialCommentRepository = socialCommentRepository;
        this.socialPostRepository = socialPostRepository;
        this.socialCommentReactionRepository = socialCommentReactionRepository;
        this.userRepository = userRepository;
        this.mediaLinkService = mediaLinkService;
        this.mediaLinkRepository = mediaLinkRepository;
        this.storageProvider = storageProvider;
    }

    @Transactional
    public SocialCommentNodeResponse createComment(
        Long actorUserId,
        Long postId,
        CreateSocialCommentRequest request
    ) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        List<Long> mediaIds = validateRequestedMediaIds(request != null ? request.getMediaIds() : null);
        String normalizedContent = validateAndNormalizeContent(
            request != null ? request.getContent() : null,
            !mediaIds.isEmpty()
        );

        // Always lock social_posts first to coordinate tree writes and comment_count.
        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .filter(p -> p.getStatus() == SocialPostStatus.PUBLISHED && p.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        User author = userRepository.findById(actorUserId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        Long parentCommentId = request != null ? request.getParentCommentId() : null;
        Long rootCommentId = null;
        int depth = 0;

        if (parentCommentId != null) {
            SocialComment parent = socialCommentRepository.lockByIdForUpdate(parentCommentId)
                .filter(c -> c.getPost().getId().equals(postId) && c.getStatus() == SocialCommentStatus.VISIBLE)
                .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Parent comment not found"));

            rootCommentId = parent.getRootCommentId() != null ? parent.getRootCommentId() : parent.getId();
            depth = parent.getDepth() + 1;
        }

        SocialComment comment = SocialComment.builder()
            .post(post)
            .rootCommentId(rootCommentId)
            .parentCommentId(parentCommentId)
            .depth(depth)
            .authorUser(author)
            .content(normalizedContent)
            .status(SocialCommentStatus.VISIBLE)
            .build();

        SocialComment saved = socialCommentRepository.saveAndFlush(comment);

        if (!mediaIds.isEmpty()) {
            List<MediaAttachItem> attachItems = new ArrayList<>(mediaIds.size());
            for (int i = 0; i < mediaIds.size(); i++) {
                attachItems.add(new MediaAttachItem(mediaIds.get(i), i));
            }
            mediaLinkService.attachMedia(
                actorUserId,
                MediaEntityType.SOCIAL_COMMENT,
                saved.getId(),
                attachItems
            );
        }

        post.setCommentCount(post.getCommentCount() + 1);
        socialPostRepository.saveAndFlush(post);

        Map<Long, List<SocialPostMediaItem>> mediaByCommentId = mediaIds.isEmpty()
            ? Map.of()
            : loadMediaByCommentIds(List.of(saved.getId()));

        return SocialCommentNodeResponse.from(
            saved,
            SocialAuthorSummary.from(author),
            0L,
            List.of(),
            null,
            0L,
            Map.of(),
            mediaByCommentId.getOrDefault(saved.getId(), List.of())
        );
    }

    @Transactional
    public SocialCommentNodeResponse updateComment(
        Long actorUserId,
        Long commentId,
        UpdateSocialCommentRequest request
    ) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }

        SocialComment comment = socialCommentRepository.lockByIdForUpdate(commentId)
            .filter(c -> c.getStatus() == SocialCommentStatus.VISIBLE)
            .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));

        if (!comment.getAuthorUser().getId().equals(actorUserId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to edit this comment"
            );
        }

        Map<Long, List<SocialPostMediaItem>> mediaByCommentId = loadMediaByCommentIds(List.of(comment.getId()));
        boolean hasAttachedMedia = !mediaByCommentId.getOrDefault(comment.getId(), List.of()).isEmpty();
        String normalizedContent = validateAndNormalizeContent(
            request != null ? request.getContent() : null,
            hasAttachedMedia
        );

        comment.setContent(normalizedContent);
        comment.setEditedAt(LocalDateTime.now(APP_ZONE));
        SocialComment updated = socialCommentRepository.saveAndFlush(comment);

        Map<Long, Long> directCounts = loadDirectReplyCounts(List.of(updated.getId()));
        ReactionHydrationContext reactionCtx = loadReactionHydrationContext(List.of(updated.getId()), actorUserId);
        SocialAuthorSummary authorSummary = SocialAuthorSummary.from(updated.getAuthorUser());

        return SocialCommentNodeResponse.from(
            updated,
            authorSummary,
            directCounts.getOrDefault(updated.getId(), 0L),
            List.of(),
            reactionCtx.myReactionByCommentId().get(updated.getId()),
            reactionCtx.reactionCountByCommentId().getOrDefault(updated.getId(), 0L),
            reactionCtx.breakdownByCommentId().getOrDefault(updated.getId(), Map.of()),
            mediaByCommentId.getOrDefault(updated.getId(), List.of())
        );
    }

    @Transactional
    public void deleteComment(Long actorUserId, Long commentId) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }

        SocialComment preCheck = socialCommentRepository.findWithPostById(commentId)
            .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));
        Long postId = preCheck.getPost().getId();

        // Coordinator lock: lock social_posts first, then lock social_comments.
        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        SocialComment target = socialCommentRepository.lockByIdForUpdate(commentId)
            .filter(c -> c.getStatus() != SocialCommentStatus.DELETED)
            .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));

        if (!target.getAuthorUser().getId().equals(actorUserId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to delete this comment"
            );
        }

        List<SocialComment> nodesToDelete = collectSubtreeForDelete(target);
        List<Long> deletedCommentIds = nodesToDelete.stream().map(SocialComment::getId).toList();
        if (!deletedCommentIds.isEmpty()) {
            mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_COMMENT, deletedCommentIds);
        }

        LocalDateTime now = LocalDateTime.now(APP_ZONE);

        int visibleDeletedCount = 0;
        for (SocialComment node : nodesToDelete) {
            if (node.getStatus() == SocialCommentStatus.VISIBLE) {
                visibleDeletedCount++;
            }
            node.setStatus(SocialCommentStatus.DELETED);
            node.setHiddenByLogId(null);
            node.setDeletedAt(now);
        }

        socialCommentRepository.saveAllAndFlush(nodesToDelete);

        if (visibleDeletedCount > 0) {
            post.setCommentCount(Math.max(0, post.getCommentCount() - visibleDeletedCount));
            socialPostRepository.saveAndFlush(post);
        }
    }

    @Transactional(readOnly = true)
    public Page<SocialCommentNodeResponse> getRootComments(
        Long postId,
        Integer page,
        Integer size,
        Integer replyLimit
    ) {
        return getRootComments(postId, null, page, size, replyLimit);
    }

    @Transactional(readOnly = true)
    public Page<SocialCommentNodeResponse> getRootComments(
        Long postId,
        Long viewerUserId,
        Integer page,
        Integer size,
        Integer replyLimit
    ) {
        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);
        int effectiveReplyLimit = resolveBoundedReplyLimit(replyLimit);

        socialPostRepository.findByIdAndStatus(postId, SocialPostStatus.PUBLISHED)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        Page<SocialComment> rootPage = socialCommentRepository
            .findByPostIdAndParentCommentIdIsNullAndStatusOrderByCreatedAtAscIdAsc(
                postId,
                SocialCommentStatus.VISIBLE,
                PageRequest.of(effectivePage, effectiveSize)
            );

        if (rootPage.isEmpty()) {
            return Page.empty(rootPage.getPageable());
        }

        List<SocialComment> roots = rootPage.getContent();
        List<Long> rootIds = roots.stream().map(SocialComment::getId).toList();

        Map<Long, Long> rootDirectCounts = loadDirectReplyCounts(rootIds);

        List<SocialComment> previewReplies = effectiveReplyLimit > 0
            ? socialCommentRepository.findPreviewRepliesForRoots(rootIds, effectiveReplyLimit)
            : List.of();

        Map<Long, Long> previewDirectCounts = previewReplies.isEmpty()
            ? Map.of()
            : loadDirectReplyCounts(previewReplies.stream().map(SocialComment::getId).toList());

        List<Long> allCommentIds = new ArrayList<>(rootIds.size() + previewReplies.size());
        allCommentIds.addAll(rootIds);
        for (SocialComment reply : previewReplies) {
            allCommentIds.add(reply.getId());
        }

        ReactionHydrationContext reactionCtx = loadReactionHydrationContext(allCommentIds, viewerUserId);
        Map<Long, List<SocialPostMediaItem>> mediaByCommentId = loadMediaByCommentIds(allCommentIds);

        Set<Long> authorIds = new HashSet<>();
        for (SocialComment root : roots) {
            authorIds.add(root.getAuthorUser().getId());
        }
        for (SocialComment reply : previewReplies) {
            authorIds.add(reply.getAuthorUser().getId());
        }
        Map<Long, SocialAuthorSummary> authorsById = loadAuthorsById(authorIds);

        Map<Long, List<SocialCommentNodeResponse>> previewsByRootId = new HashMap<>();
        for (SocialComment reply : previewReplies) {
            Long parentId = reply.getParentCommentId();
            Long replyId = reply.getId();
            SocialAuthorSummary author = authorsById.get(reply.getAuthorUser().getId());
            long childCount = previewDirectCounts.getOrDefault(replyId, 0L);
            previewsByRootId
                .computeIfAbsent(parentId, ignored -> new ArrayList<>())
                .add(SocialCommentNodeResponse.from(
                    reply,
                    author,
                    childCount,
                    List.of(),
                    reactionCtx.myReactionByCommentId().get(replyId),
                    reactionCtx.reactionCountByCommentId().getOrDefault(replyId, 0L),
                    reactionCtx.breakdownByCommentId().getOrDefault(replyId, Map.of()),
                    mediaByCommentId.getOrDefault(replyId, List.of())
                ));
        }

        List<SocialCommentNodeResponse> content = roots.stream()
            .map(root -> {
                Long rootId = root.getId();
                return SocialCommentNodeResponse.from(
                    root,
                    authorsById.get(root.getAuthorUser().getId()),
                    rootDirectCounts.getOrDefault(rootId, 0L),
                    previewsByRootId.getOrDefault(rootId, List.of()),
                    reactionCtx.myReactionByCommentId().get(rootId),
                    reactionCtx.reactionCountByCommentId().getOrDefault(rootId, 0L),
                    reactionCtx.breakdownByCommentId().getOrDefault(rootId, Map.of()),
                    mediaByCommentId.getOrDefault(rootId, List.of())
                );
            })
            .toList();

        return new PageImpl<>(content, rootPage.getPageable(), rootPage.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Page<SocialCommentNodeResponse> getReplies(Long commentId, Integer page, Integer size) {
        return getReplies(commentId, null, page, size);
    }

    @Transactional(readOnly = true)
    public Page<SocialCommentNodeResponse> getReplies(
        Long commentId,
        Long viewerUserId,
        Integer page,
        Integer size
    ) {
        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);

        socialCommentRepository.findWithPostById(commentId)
            .filter(c -> c.getStatus() == SocialCommentStatus.VISIBLE
                && c.getPost().getStatus() == SocialPostStatus.PUBLISHED
                && c.getPost().getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Comment not found"));

        Page<SocialComment> childPage = socialCommentRepository
            .findByParentCommentIdAndStatusOrderByCreatedAtAscIdAsc(
                commentId,
                SocialCommentStatus.VISIBLE,
                PageRequest.of(effectivePage, effectiveSize)
            );

        if (childPage.isEmpty()) {
            return Page.empty(childPage.getPageable());
        }

        List<SocialComment> children = childPage.getContent();
        List<Long> childIds = children.stream().map(SocialComment::getId).toList();
        Map<Long, Long> directCounts = loadDirectReplyCounts(childIds);
        ReactionHydrationContext reactionCtx = loadReactionHydrationContext(childIds, viewerUserId);
        Map<Long, List<SocialPostMediaItem>> mediaByCommentId = loadMediaByCommentIds(childIds);

        Set<Long> authorIds = new HashSet<>();
        for (SocialComment child : children) {
            authorIds.add(child.getAuthorUser().getId());
        }
        Map<Long, SocialAuthorSummary> authorsById = loadAuthorsById(authorIds);

        List<SocialCommentNodeResponse> content = children.stream()
            .map(child -> {
                Long childId = child.getId();
                return SocialCommentNodeResponse.from(
                    child,
                    authorsById.get(child.getAuthorUser().getId()),
                    directCounts.getOrDefault(childId, 0L),
                    List.of(),
                    reactionCtx.myReactionByCommentId().get(childId),
                    reactionCtx.reactionCountByCommentId().getOrDefault(childId, 0L),
                    reactionCtx.breakdownByCommentId().getOrDefault(childId, Map.of()),
                    mediaByCommentId.getOrDefault(childId, List.of())
                );
            })
            .toList();

        return new PageImpl<>(content, childPage.getPageable(), childPage.getTotalElements());
    }

    private List<SocialComment> collectSubtreeForDelete(SocialComment target) {
        Long effectiveRootId = target.getRootCommentId() != null ? target.getRootCommentId() : target.getId();
        List<SocialComment> allInRoot = socialCommentRepository.lockByRootCommentIdOrderByIdAsc(effectiveRootId);

        Map<Long, List<SocialComment>> childrenByParent = new HashMap<>();
        for (SocialComment candidate : allInRoot) {
            childrenByParent
                .computeIfAbsent(candidate.getParentCommentId(), ignored -> new ArrayList<>())
                .add(candidate);
        }

        List<SocialComment> nodesToTransition = new ArrayList<>();
        if (target.getStatus() != SocialCommentStatus.DELETED) {
            nodesToTransition.add(target);
        }

        Deque<Long> queue = new ArrayDeque<>();
        queue.add(target.getId());

        while (!queue.isEmpty()) {
            Long currentParentId = queue.poll();
            List<SocialComment> directChildren = childrenByParent.get(currentParentId);
            if (directChildren != null) {
                for (SocialComment child : directChildren) {
                    if (!child.getId().equals(target.getId())) {
                        if (child.getStatus() != SocialCommentStatus.DELETED) {
                            nodesToTransition.add(child);
                        }
                        queue.add(child.getId());
                    }
                }
            }
        }

        return nodesToTransition;
    }

    private Map<Long, Long> loadDirectReplyCounts(Collection<Long> parentIds) {
        if (parentIds == null || parentIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = socialCommentRepository.countDirectRepliesByParentIds(
            parentIds,
            SocialCommentStatus.VISIBLE
        );
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            Long parentId = ((Number) row[0]).longValue();
            long count = ((Number) row[1]).longValue();
            map.put(parentId, count);
        }
        return map;
    }

    private Map<Long, SocialAuthorSummary> loadAuthorsById(Collection<Long> authorIds) {
        if (authorIds == null || authorIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, SocialAuthorSummary> map = new HashMap<>();
        for (User user : userRepository.findAllById(authorIds)) {
            map.put(user.getId(), SocialAuthorSummary.from(user));
        }
        return map;
    }

    private ReactionHydrationContext loadReactionHydrationContext(Collection<Long> commentIds, Long viewerUserId) {
        if (commentIds == null || commentIds.isEmpty()) {
            return new ReactionHydrationContext(Map.of(), Map.of(), Map.of());
        }

        Map<Long, Map<SocialReactionType, Long>> breakdownByCommentId = new HashMap<>();
        Map<Long, Long> reactionCountByCommentId = new HashMap<>();
        for (Object[] row : socialCommentReactionRepository.countBreakdownByCommentIds(commentIds)) {
            Long commentId = ((Number) row[0]).longValue();
            SocialReactionType type = (SocialReactionType) row[1];
            long count = ((Number) row[2]).longValue();
            breakdownByCommentId
                .computeIfAbsent(commentId, ignored -> new EnumMap<>(SocialReactionType.class))
                .put(type, count);
            reactionCountByCommentId.merge(commentId, count, Long::sum);
        }

        Map<Long, SocialReactionType> myReactionByCommentId = new HashMap<>();
        if (viewerUserId != null) {
            for (Object[] row : socialCommentReactionRepository.findUserReactionsByUserIdAndCommentIdIn(
                viewerUserId,
                commentIds
            )) {
                Long commentId = ((Number) row[0]).longValue();
                SocialReactionType type = (SocialReactionType) row[1];
                myReactionByCommentId.put(commentId, type);
            }
        }

        return new ReactionHydrationContext(
            breakdownByCommentId,
            reactionCountByCommentId,
            myReactionByCommentId
        );
    }

    private Map<Long, List<SocialPostMediaItem>> loadMediaByCommentIds(Collection<Long> commentIds) {
        if (commentIds == null || commentIds.isEmpty()) {
            return Map.of();
        }
        List<MediaLink> links = mediaLinkRepository.findEntityMediaLinksByEntityIds(
            MediaEntityType.SOCIAL_COMMENT,
            commentIds,
            MediaVisibility.PUBLIC,
            MediaPurpose.SOCIAL_COMMENT,
            MediaStatus.ATTACHED
        );
        Map<Long, List<SocialPostMediaItem>> map = new HashMap<>();
        for (MediaLink link : links) {
            SocialPostMediaItem item = SocialPostMediaItem.builder()
                .mediaId(link.getMedia().getId())
                .mediaType(link.getMedia().getMediaType())
                .mimeType(link.getMedia().getMimeType())
                .url(storageProvider.buildPublicUrl(link.getMedia().getStorageKey()))
                .displayOrder(link.getDisplayOrder())
                .build();
            map.computeIfAbsent(link.getEntityId(), ignored -> new ArrayList<>()).add(item);
        }
        return map;
    }

    private List<Long> validateRequestedMediaIds(List<Long> rawMediaIds) {
        if (rawMediaIds == null || rawMediaIds.isEmpty()) {
            return List.of();
        }
        if (rawMediaIds.size() > MAX_COMMENT_MEDIA) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_ATTACHMENT_LIMIT_EXCEEDED",
                "Comment supports at most " + MAX_COMMENT_MEDIA + " media items (1 image and 1 video)"
            );
        }
        Set<Long> unique = new LinkedHashSet<>();
        for (Long mediaId : rawMediaIds) {
            if (mediaId == null || mediaId <= 0) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_MEDIA_ID",
                    "Media ID must be a positive number"
                );
            }
            if (!unique.add(mediaId)) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "DUPLICATE_MEDIA_ID",
                    "Duplicate media ID in comment request"
                );
            }
        }
        return Collections.unmodifiableList(new ArrayList<>(unique));
    }

    private String validateAndNormalizeContent(String rawContent, boolean hasMedia) {
        String trimmed = rawContent == null ? "" : rawContent.trim();
        if (trimmed.isEmpty() && !hasMedia) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "COMMENT_EMPTY",
                "Comment content or media must not be blank"
            );
        }
        if (trimmed.length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "COMMENT_TOO_LONG",
                "Comment content must not exceed " + MAX_COMMENT_LENGTH + " characters"
            );
        }
        return trimmed;
    }

    private record ReactionHydrationContext(
        Map<Long, Map<SocialReactionType, Long>> breakdownByCommentId,
        Map<Long, Long> reactionCountByCommentId,
        Map<Long, SocialReactionType> myReactionByCommentId
    ) {
    }

    private int resolvePage(Integer page) {
        int effective = page == null ? 0 : page;
        if (effective < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page index must be >= 0");
        }
        return effective;
    }

    private int resolveBoundedSize(Integer size) {
        int effective = size == null ? DEFAULT_PAGE_SIZE : size;
        if (effective <= 0 || effective > MAX_PAGE_SIZE) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_PAGE_SIZE",
                "Page size must be between 1 and " + MAX_PAGE_SIZE
            );
        }
        return effective;
    }

    private int resolveBoundedReplyLimit(Integer replyLimit) {
        int effective = replyLimit == null ? DEFAULT_REPLY_LIMIT : replyLimit;
        if (effective < 0 || effective > MAX_REPLY_LIMIT) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_REPLY_LIMIT",
                "Reply limit must be between 0 and " + MAX_REPLY_LIMIT
            );
        }
        return effective;
    }
}
