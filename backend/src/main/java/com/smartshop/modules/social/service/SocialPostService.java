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
import com.smartshop.modules.social.dto.CreateSocialPostRequest;
import com.smartshop.modules.social.dto.SocialPostMediaItem;
import com.smartshop.modules.social.dto.SocialPostResponse;
import com.smartshop.modules.social.dto.UpdateSocialPostRequest;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReactionType;
import com.smartshop.modules.social.repository.SocialPostReactionRepository;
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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class SocialPostService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_CONTENT_LENGTH = 5000;
    private static final int MAX_MEDIA_FILES = 5;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 20;

    private final SocialPostRepository socialPostRepository;
    private final SocialPostReactionRepository socialPostReactionRepository;
    private final UserRepository userRepository;
    private final MediaLinkService mediaLinkService;
    private final MediaLinkRepository mediaLinkRepository;
    private final StorageProvider storageProvider;

    public SocialPostService(
        SocialPostRepository socialPostRepository,
        SocialPostReactionRepository socialPostReactionRepository,
        UserRepository userRepository,
        MediaLinkService mediaLinkService,
        MediaLinkRepository mediaLinkRepository,
        StorageProvider storageProvider
    ) {
        this.socialPostRepository = socialPostRepository;
        this.socialPostReactionRepository = socialPostReactionRepository;
        this.userRepository = userRepository;
        this.mediaLinkService = mediaLinkService;
        this.mediaLinkRepository = mediaLinkRepository;
        this.storageProvider = storageProvider;
    }

    @Transactional
    public SocialPostResponse createPost(Long actorUserId, CreateSocialPostRequest request) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        User author = userRepository.findById(actorUserId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        String normalizedContent = normalizeAndValidateContent(request != null ? request.getContent() : null);
        List<Long> mediaIds = validateRequestedMediaIds(request != null ? request.getMediaIds() : null);

        if (normalizedContent == null && mediaIds.isEmpty()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "POST_EMPTY_CONTENT",
                "Post must contain non-blank content or at least one media item"
            );
        }

        SocialPost post = SocialPost.builder()
            .authorUser(author)
            .content(normalizedContent)
            .status(SocialPostStatus.PUBLISHED)
            .reactionCount(0)
            .commentCount(0)
            .shareCount(0)
            .build();

        SocialPost saved = socialPostRepository.saveAndFlush(post);

        if (!mediaIds.isEmpty()) {
            List<MediaAttachItem> attachItems = new ArrayList<>(mediaIds.size());
            for (int i = 0; i < mediaIds.size(); i++) {
                attachItems.add(new MediaAttachItem(mediaIds.get(i), i));
            }
            mediaLinkService.attachMedia(actorUserId, MediaEntityType.SOCIAL_POST, saved.getId(), attachItems);
        }

        return hydratePosts(List.of(saved), actorUserId).get(0);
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

        String normalizedContent = normalizeAndValidateContent(request != null ? request.getContent() : null);
        List<Long> requestedMediaIds = request != null && request.getMediaIds() != null
            ? validateRequestedMediaIds(request.getMediaIds())
            : null;

        List<MediaLink> currentLinks = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.SOCIAL_POST,
            postId
        );

        if (requestedMediaIds == null) {
            if (normalizedContent == null && currentLinks.isEmpty()) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "POST_EMPTY_CONTENT",
                    "Post must contain non-blank content or at least one media item"
                );
            }
        } else {
            if (normalizedContent == null && requestedMediaIds.isEmpty()) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "POST_EMPTY_CONTENT",
                    "Post must contain non-blank content or at least one media item"
                );
            }
            reconcilePostMedia(actorUserId, postId, currentLinks, requestedMediaIds);
        }

        post.setContent(normalizedContent);
        post.setEditedAt(LocalDateTime.now(APP_ZONE));

        SocialPost updated = socialPostRepository.saveAndFlush(post);
        return hydratePosts(List.of(updated), actorUserId).get(0);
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

        // Detach media BEFORE transitioning status to DELETED so MediaLinkService authorization succeeds.
        List<MediaLink> currentLinks = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.SOCIAL_POST,
            postId
        );
        if (!currentLinks.isEmpty()) {
            List<Long> mediaIds = currentLinks.stream()
                .map(link -> link.getMedia().getId())
                .toList();
            mediaLinkService.detachMedia(actorUserId, MediaEntityType.SOCIAL_POST, postId, mediaIds);
        }

        post.setStatus(SocialPostStatus.DELETED);
        post.setDeletedAt(LocalDateTime.now(APP_ZONE));
        socialPostRepository.saveAndFlush(post);
    }

    @Transactional(readOnly = true)
    public Page<SocialPostResponse> getPublicFeed(Integer page, Integer size, String sort) {
        return getPublicFeed(page, size, sort, null);
    }

    @Transactional(readOnly = true)
    public Page<SocialPostResponse> getPublicFeed(Integer page, Integer size, String sort, Long viewerUserId) {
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
        Page<SocialPost> postPage = socialPostRepository.findByStatusOrderByCreatedAtDescIdDesc(
            SocialPostStatus.PUBLISHED,
            PageRequest.of(effectivePage, effectiveSize)
        );
        List<SocialPostResponse> hydrated = hydratePosts(postPage.getContent(), viewerUserId);
        return new PageImpl<>(hydrated, postPage.getPageable(), postPage.getTotalElements());
    }

    @Transactional(readOnly = true)
    public SocialPostResponse getPublicPostDetail(Long postId) {
        return getPublicPostDetail(postId, null);
    }

    @Transactional(readOnly = true)
    public SocialPostResponse getPublicPostDetail(Long postId, Long viewerUserId) {
        SocialPost post = socialPostRepository.findByIdAndStatus(postId, SocialPostStatus.PUBLISHED)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));
        return hydratePosts(List.of(post), viewerUserId).get(0);
    }

    @Transactional(readOnly = true)
    public Page<SocialPostResponse> getMyPosts(Long actorUserId, Integer page, Integer size) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);
        Page<SocialPost> postPage = socialPostRepository.findByAuthorUserIdAndStatusInOrderByCreatedAtDescIdDesc(
            actorUserId,
            List.of(SocialPostStatus.PUBLISHED, SocialPostStatus.HIDDEN),
            PageRequest.of(effectivePage, effectiveSize)
        );
        List<SocialPostResponse> hydrated = hydratePosts(postPage.getContent(), actorUserId);
        return new PageImpl<>(hydrated, postPage.getPageable(), postPage.getTotalElements());
    }

    private void reconcilePostMedia(
        Long actorUserId,
        Long postId,
        List<MediaLink> currentLinks,
        List<Long> requestedMediaIds
    ) {
        Map<Long, Integer> targetOrderById = new HashMap<>(requestedMediaIds.size());
        for (int i = 0; i < requestedMediaIds.size(); i++) {
            targetOrderById.put(requestedMediaIds.get(i), i);
        }

        List<Long> toDetach = new ArrayList<>();
        List<MediaLink> toKeepUpdate = new ArrayList<>();
        Set<Long> currentIdSet = new HashSet<>();

        for (MediaLink link : currentLinks) {
            Long mediaId = link.getMedia().getId();
            currentIdSet.add(mediaId);
            Integer newOrder = targetOrderById.get(mediaId);
            if (newOrder == null) {
                toDetach.add(mediaId);
            } else if (link.getDisplayOrder() != newOrder) {
                link.setDisplayOrder(newOrder);
                toKeepUpdate.add(link);
            }
        }

        List<MediaAttachItem> toAttach = new ArrayList<>();
        for (int i = 0; i < requestedMediaIds.size(); i++) {
            Long mediaId = requestedMediaIds.get(i);
            if (!currentIdSet.contains(mediaId)) {
                toAttach.add(new MediaAttachItem(mediaId, i));
            }
        }

        if (!toDetach.isEmpty()) {
            mediaLinkService.detachMedia(actorUserId, MediaEntityType.SOCIAL_POST, postId, toDetach);
        }
        if (!toKeepUpdate.isEmpty()) {
            mediaLinkRepository.saveAllAndFlush(toKeepUpdate);
        }
        if (!toAttach.isEmpty()) {
            mediaLinkService.attachMedia(actorUserId, MediaEntityType.SOCIAL_POST, postId, toAttach);
        }
    }

    private List<SocialPostResponse> hydratePosts(List<SocialPost> posts, Long viewerUserId) {
        if (posts.isEmpty()) {
            return List.of();
        }
        List<Long> postIds = posts.stream().map(SocialPost::getId).toList();
        List<MediaLink> links = mediaLinkRepository.findEntityMediaLinksByEntityIds(
            MediaEntityType.SOCIAL_POST,
            postIds,
            MediaVisibility.PUBLIC,
            MediaPurpose.SOCIAL_POST,
            MediaStatus.ATTACHED
        );

        Map<Long, List<SocialPostMediaItem>> mediaByPostId = new HashMap<>();
        for (MediaLink link : links) {
            mediaByPostId
                .computeIfAbsent(link.getEntityId(), ignored -> new ArrayList<>())
                .add(SocialPostMediaItem.builder()
                    .mediaId(link.getMedia().getId())
                    .mediaType(link.getMedia().getMediaType())
                    .mimeType(link.getMedia().getMimeType())
                    .url(storageProvider.buildPublicUrl(link.getMedia().getStorageKey()))
                    .displayOrder(link.getDisplayOrder())
                    .build());
        }

        Map<Long, Map<SocialReactionType, Long>> breakdownByPostId = new HashMap<>();
        for (Object[] row : socialPostReactionRepository.countBreakdownByPostIds(postIds)) {
            Long postId = ((Number) row[0]).longValue();
            SocialReactionType type = (SocialReactionType) row[1];
            long count = ((Number) row[2]).longValue();
            if (count > 0) {
                breakdownByPostId
                    .computeIfAbsent(postId, ignored -> new EnumMap<>(SocialReactionType.class))
                    .put(type, count);
            }
        }

        Map<Long, SocialReactionType> myReactionByPostId = new HashMap<>();
        if (viewerUserId != null) {
            for (Object[] row : socialPostReactionRepository.findUserReactionsByUserIdAndPostIdIn(viewerUserId, postIds)) {
                Long postId = ((Number) row[0]).longValue();
                SocialReactionType type = (SocialReactionType) row[1];
                myReactionByPostId.put(postId, type);
            }
        }

        return posts.stream()
            .map(post -> SocialPostResponse.from(
                post,
                mediaByPostId.getOrDefault(post.getId(), List.of()),
                breakdownByPostId.getOrDefault(post.getId(), Map.of()),
                myReactionByPostId.get(post.getId())
            ))
            .toList();
    }

    private String normalizeAndValidateContent(String rawContent) {
        if (rawContent == null) {
            return null;
        }
        String trimmed = rawContent.trim();
        if (trimmed.isEmpty()) {
            return null;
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

    private List<Long> validateRequestedMediaIds(List<Long> rawMediaIds) {
        if (rawMediaIds == null || rawMediaIds.isEmpty()) {
            return List.of();
        }
        Set<Long> seen = new HashSet<>();
        for (Long mediaId : rawMediaIds) {
            if (mediaId == null || mediaId <= 0) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_ID_REQUIRED", "Media ID must be positive");
            }
            if (!seen.add(mediaId)) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_DUPLICATE_ID",
                    "Duplicate mediaId in request: " + mediaId
                );
            }
        }
        if (rawMediaIds.size() > MAX_MEDIA_FILES) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_ATTACHMENT_LIMIT_EXCEEDED",
                "Exceeded total media attachment limit for SOCIAL_POST: max " + MAX_MEDIA_FILES
            );
        }
        return rawMediaIds;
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
