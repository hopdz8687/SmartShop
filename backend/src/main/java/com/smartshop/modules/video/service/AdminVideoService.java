package com.smartshop.modules.video.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductImage;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.video.dto.AdminVideoDetailResponse;
import com.smartshop.modules.video.dto.AdminVideoPriorityResponse;
import com.smartshop.modules.video.dto.AdminVideoSummaryResponse;
import com.smartshop.modules.video.dto.UpdateVideoPriorityRequest;
import com.smartshop.modules.video.dto.VideoCommentResponse;
import com.smartshop.modules.video.dto.VideoMediaSummary;
import com.smartshop.modules.video.dto.VideoModerationLogResponse;
import com.smartshop.modules.video.dto.VideoProductSummary;
import com.smartshop.modules.video.dto.VideoPublisherSummary;
import com.smartshop.modules.video.entity.Video;
import com.smartshop.modules.video.entity.VideoComment;
import com.smartshop.modules.video.entity.VideoModerationAction;
import com.smartshop.modules.video.entity.VideoModerationLog;
import com.smartshop.modules.video.entity.VideoModerationTargetType;
import com.smartshop.modules.video.repository.VideoCommentLikeRepository;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoLikeRepository;
import com.smartshop.modules.video.repository.VideoModerationLogRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

@Service
public class AdminVideoService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_REASON_LENGTH = 1000;
    private static final int CAPTION_PREVIEW_MAX_LENGTH = 200;
    private static final int MAX_STATE_LENGTH = 500;

    private final VideoRepository videoRepository;
    private final VideoLikeRepository videoLikeRepository;
    private final VideoCommentRepository videoCommentRepository;
    private final VideoCommentLikeRepository videoCommentLikeRepository;
    private final VideoModerationLogRepository videoModerationLogRepository;
    private final MediaLinkService mediaLinkService;
    private final MediaLinkRepository mediaLinkRepository;
    private final StorageProvider storageProvider;
    private final UserRepository userRepository;
    private final ProductVariantRepository productVariantRepository;
    private final ProductImageRepository productImageRepository;
    private final VideoInteractionService videoInteractionService;

    public AdminVideoService(
        VideoRepository videoRepository,
        VideoLikeRepository videoLikeRepository,
        VideoCommentRepository videoCommentRepository,
        VideoCommentLikeRepository videoCommentLikeRepository,
        VideoModerationLogRepository videoModerationLogRepository,
        MediaLinkService mediaLinkService,
        MediaLinkRepository mediaLinkRepository,
        StorageProvider storageProvider,
        UserRepository userRepository,
        ProductVariantRepository productVariantRepository,
        ProductImageRepository productImageRepository,
        VideoInteractionService videoInteractionService
    ) {
        this.videoRepository = videoRepository;
        this.videoLikeRepository = videoLikeRepository;
        this.videoCommentRepository = videoCommentRepository;
        this.videoCommentLikeRepository = videoCommentLikeRepository;
        this.videoModerationLogRepository = videoModerationLogRepository;
        this.mediaLinkService = mediaLinkService;
        this.mediaLinkRepository = mediaLinkRepository;
        this.storageProvider = storageProvider;
        this.userRepository = userRepository;
        this.productVariantRepository = productVariantRepository;
        this.productImageRepository = productImageRepository;
        this.videoInteractionService = videoInteractionService;
    }

    @Transactional(readOnly = true)
    public Page<AdminVideoSummaryResponse> listVideos(
        Long adminUserId,
        String keyword,
        Long userId,
        Long productId,
        Boolean pinnedOnly,
        Integer page,
        Integer size,
        String sort
    ) {
        requireActiveUser(adminUserId);
        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);
        String normalizedKeyword = normalizeKeyword(keyword);
        String effectiveSort = (sort == null || sort.isBlank())
            ? "newest"
            : sort.trim().toLowerCase(Locale.ROOT);
        LocalDateTime now = LocalDateTime.now(APP_ZONE);

        Page<Video> videoPage = switch (effectiveSort) {
            case "newest" -> videoRepository.findAllForAdmin(
                normalizedKeyword,
                userId,
                productId,
                pinnedOnly,
                now,
                PageRequest.of(effectivePage, effectiveSize, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))
            );
            case "oldest" -> videoRepository.findAllForAdmin(
                normalizedKeyword,
                userId,
                productId,
                pinnedOnly,
                now,
                PageRequest.of(effectivePage, effectiveSize, Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id")))
            );
            case "priority" -> videoRepository.findAllForAdminOrderByPriority(
                normalizedKeyword,
                userId,
                productId,
                pinnedOnly,
                now,
                PageRequest.of(effectivePage, effectiveSize)
            );
            default -> throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_SORT",
                "Sort must be one of: newest, oldest, priority"
            );
        };

        if (videoPage.isEmpty()) {
            return Page.empty(videoPage.getPageable());
        }

        List<Video> videos = videoPage.getContent();
        List<Long> videoIds = videos.stream().map(Video::getId).toList();
        Map<Long, VideoMediaSummary> mediaByVideoId = loadVideoMedia(videoIds);
        Map<Long, Long> likeCounts = toCountMap(videoLikeRepository.countByVideoIdIn(videoIds));
        Map<Long, Long> commentCounts = toCountMap(videoCommentRepository.countByVideoIdIn(videoIds));
        Map<Long, VideoProductSummary> productsById = loadProductSummaries(videos);

        return videoPage.map(video -> {
            boolean active = isPriorityActive(video, now);
            VideoProductSummary productSummary = video.getProduct() != null
                ? productsById.get(video.getProduct().getId())
                : null;
            return AdminVideoSummaryResponse.builder()
                .id(video.getId())
                .captionPreview(truncate(video.getCaption(), CAPTION_PREVIEW_MAX_LENGTH))
                .createdAt(video.getCreatedAt())
                .updatedAt(video.getUpdatedAt())
                .publisher(VideoPublisherSummary.builder()
                    .id(video.getUser().getId())
                    .fullName(video.getUser().getFullName())
                    .avatarUrl(video.getUser().getAvatarUrl())
                    .build())
                .media(mediaByVideoId.get(video.getId()))
                .product(productSummary)
                .likeCount(likeCounts.getOrDefault(video.getId(), 0L))
                .commentCount(commentCounts.getOrDefault(video.getId(), 0L))
                .pinned(video.isPinned())
                .priorityLevel(video.getPriorityLevel())
                .priorityUntil(video.getPriorityUntil())
                .priorityActive(active)
                .build();
        });
    }

    @Transactional(readOnly = true)
    public AdminVideoDetailResponse getVideoDetail(Long adminUserId, Long videoId) {
        requireActiveUser(adminUserId);
        if (videoId == null || videoId <= 0) {
            throw new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found");
        }
        Video video = videoRepository.findWithDetailsById(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));

        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        Map<Long, VideoMediaSummary> mediaByVideoId = loadVideoMedia(List.of(videoId));
        long likeCount = videoLikeRepository.countByVideoId(videoId);
        long commentCount = videoCommentRepository.countByVideoId(videoId);
        Map<Long, VideoProductSummary> productsById = loadProductSummaries(List.of(video));

        Long updatedById = video.getPriorityUpdatedBy() != null ? video.getPriorityUpdatedBy().getId() : null;
        String updatedByName = null;
        if (updatedById != null) {
            updatedByName = userRepository.findById(updatedById).map(User::getFullName).orElse(null);
        }

        return AdminVideoDetailResponse.builder()
            .id(video.getId())
            .caption(video.getCaption())
            .createdAt(video.getCreatedAt())
            .updatedAt(video.getUpdatedAt())
            .publisher(VideoPublisherSummary.builder()
                .id(video.getUser().getId())
                .fullName(video.getUser().getFullName())
                .avatarUrl(video.getUser().getAvatarUrl())
                .build())
            .media(mediaByVideoId.get(videoId))
            .product(video.getProduct() != null ? productsById.get(video.getProduct().getId()) : null)
            .likeCount(likeCount)
            .commentCount(commentCount)
            .pinned(video.isPinned())
            .priorityLevel(video.getPriorityLevel())
            .priorityUntil(video.getPriorityUntil())
            .priorityActive(isPriorityActive(video, now))
            .priorityUpdatedAt(video.getPriorityUpdatedAt())
            .priorityUpdatedById(updatedById)
            .priorityUpdatedByName(updatedByName)
            .build();
    }

    @Transactional(readOnly = true)
    public Page<VideoCommentResponse> getVideoComments(
        Long adminUserId,
        Long videoId,
        Integer page,
        Integer size
    ) {
        requireActiveUser(adminUserId);
        if (videoId == null || videoId <= 0) {
            throw new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found");
        }
        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);
        return videoInteractionService.getComments(videoId, null, effectivePage, effectiveSize, null);
    }

    @Transactional(readOnly = true)
    public Page<VideoModerationLogResponse> getModerationLogs(
        Long adminUserId,
        VideoModerationTargetType targetType,
        Long targetId,
        Long actorUserId,
        VideoModerationAction action,
        Integer page,
        Integer size
    ) {
        requireActiveUser(adminUserId);
        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);

        Page<VideoModerationLog> logs = videoModerationLogRepository.findFiltered(
            targetType,
            targetId,
            actorUserId,
            action,
            PageRequest.of(effectivePage, effectiveSize)
        );
        if (logs.isEmpty()) {
            return Page.empty(logs.getPageable());
        }

        List<Long> userIds = logs.getContent().stream()
            .flatMap(log -> Stream.of(log.getActorUser().getId(), log.getTargetAuthorUser().getId()))
            .distinct()
            .toList();

        Map<Long, String> userNamesById = new HashMap<>(userIds.size());
        for (User user : userRepository.findAllById(userIds)) {
            userNamesById.put(user.getId(), user.getFullName());
        }

        return logs.map(log -> VideoModerationLogResponse.from(
            log,
            userNamesById.get(log.getActorUser().getId()),
            userNamesById.get(log.getTargetAuthorUser().getId())
        ));
    }

    @Transactional
    public VideoModerationLogResponse deleteVideo(Long adminUserId, Long videoId, String reason) {
        User admin = requireActiveUser(adminUserId);
        if (videoId == null || videoId <= 0) {
            throw new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found");
        }
        String normalizedReason = normalizeReason(reason);

        Video video = videoRepository.lockByIdForUpdate(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));

        User targetAuthor = video.getUser();
        Long targetAuthorUserId = targetAuthor.getId();
        String targetAuthorName = targetAuthor.getFullName();
        String adminName = admin.getFullName();
        String beforeState = buildVideoSnapshot(video);

        List<Long> commentIds = videoCommentRepository.lockIdsByVideoIdOrderByIdAsc(videoId);

        mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO, List.of(videoId));
        if (!commentIds.isEmpty()) {
            mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO_COMMENT, commentIds);
        }

        videoLikeRepository.deleteByVideoId(videoId);
        videoCommentLikeRepository.deleteByVideoId(videoId);
        videoCommentRepository.deleteRepliesByVideoId(videoId);
        videoCommentRepository.deleteByVideoId(videoId);
        videoRepository.deleteById(videoId);
        videoRepository.flush();

        VideoModerationLog log = videoModerationLogRepository.saveAndFlush(VideoModerationLog.builder()
            .targetType(VideoModerationTargetType.VIDEO)
            .targetId(videoId)
            .targetAuthorUser(userRepository.getReferenceById(targetAuthorUserId))
            .actorUser(userRepository.getReferenceById(admin.getId()))
            .action(VideoModerationAction.ADMIN_DELETE_VIDEO)
            .beforeState(beforeState)
            .afterState("DELETED")
            .reason(normalizedReason)
            .build());

        return VideoModerationLogResponse.from(log, adminName, targetAuthorName);
    }

    @Transactional
    public VideoModerationLogResponse deleteComment(
        Long adminUserId,
        Long videoId,
        Long commentId,
        String reason
    ) {
        User admin = requireActiveUser(adminUserId);
        if (videoId == null || videoId <= 0) {
            throw new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found");
        }
        if (commentId == null || commentId <= 0) {
            throw new ResourceNotFoundException("VIDEO_COMMENT_NOT_FOUND", "Comment not found");
        }
        String normalizedReason = normalizeReason(reason);

        // Lock order: Video first, Comment second (aligned with VideoInteractionService.createComment).
        videoRepository.lockByIdForUpdate(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));

        VideoComment comment = videoCommentRepository.lockByIdForUpdate(commentId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_COMMENT_NOT_FOUND", "Comment not found"));

        if (!comment.getVideo().getId().equals(videoId)) {
            throw new ResourceNotFoundException("VIDEO_COMMENT_NOT_FOUND", "Comment not found");
        }

        List<Long> replyIds = List.of();
        List<Long> commentIdsToDelete = new ArrayList<>();
        if (comment.getParentCommentId() == null) {
            List<VideoComment> lockedReplies = videoCommentRepository.lockByParentCommentIdOrderByIdAsc(commentId);
            if (!lockedReplies.isEmpty()) {
                replyIds = lockedReplies.stream().map(VideoComment::getId).toList();
                commentIdsToDelete.addAll(replyIds);
            }
        }
        commentIdsToDelete.add(commentId);

        User targetAuthor = comment.getUser();
        Long targetAuthorUserId = targetAuthor.getId();
        String targetAuthorName = targetAuthor.getFullName();
        String adminName = admin.getFullName();
        String beforeState = buildCommentSnapshot(comment, replyIds.size());

        mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO_COMMENT, commentIdsToDelete);
        videoCommentLikeRepository.deleteByCommentIdIn(commentIdsToDelete);
        if (!replyIds.isEmpty()) {
            videoCommentRepository.deleteByIdIn(replyIds);
        }
        videoCommentRepository.deleteById(commentId);
        videoCommentRepository.flush();

        VideoModerationLog log = videoModerationLogRepository.saveAndFlush(VideoModerationLog.builder()
            .targetType(VideoModerationTargetType.VIDEO_COMMENT)
            .targetId(commentId)
            .targetAuthorUser(userRepository.getReferenceById(targetAuthorUserId))
            .actorUser(userRepository.getReferenceById(admin.getId()))
            .action(VideoModerationAction.ADMIN_DELETE_COMMENT)
            .beforeState(beforeState)
            .afterState("DELETED")
            .reason(normalizedReason)
            .build());

        return VideoModerationLogResponse.from(log, adminName, targetAuthorName);
    }

    @Transactional
    public AdminVideoPriorityResponse updateVideoPriority(
        Long adminUserId,
        Long videoId,
        UpdateVideoPriorityRequest request
    ) {
        User admin = requireActiveUser(adminUserId);
        if (videoId == null || videoId <= 0) {
            throw new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found");
        }
        if (request == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Priority update request is required");
        }
        if (request.getPriorityLevel() != null
            && (request.getPriorityLevel() < 0 || request.getPriorityLevel() > 1000)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_PRIORITY_LEVEL",
                "priorityLevel must be between 0 and 1000"
            );
        }

        Video video = videoRepository.lockByIdForUpdate(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));

        boolean oldPinned = video.isPinned();
        int oldLevel = video.getPriorityLevel();
        LocalDateTime oldUntil = video.getPriorityUntil();

        boolean nextPinned = request.getPinned() != null ? request.getPinned() : oldPinned;
        int nextLevel = request.getPriorityLevel() != null ? request.getPriorityLevel() : oldLevel;
        LocalDateTime nextUntil = Boolean.TRUE.equals(request.getClearPriorityUntil())
            ? null
            : (request.getPriorityUntil() != null ? request.getPriorityUntil() : oldUntil);

        VideoModerationAction action;
        if (nextPinned != oldPinned && nextLevel == oldLevel && java.util.Objects.equals(nextUntil, oldUntil)) {
            action = nextPinned ? VideoModerationAction.PIN_VIDEO : VideoModerationAction.UNPIN_VIDEO;
        } else {
            action = VideoModerationAction.UPDATE_PRIORITY;
        }

        return applyPriorityUpdate(admin, video, nextPinned, nextLevel, nextUntil, action, request.getReason());
    }

    @Transactional
    public AdminVideoPriorityResponse resetVideoPriority(Long adminUserId, Long videoId, String reason) {
        User admin = requireActiveUser(adminUserId);
        if (videoId == null || videoId <= 0) {
            throw new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found");
        }
        Video video = videoRepository.lockByIdForUpdate(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));

        return applyPriorityUpdate(
            admin,
            video,
            false,
            0,
            null,
            VideoModerationAction.RESET_PRIORITY,
            reason
        );
    }

    private AdminVideoPriorityResponse applyPriorityUpdate(
        User admin,
        Video video,
        boolean nextPinned,
        int nextLevel,
        LocalDateTime nextUntil,
        VideoModerationAction action,
        String rawReason
    ) {
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        if (nextUntil != null && !nextUntil.isAfter(now)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_PRIORITY_UNTIL",
                "priorityUntil must be in the future"
            );
        }
        String normalizedReason = normalizeReason(rawReason);

        String beforeState = formatPriorityState(video.isPinned(), video.getPriorityLevel(), video.getPriorityUntil());
        String afterState = formatPriorityState(nextPinned, nextLevel, nextUntil);

        video.setPinned(nextPinned);
        video.setPriorityLevel(nextLevel);
        video.setPriorityUntil(nextUntil);
        video.setPriorityUpdatedAt(now);
        video.setPriorityUpdatedBy(admin);
        Video saved = videoRepository.saveAndFlush(video);

        videoModerationLogRepository.saveAndFlush(VideoModerationLog.builder()
            .targetType(VideoModerationTargetType.VIDEO)
            .targetId(saved.getId())
            .targetAuthorUser(saved.getUser())
            .actorUser(admin)
            .action(action)
            .beforeState(beforeState)
            .afterState(afterState)
            .reason(normalizedReason)
            .build());

        return AdminVideoPriorityResponse.from(saved);
    }

    private Map<Long, VideoMediaSummary> loadVideoMedia(List<Long> videoIds) {
        List<MediaLink> links = mediaLinkRepository.findEntityMediaLinksByEntityIds(
            MediaEntityType.VIDEO,
            videoIds,
            MediaVisibility.PUBLIC,
            MediaPurpose.VIDEO_SHOPPING,
            MediaStatus.ATTACHED
        );
        Map<Long, VideoMediaSummary> result = new HashMap<>(links.size());
        for (MediaLink link : links) {
            MediaFile media = link.getMedia();
            result.putIfAbsent(
                link.getEntityId(),
                VideoMediaSummary.builder()
                    .mediaId(media.getId())
                    .url(storageProvider.buildPublicUrl(media.getStorageKey()))
                    .mimeType(media.getMimeType())
                    .sizeBytes(media.getSizeBytes())
                    .build()
            );
        }
        return result;
    }

    private Map<Long, VideoProductSummary> loadProductSummaries(List<Video> videos) {
        List<Long> eligibleIds = videos.stream()
            .map(Video::getProduct)
            .filter(this::isProductPubliclyEligible)
            .map(Product::getId)
            .distinct()
            .toList();
        if (eligibleIds.isEmpty()) {
            return Map.of();
        }

        Map<Long, BigDecimal> minPrices = new HashMap<>();
        for (ProductVariant variant : productVariantRepository.findByProductIdInAndStatus(
            eligibleIds,
            VariantStatus.ACTIVE
        )) {
            minPrices.merge(variant.getProduct().getId(), variant.getPrice(), BigDecimal::min);
        }

        Map<Long, String> primaryImages = new HashMap<>();
        for (ProductImage img : productImageRepository.findByProductIdInAndIsPrimaryTrue(eligibleIds)) {
            primaryImages.putIfAbsent(img.getProduct().getId(), img.getImageUrl());
        }
        List<Long> missingImageIds = eligibleIds.stream()
            .filter(id -> !primaryImages.containsKey(id))
            .toList();
        if (!missingImageIds.isEmpty()) {
            for (MediaLink link : mediaLinkRepository.findEntityMediaLinksByEntityIds(
                MediaEntityType.PRODUCT,
                missingImageIds,
                MediaVisibility.PUBLIC,
                MediaPurpose.PRODUCT_IMAGE,
                MediaStatus.ATTACHED
            )) {
                primaryImages.computeIfAbsent(
                    link.getEntityId(),
                    ignored -> storageProvider.buildPublicUrl(link.getMedia().getStorageKey())
                );
            }
        }

        Map<Long, VideoProductSummary> map = new HashMap<>(eligibleIds.size());
        for (Video v : videos) {
            Product p = v.getProduct();
            if (p != null && isProductPubliclyEligible(p) && !map.containsKey(p.getId())) {
                map.put(p.getId(), VideoProductSummary.builder()
                    .id(p.getId())
                    .name(p.getName())
                    .slug(p.getSlug())
                    .minPrice(minPrices.get(p.getId()))
                    .primaryImageUrl(primaryImages.get(p.getId()))
                    .build());
            }
        }
        return map;
    }

    private boolean isProductPubliclyEligible(Product product) {
        if (product == null) {
            return false;
        }
        return product.getDeletedAt() == null
            && product.getStatus() == ProductStatus.ACTIVE
            && product.getStore() != null
            && product.getStore().getDeletedAt() == null
            && product.getStore().getStatus() == StoreStatus.ACTIVE
            && product.getStore().getUser() != null
            && product.getStore().getUser().getDeletedAt() == null
            && product.getStore().getUser().getStatus() == UserStatus.ACTIVE
            && product.getCategory() != null
            && product.getCategory().getStatus() == CategoryStatus.ACTIVE;
    }

    private boolean isPriorityActive(Video video, LocalDateTime now) {
        return (video.isPinned() || video.getPriorityLevel() > 0)
            && (video.getPriorityUntil() == null || video.getPriorityUntil().isAfter(now));
    }

    private String formatPriorityState(boolean pinned, int level, LocalDateTime until) {
        return String.format(
            "pinned=%s,level=%d,until=%s",
            pinned,
            level,
            until != null ? until.toString() : "NULL"
        );
    }

    private String buildVideoSnapshot(Video video) {
        String caption = truncate(video.getCaption(), 180);
        Long productId = video.getProduct() != null ? video.getProduct().getId() : null;
        String raw = String.format(
            "pinned=%s,level=%d,productId=%s,caption=%s",
            video.isPinned(),
            video.getPriorityLevel(),
            productId != null ? productId : "NULL",
            caption != null ? caption : ""
        );
        return truncate(raw, MAX_STATE_LENGTH);
    }

    private String buildCommentSnapshot(VideoComment comment, int replyCount) {
        String content = truncate(comment.getContent(), 200);
        String raw = String.format(
            "videoId=%d,depth=%d,repliesDeleted=%d,content=%s",
            comment.getVideo().getId(),
            comment.getDepth(),
            replyCount,
            content != null ? content : ""
        );
        return truncate(raw, MAX_STATE_LENGTH);
    }

    private Map<Long, Long> toCountMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return map;
    }

    private String truncate(String text, int maxLength) {
        if (text == null) {
            return null;
        }
        return text.length() <= maxLength ? text : text.substring(0, maxLength);
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String trimmed = keyword.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeReason(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_REASON_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MODERATION_NOTE_TOO_LONG",
                "Moderation reason must not exceed " + MAX_REASON_LENGTH + " characters"
            );
        }
        return trimmed;
    }

    private User requireActiveUser(Long userId) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        return userRepository.findById(userId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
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
