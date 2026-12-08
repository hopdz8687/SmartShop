package com.smartshop.modules.media.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.chat.entity.Message;
import com.smartshop.modules.chat.repository.ConversationParticipantRepository;
import com.smartshop.modules.chat.repository.MessageRepository;
import com.smartshop.modules.media.config.MediaCleanupProperties;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.repository.SocialCommentRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.video.entity.Video;
import com.smartshop.modules.video.entity.VideoComment;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class MediaLinkService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final MediaFileRepository mediaFileRepository;
    private final MediaLinkRepository mediaLinkRepository;
    private final MediaDeleteOutboxRepository outboxRepository;
    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final ProductRepository productRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final ProductReviewRepository productReviewRepository;
    private final StoreReviewRepository storeReviewRepository;
    private final VideoRepository videoRepository;
    private final MessageRepository messageRepository;
    private final ConversationParticipantRepository conversationParticipantRepository;
    private final SocialPostRepository socialPostRepository;
    private final SocialCommentRepository socialCommentRepository;
    private final VideoCommentRepository videoCommentRepository;
    private final MediaCleanupProperties cleanupProperties;
    private final Clock clock;

    @Autowired
    public MediaLinkService(
        MediaFileRepository mediaFileRepository,
        MediaLinkRepository mediaLinkRepository,
        MediaDeleteOutboxRepository outboxRepository,
        UserRepository userRepository,
        StoreRepository storeRepository,
        ProductRepository productRepository,
        ReturnRequestRepository returnRequestRepository,
        ProductReviewRepository productReviewRepository,
        StoreReviewRepository storeReviewRepository,
        VideoRepository videoRepository,
        MessageRepository messageRepository,
        ConversationParticipantRepository conversationParticipantRepository,
        SocialPostRepository socialPostRepository,
        SocialCommentRepository socialCommentRepository,
        VideoCommentRepository videoCommentRepository,
        MediaCleanupProperties cleanupProperties
    ) {
        this(
            mediaFileRepository,
            mediaLinkRepository,
            outboxRepository,
            userRepository,
            storeRepository,
            productRepository,
            returnRequestRepository,
            productReviewRepository,
            storeReviewRepository,
            videoRepository,
            messageRepository,
            conversationParticipantRepository,
            socialPostRepository,
            socialCommentRepository,
            videoCommentRepository,
            cleanupProperties,
            Clock.system(APP_ZONE)
        );
    }

    public MediaLinkService(
        MediaFileRepository mediaFileRepository,
        MediaLinkRepository mediaLinkRepository,
        MediaDeleteOutboxRepository outboxRepository,
        UserRepository userRepository,
        StoreRepository storeRepository,
        ProductRepository productRepository,
        ReturnRequestRepository returnRequestRepository,
        ProductReviewRepository productReviewRepository,
        StoreReviewRepository storeReviewRepository,
        VideoRepository videoRepository,
        MessageRepository messageRepository,
        ConversationParticipantRepository conversationParticipantRepository,
        SocialPostRepository socialPostRepository,
        SocialCommentRepository socialCommentRepository,
        VideoCommentRepository videoCommentRepository,
        MediaCleanupProperties cleanupProperties,
        Clock clock
    ) {
        this.mediaFileRepository = mediaFileRepository;
        this.mediaLinkRepository = mediaLinkRepository;
        this.outboxRepository = outboxRepository;
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.productRepository = productRepository;
        this.returnRequestRepository = returnRequestRepository;
        this.productReviewRepository = productReviewRepository;
        this.storeReviewRepository = storeReviewRepository;
        this.videoRepository = videoRepository;
        this.messageRepository = messageRepository;
        this.conversationParticipantRepository = conversationParticipantRepository;
        this.socialPostRepository = socialPostRepository;
        this.socialCommentRepository = socialCommentRepository;
        this.videoCommentRepository = videoCommentRepository;
        this.cleanupProperties = cleanupProperties;
        this.clock = clock;
    }

    @Transactional
    public List<MediaLink> attachMedia(
        Long actorUserId,
        MediaEntityType entityType,
        Long entityId,
        List<MediaAttachItem> items
    ) {
        validateTargetArguments(actorUserId, entityType, entityId);
        if (items == null || items.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_IDS_REQUIRED", "At least one media item is required");
        }

        Map<Long, Integer> orderByMediaId = new HashMap<>();
        for (MediaAttachItem item : items) {
            if (item == null || item.mediaId() == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_ID_REQUIRED", "Media ID must not be null");
            }
            int displayOrder = item.displayOrder() != null ? item.displayOrder() : 0;
            if (displayOrder < 0) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_INVALID_DISPLAY_ORDER",
                    "Display order must be non-negative"
                );
            }
            if (orderByMediaId.putIfAbsent(item.mediaId(), displayOrder) != null) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_DUPLICATE_ID",
                    "Duplicate mediaId in attach request: " + item.mediaId()
                );
            }
        }

        // 1. Lock target entity first
        lockAndAuthorizeTargetEntity(actorUserId, entityType, entityId);

        // 2. Lock media_files in ascending ID order
        List<Long> sortedIds = orderByMediaId.keySet().stream().sorted().toList();
        List<MediaFile> lockedMedia = mediaFileRepository.findAllByIdInForUpdateOrderByIdAsc(sortedIds);
        if (lockedMedia.size() != sortedIds.size()) {
            throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "One or more media files were not found");
        }

        Map<MediaPurpose, Map<MediaType, Integer>> incomingCounts = new EnumMap<>(MediaPurpose.class);
        for (MediaFile media : lockedMedia) {
            if (!media.getOwner().getId().equals(actorUserId)) {
                throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "ACCESS_DENIED",
                    "You do not have permission to attach mediaId=" + media.getId()
                );
            }
            boolean isPendingAttach = media.getStatus() == MediaStatus.PENDING_ATTACH;
            LocalDateTime now = LocalDateTime.now(clock);
            boolean isRecoverablePendingDelete = media.getStatus() == MediaStatus.PENDING_DELETE
                && outboxRepository.findByMediaId(media.getId())
                    .map(outbox -> outbox.getStatus() == MediaDeleteOutboxStatus.PENDING
                        && outbox.getNextRetryAt() != null
                        && outbox.getNextRetryAt().isAfter(now))
                    .orElse(false);
            if (!isPendingAttach && !isRecoverablePendingDelete) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_INVALID_STATUS",
                    "Only PENDING_ATTACH media can be attached; mediaId=" + media.getId() + " is " + media.getStatus()
                );
            }
            if (!isPurposeCompatibleWithEntityType(media.getPurpose(), entityType)) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_PURPOSE_ENTITY_MISMATCH",
                    "Media purpose " + media.getPurpose() + " cannot be attached to " + entityType
                );
            }
            if (mediaLinkRepository.existsByMediaId(media.getId())) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "MEDIA_ALREADY_ATTACHED",
                    "Media is already attached to another entity: " + media.getId()
                );
            }

            incomingCounts
                .computeIfAbsent(media.getPurpose(), k -> new EnumMap<>(MediaType.class))
                .merge(media.getMediaType(), 1, Integer::sum);
        }

        validateEntityMediaLimits(entityType, entityId, incomingCounts);

        List<MediaLink> linksToSave = new ArrayList<>(lockedMedia.size());
        for (MediaFile media : lockedMedia) {
            if (media.getStatus() == MediaStatus.PENDING_DELETE) {
                outboxRepository.deletePendingByMediaId(media.getId());
            }
            media.setStatus(MediaStatus.ATTACHED);
            media.setExpiresAt(null);
            media.setUploadToken(null);

            linksToSave.add(MediaLink.builder()
                .media(media)
                .entityType(entityType)
                .entityId(entityId)
                .displayOrder(orderByMediaId.get(media.getId()))
                .build());
        }

        mediaFileRepository.saveAllAndFlush(lockedMedia);
        return mediaLinkRepository.saveAllAndFlush(linksToSave);
    }

    @Transactional
    public void detachMedia(
        Long actorUserId,
        MediaEntityType entityType,
        Long entityId,
        List<Long> mediaIds
    ) {
        validateTargetArguments(actorUserId, entityType, entityId);
        if (mediaIds == null || mediaIds.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_IDS_REQUIRED", "At least one mediaId is required");
        }

        Set<Long> uniqueIds = new HashSet<>();
        for (Long mediaId : mediaIds) {
            if (mediaId == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_ID_REQUIRED", "Media ID must not be null");
            }
            if (!uniqueIds.add(mediaId)) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_DUPLICATE_ID",
                    "Duplicate mediaId in detach request: " + mediaId
                );
            }
        }

        // 1. Lock target entity first
        lockAndAuthorizeTargetEntity(actorUserId, entityType, entityId);

        // 2. Lock media_files in ascending ID order
        List<Long> sortedIds = uniqueIds.stream().sorted().toList();
        List<MediaFile> lockedMedia = mediaFileRepository.findAllByIdInForUpdateOrderByIdAsc(sortedIds);
        if (lockedMedia.size() != sortedIds.size()) {
            throw new ResourceNotFoundException("MEDIA_NOT_FOUND", "One or more media files were not found");
        }

        List<MediaLink> targetLinks = mediaLinkRepository.findByEntityTypeAndEntityIdAndMediaIdIn(
            entityType,
            entityId,
            sortedIds
        );
        if (targetLinks.size() != sortedIds.size()) {
            throw new ResourceNotFoundException(
                "MEDIA_LINK_NOT_FOUND",
                "One or more media links do not exist for the target entity"
            );
        }

        mediaLinkRepository.deleteAllInBatch(targetLinks);
        mediaLinkRepository.flush();

        enqueueDeleteOrRetainDetachedMedia(lockedMedia);
    }

    /**
     * Internal cleanup path for conversation deletion when both participants have deleted.
     * Caller MUST have verified dual deletion and locked Conversation, Participants, and Messages in ascending order.
     */
    @Transactional
    public void detachAllMediaForConversationCleanup(List<Long> sortedMessageIds) {
        detachAllMediaForCascadeCleanup(MediaEntityType.MESSAGE, sortedMessageIds);
    }

    /**
     * Internal cascade cleanup path for parent entity deletion (e.g., Video deletion cleaning up VIDEO_COMMENT media).
     * Caller MUST have authorized and locked the parent entity within the same transaction.
     */
    @Transactional
    public void detachAllMediaForCascadeCleanup(MediaEntityType entityType, Collection<Long> entityIds) {
        if (entityType == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_TARGET_REQUIRED", "Target entityType is required");
        }
        if (entityIds == null || entityIds.isEmpty()) {
            return;
        }

        List<Long> sortedEntityIds = entityIds.stream()
            .filter(id -> id != null)
            .distinct()
            .sorted()
            .toList();
        if (sortedEntityIds.isEmpty()) {
            return;
        }

        List<MediaLink> links = mediaLinkRepository.findByEntityTypeAndEntityIdIn(
            entityType,
            sortedEntityIds
        );
        if (links.isEmpty()) {
            return;
        }

        List<Long> sortedMediaIds = links.stream()
            .map(link -> link.getMedia().getId())
            .distinct()
            .sorted()
            .toList();

        List<MediaFile> lockedMedia = mediaFileRepository.findAllByIdInForUpdateOrderByIdAsc(sortedMediaIds);
        mediaLinkRepository.deleteAllInBatch(links);
        mediaLinkRepository.flush();

        enqueueDeleteOrRetainDetachedMedia(lockedMedia);
    }

    private void enqueueDeleteOrRetainDetachedMedia(List<MediaFile> lockedMedia) {
        LocalDateTime now = LocalDateTime.now(clock);
        int graceMinutes = cleanupProperties != null ? Math.max(0, cleanupProperties.getDeleteGraceMinutes()) : 60;
        LocalDateTime eligibleAt = now.plusMinutes(graceMinutes);
        List<MediaDeleteOutbox> outboxEntries = new ArrayList<>();

        for (MediaFile media : lockedMedia) {
            if (mediaLinkRepository.existsByMediaId(media.getId())) {
                media.setStatus(MediaStatus.ATTACHED);
                continue;
            }
            if (Boolean.TRUE.equals(media.getSnapshotProtected())) {
                media.setStatus(MediaStatus.RETAINED);
                media.setExpiresAt(null);
                media.setUploadToken(null);
            } else {
                media.setStatus(MediaStatus.PENDING_DELETE);
                media.setExpiresAt(null);
                media.setUploadToken(null);
                if (!outboxRepository.existsByMediaId(media.getId())) {
                    outboxEntries.add(MediaDeleteOutbox.builder()
                        .media(media)
                        .visibility(media.getVisibility())
                        .storageKey(media.getStorageKey())
                        .status(MediaDeleteOutboxStatus.PENDING)
                        .retryCount(0)
                        .nextRetryAt(eligibleAt)
                        .build());
                }
            }
        }

        mediaFileRepository.saveAllAndFlush(lockedMedia);
        if (!outboxEntries.isEmpty()) {
            outboxRepository.saveAllAndFlush(outboxEntries);
        }
    }

    private void validateTargetArguments(Long actorUserId, MediaEntityType entityType, Long entityId) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        if (entityType == null || entityId == null) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MEDIA_TARGET_REQUIRED",
                "Target entityType and entityId are required"
            );
        }
    }

    private void lockAndAuthorizeTargetEntity(Long actorUserId, MediaEntityType entityType, Long entityId) {
        switch (entityType) {
            case USER -> {
                User user = userRepository.lockByIdForUpdate(entityId)
                    .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
                    .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
                if (!user.getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another user's media");
                }
            }
            case STORE -> {
                Store store = storeRepository.lockByIdForUpdate(entityId)
                    .filter(s -> s.getDeletedAt() == null)
                    .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found"));
                if (!store.getUser().getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another seller's store media");
                }
            }
            case PRODUCT -> {
                Product product = productRepository.lockByIdForUpdate(entityId)
                    .filter(p -> p.getDeletedAt() == null)
                    .orElseThrow(() -> new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Product not found"));
                if (!product.getStore().getUser().getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another seller's product media");
                }
            }
            case RETURN_REQUEST -> {
                ReturnRequest returnRequest = returnRequestRepository.lockByIdForUpdate(entityId)
                    .orElseThrow(() -> new ResourceNotFoundException("RETURN_NOT_FOUND", "Return request not found"));
                if (!returnRequest.getCustomer().getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another customer's return evidence");
                }
            }
            case PRODUCT_REVIEW -> {
                ProductReview review = productReviewRepository.lockByIdForUpdate(entityId)
                    .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Product review not found"));
                if (!review.getUser().getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another customer's review media");
                }
            }
            case STORE_REVIEW -> {
                StoreReview review = storeReviewRepository.lockByIdForUpdate(entityId)
                    .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Store review not found"));
                if (!review.getUser().getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another customer's review media");
                }
            }
            case VIDEO -> {
                Video video = videoRepository.lockByIdForUpdate(entityId)
                    .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));
                if (!video.getUser().getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another user's video media");
                }
            }
            case MESSAGE -> {
                Message message = messageRepository.lockByIdForUpdate(entityId)
                    .orElseThrow(() -> new ResourceNotFoundException("MESSAGE_NOT_FOUND", "Message not found"));
                if (!message.getSender().getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another user's message media");
                }
                Long conversationId = message.getConversation().getId();
                if (!conversationParticipantRepository.existsActiveMember(conversationId, actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You are not an active member of this conversation");
                }
            }
            case SOCIAL_POST -> {
                SocialPost post = socialPostRepository.lockByIdForUpdate(entityId)
                    .filter(p -> p.getStatus() != SocialPostStatus.DELETED)
                    .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));
                if (!post.getAuthorUser().getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another user's post media");
                }
            }
            case SOCIAL_COMMENT -> {
                SocialComment comment = socialCommentRepository.lockByIdForUpdate(entityId)
                    .filter(c -> c.getStatus() != SocialCommentStatus.DELETED)
                    .orElseThrow(() -> new ResourceNotFoundException("COMMENT_NOT_FOUND", "Social comment not found"));
                if (!comment.getAuthorUser().getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another user's comment media");
                }
            }
            case VIDEO_COMMENT -> {
                VideoComment comment = videoCommentRepository.lockByIdForUpdate(entityId)
                    .orElseThrow(() -> new ResourceNotFoundException("VIDEO_COMMENT_NOT_FOUND", "Video comment not found"));
                if (!comment.getUser().getId().equals(actorUserId)) {
                    throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Cannot modify another user's video comment media");
                }
            }
        }
    }

    private boolean isPurposeCompatibleWithEntityType(MediaPurpose purpose, MediaEntityType entityType) {
        return switch (entityType) {
            case USER -> purpose == MediaPurpose.USER_AVATAR;
            case STORE -> purpose == MediaPurpose.STORE_LOGO || purpose == MediaPurpose.STORE_COVER;
            case PRODUCT -> purpose == MediaPurpose.PRODUCT_IMAGE;
            case RETURN_REQUEST -> purpose == MediaPurpose.RETURN_EVIDENCE;
            case PRODUCT_REVIEW -> purpose == MediaPurpose.PRODUCT_REVIEW;
            case STORE_REVIEW -> purpose == MediaPurpose.STORE_REVIEW;
            case VIDEO -> purpose == MediaPurpose.VIDEO_SHOPPING;
            case MESSAGE -> purpose == MediaPurpose.CHAT_MEDIA;
            case SOCIAL_POST -> purpose == MediaPurpose.SOCIAL_POST;
            case SOCIAL_COMMENT -> purpose == MediaPurpose.SOCIAL_COMMENT;
            case VIDEO_COMMENT -> purpose == MediaPurpose.VIDEO_COMMENT;
        };
    }

    private void validateEntityMediaLimits(
        MediaEntityType entityType,
        Long entityId,
        Map<MediaPurpose, Map<MediaType, Integer>> incomingCounts
    ) {
        if (entityType == MediaEntityType.MESSAGE || entityType == MediaEntityType.SOCIAL_POST) {
            int totalIncoming = incomingCounts.values().stream()
                .flatMap(m -> m.values().stream())
                .mapToInt(Integer::intValue)
                .sum();
            long existingTotal = mediaLinkRepository.countByEntityTypeAndEntityId(entityType, entityId);
            if (existingTotal + totalIncoming > 5) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_ATTACHMENT_LIMIT_EXCEEDED",
                    "Exceeded total media attachment limit for " + entityType + ": max 5"
                );
            }
        } else if (entityType == MediaEntityType.SOCIAL_COMMENT) {
            int totalIncoming = incomingCounts.values().stream()
                .flatMap(m -> m.values().stream())
                .mapToInt(Integer::intValue)
                .sum();
            long existingTotal = mediaLinkRepository.countByEntityTypeAndEntityId(entityType, entityId);
            if (existingTotal + totalIncoming > 2) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_ATTACHMENT_LIMIT_EXCEEDED",
                    "Exceeded total media attachment limit for " + entityType + ": max 2"
                );
            }
        } else if (entityType == MediaEntityType.VIDEO_COMMENT) {
            int totalIncoming = incomingCounts.values().stream()
                .flatMap(m -> m.values().stream())
                .mapToInt(Integer::intValue)
                .sum();
            long existingTotal = mediaLinkRepository.countByEntityTypeAndEntityId(entityType, entityId);
            if (existingTotal + totalIncoming > 1) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_ATTACHMENT_LIMIT_EXCEEDED",
                    "Exceeded total media attachment limit for " + entityType + ": max 1"
                );
            }
        }

        for (Map.Entry<MediaPurpose, Map<MediaType, Integer>> entry : incomingCounts.entrySet()) {
            MediaPurpose purpose = entry.getKey();
            for (Map.Entry<MediaType, Integer> typeEntry : entry.getValue().entrySet()) {
                MediaType mediaType = typeEntry.getKey();
                int incoming = typeEntry.getValue();
                int maxAllowed = maxAllowedForPurposeAndType(purpose, mediaType);
                long existing = mediaLinkRepository.countByEntityAndPurposeAndMediaType(
                    entityType,
                    entityId,
                    purpose,
                    mediaType
                );
                if (existing + incoming > maxAllowed) {
                    throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "MEDIA_ATTACHMENT_LIMIT_EXCEEDED",
                        "Exceeded limit for " + purpose + " (" + mediaType + "): max " + maxAllowed
                    );
                }
            }
        }
    }

    private int maxAllowedForPurposeAndType(MediaPurpose purpose, MediaType mediaType) {
        return switch (purpose) {
            case USER_AVATAR, STORE_LOGO, STORE_COVER -> mediaType == MediaType.IMAGE ? 1 : 0;
            case PRODUCT_IMAGE -> mediaType == MediaType.IMAGE ? 10 : 0;
            case PRODUCT_REVIEW, STORE_REVIEW, RETURN_EVIDENCE, CHAT_MEDIA, SOCIAL_POST -> mediaType == MediaType.IMAGE ? 5 : 1;
            case SOCIAL_COMMENT, VIDEO_COMMENT -> (mediaType == MediaType.IMAGE || mediaType == MediaType.VIDEO) ? 1 : 0;
            case VIDEO_SHOPPING -> mediaType == MediaType.VIDEO ? 1 : 0;
        };
    }
}
