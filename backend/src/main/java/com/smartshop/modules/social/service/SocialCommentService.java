package com.smartshop.modules.social.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.social.dto.CreateSocialCommentRequest;
import com.smartshop.modules.social.dto.SocialAuthorSummary;
import com.smartshop.modules.social.dto.SocialCommentNodeResponse;
import com.smartshop.modules.social.dto.UpdateSocialCommentRequest;
import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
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
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class SocialCommentService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_COMMENT_LENGTH = 2000;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 20;
    private static final int DEFAULT_REPLY_LIMIT = 2;
    private static final int MAX_REPLY_LIMIT = 5;

    private final SocialCommentRepository socialCommentRepository;
    private final SocialPostRepository socialPostRepository;
    private final UserRepository userRepository;

    public SocialCommentService(
        SocialCommentRepository socialCommentRepository,
        SocialPostRepository socialPostRepository,
        UserRepository userRepository
    ) {
        this.socialCommentRepository = socialCommentRepository;
        this.socialPostRepository = socialPostRepository;
        this.userRepository = userRepository;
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
        String normalizedContent = validateAndNormalizeContent(request != null ? request.getContent() : null);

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

        post.setCommentCount(post.getCommentCount() + 1);
        socialPostRepository.saveAndFlush(post);

        return SocialCommentNodeResponse.from(
            saved,
            SocialAuthorSummary.from(author),
            0L,
            List.of()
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
        String normalizedContent = validateAndNormalizeContent(request != null ? request.getContent() : null);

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

        comment.setContent(normalizedContent);
        comment.setEditedAt(LocalDateTime.now(APP_ZONE));
        SocialComment updated = socialCommentRepository.saveAndFlush(comment);

        Map<Long, Long> directCounts = loadDirectReplyCounts(List.of(updated.getId()));
        SocialAuthorSummary authorSummary = SocialAuthorSummary.from(updated.getAuthorUser());

        return SocialCommentNodeResponse.from(
            updated,
            authorSummary,
            directCounts.getOrDefault(updated.getId(), 0L),
            List.of()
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

        List<SocialComment> nodesToDelete = collectVisibleSubtreeForDelete(target);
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
            SocialAuthorSummary author = authorsById.get(reply.getAuthorUser().getId());
            long childCount = previewDirectCounts.getOrDefault(reply.getId(), 0L);
            previewsByRootId
                .computeIfAbsent(parentId, ignored -> new ArrayList<>())
                .add(SocialCommentNodeResponse.from(reply, author, childCount, List.of()));
        }

        List<SocialCommentNodeResponse> content = roots.stream()
            .map(root -> SocialCommentNodeResponse.from(
                root,
                authorsById.get(root.getAuthorUser().getId()),
                rootDirectCounts.getOrDefault(root.getId(), 0L),
                previewsByRootId.getOrDefault(root.getId(), List.of())
            ))
            .toList();

        return new PageImpl<>(content, rootPage.getPageable(), rootPage.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Page<SocialCommentNodeResponse> getReplies(Long commentId, Integer page, Integer size) {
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

        Set<Long> authorIds = new HashSet<>();
        for (SocialComment child : children) {
            authorIds.add(child.getAuthorUser().getId());
        }
        Map<Long, SocialAuthorSummary> authorsById = loadAuthorsById(authorIds);

        List<SocialCommentNodeResponse> content = children.stream()
            .map(child -> SocialCommentNodeResponse.from(
                child,
                authorsById.get(child.getAuthorUser().getId()),
                directCounts.getOrDefault(child.getId(), 0L),
                List.of()
            ))
            .toList();

        return new PageImpl<>(content, childPage.getPageable(), childPage.getTotalElements());
    }

    private List<SocialComment> collectVisibleSubtreeForDelete(SocialComment target) {
        if (target.getStatus() != SocialCommentStatus.VISIBLE) {
            return List.of(target);
        }

        Long effectiveRootId = target.getRootCommentId() != null ? target.getRootCommentId() : target.getId();
        List<SocialComment> visibleInRoot = socialCommentRepository
            .lockByRootCommentIdAndStatusOrderByIdAsc(effectiveRootId, SocialCommentStatus.VISIBLE.name());

        if (target.getParentCommentId() == null) {
            List<SocialComment> all = new ArrayList<>(1 + visibleInRoot.size());
            all.add(target);
            for (SocialComment node : visibleInRoot) {
                if (!node.getId().equals(target.getId())) {
                    all.add(node);
                }
            }
            return all;
        }

        Map<Long, List<SocialComment>> childrenByParent = new HashMap<>();
        for (SocialComment candidate : visibleInRoot) {
            childrenByParent
                .computeIfAbsent(candidate.getParentCommentId(), ignored -> new ArrayList<>())
                .add(candidate);
        }

        List<SocialComment> subtree = new ArrayList<>();
        subtree.add(target);
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(target.getId());

        while (!queue.isEmpty()) {
            Long currentParentId = queue.poll();
            List<SocialComment> directChildren = childrenByParent.get(currentParentId);
            if (directChildren != null) {
                for (SocialComment child : directChildren) {
                    subtree.add(child);
                    queue.add(child.getId());
                }
            }
        }

        return subtree;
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

    private String validateAndNormalizeContent(String rawContent) {
        String trimmed = rawContent == null ? "" : rawContent.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "COMMENT_EMPTY",
                "Comment content must not be blank"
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
