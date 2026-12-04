package com.smartshop.modules.social.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.social.dto.CreateSocialPostRequest;
import com.smartshop.modules.social.dto.SocialPostResponse;
import com.smartshop.modules.social.dto.UpdateSocialPostRequest;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;

@Service
public class SocialPostService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_CONTENT_LENGTH = 5000;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 20;

    private final SocialPostRepository socialPostRepository;
    private final UserRepository userRepository;

    public SocialPostService(
        SocialPostRepository socialPostRepository,
        UserRepository userRepository
    ) {
        this.socialPostRepository = socialPostRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public SocialPostResponse createPost(Long actorUserId, CreateSocialPostRequest request) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        User author = userRepository.findById(actorUserId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        String normalizedContent = validateAndNormalizeContent(request != null ? request.getContent() : null);

        SocialPost post = SocialPost.builder()
            .authorUser(author)
            .content(normalizedContent)
            .status(SocialPostStatus.PUBLISHED)
            .reactionCount(0)
            .commentCount(0)
            .shareCount(0)
            .build();

        SocialPost saved = socialPostRepository.saveAndFlush(post);
        return SocialPostResponse.from(saved);
    }

    @Transactional
    public SocialPostResponse updatePost(Long actorUserId, Long postId, UpdateSocialPostRequest request) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .filter(p -> p.getStatus() != SocialPostStatus.DELETED)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        if (!post.getAuthorUser().getId().equals(actorUserId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to edit this post"
            );
        }

        String normalizedContent = validateAndNormalizeContent(request != null ? request.getContent() : null);
        post.setContent(normalizedContent);
        post.setEditedAt(LocalDateTime.now(APP_ZONE));

        SocialPost updated = socialPostRepository.saveAndFlush(post);
        return SocialPostResponse.from(updated);
    }

    @Transactional
    public void deletePost(Long actorUserId, Long postId) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        SocialPost post = socialPostRepository.lockByIdForUpdate(postId)
            .filter(p -> p.getStatus() != SocialPostStatus.DELETED)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        if (!post.getAuthorUser().getId().equals(actorUserId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to delete this post"
            );
        }

        post.setStatus(SocialPostStatus.DELETED);
        post.setDeletedAt(LocalDateTime.now(APP_ZONE));
        socialPostRepository.saveAndFlush(post);
    }

    @Transactional(readOnly = true)
    public Page<SocialPostResponse> getPublicFeed(Integer page, Integer size, String sort) {
        String effectiveSort = (sort == null || sort.isBlank())
            ? "LATEST"
            : sort.trim().toUpperCase(Locale.ROOT);
        if (!"LATEST".equals(effectiveSort)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "UNSUPPORTED_FEED_SORT",
                "Only LATEST sort is supported in SOCIAL-01"
            );
        }

        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);
        return socialPostRepository
            .findByStatusOrderByCreatedAtDescIdDesc(
                SocialPostStatus.PUBLISHED,
                PageRequest.of(effectivePage, effectiveSize)
            )
            .map(SocialPostResponse::from);
    }

    @Transactional(readOnly = true)
    public SocialPostResponse getPublicPostDetail(Long postId) {
        return socialPostRepository.findByIdAndStatus(postId, SocialPostStatus.PUBLISHED)
            .map(SocialPostResponse::from)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));
    }

    @Transactional(readOnly = true)
    public Page<SocialPostResponse> getMyPosts(Long actorUserId, Integer page, Integer size) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);
        return socialPostRepository
            .findByAuthorUserIdAndStatusInOrderByCreatedAtDescIdDesc(
                actorUserId,
                List.of(SocialPostStatus.PUBLISHED, SocialPostStatus.HIDDEN),
                PageRequest.of(effectivePage, effectiveSize)
            )
            .map(SocialPostResponse::from);
    }

    private String validateAndNormalizeContent(String rawContent) {
        String trimmed = rawContent == null ? "" : rawContent.trim();
        if (trimmed.isEmpty()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "POST_EMPTY_CONTENT",
                "Post content must not be blank"
            );
        }
        if (trimmed.length() > MAX_CONTENT_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "POST_CONTENT_TOO_LONG",
                "Post content must not exceed " + MAX_CONTENT_LENGTH + " characters"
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
}
