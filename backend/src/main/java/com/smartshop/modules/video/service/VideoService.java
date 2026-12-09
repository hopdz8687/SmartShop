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
import com.smartshop.modules.catalog.service.ProductService;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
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
import com.smartshop.modules.video.dto.CreateVideoRequest;
import com.smartshop.modules.video.dto.VideoFeedResponse;
import com.smartshop.modules.video.dto.VideoMediaSummary;
import com.smartshop.modules.video.dto.VideoProductSummary;
import com.smartshop.modules.video.dto.VideoPublisherSummary;
import com.smartshop.modules.video.dto.VideoResponse;
import com.smartshop.modules.video.entity.Video;
import com.smartshop.modules.video.repository.VideoCommentLikeRepository;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoLikeRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class VideoService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final int DEFAULT_FEED_SIZE = 10;
    private static final int MAX_FEED_SIZE = 20;
    private static final int DEFAULT_MY_VIDEOS_SIZE = 10;
    private static final int MAX_MY_VIDEOS_SIZE = 20;
    private static final int MAX_CAPTION_LENGTH = 2000;

    private final VideoRepository videoRepository;
    private final VideoLikeRepository videoLikeRepository;
    private final VideoCommentRepository videoCommentRepository;
    private final VideoCommentLikeRepository videoCommentLikeRepository;
    private final UserRepository userRepository;
    private final ProductService productService;
    private final ProductVariantRepository productVariantRepository;
    private final ProductImageRepository productImageRepository;
    private final MediaLinkService mediaLinkService;
    private final MediaLinkRepository mediaLinkRepository;
    private final StorageProvider storageProvider;

    public VideoService(
        VideoRepository videoRepository,
        VideoLikeRepository videoLikeRepository,
        VideoCommentRepository videoCommentRepository,
        VideoCommentLikeRepository videoCommentLikeRepository,
        UserRepository userRepository,
        ProductService productService,
        ProductVariantRepository productVariantRepository,
        ProductImageRepository productImageRepository,
        MediaLinkService mediaLinkService,
        MediaLinkRepository mediaLinkRepository,
        StorageProvider storageProvider
    ) {
        this.videoRepository = videoRepository;
        this.videoLikeRepository = videoLikeRepository;
        this.videoCommentRepository = videoCommentRepository;
        this.videoCommentLikeRepository = videoCommentLikeRepository;
        this.userRepository = userRepository;
        this.productService = productService;
        this.productVariantRepository = productVariantRepository;
        this.productImageRepository = productImageRepository;
        this.mediaLinkService = mediaLinkService;
        this.mediaLinkRepository = mediaLinkRepository;
        this.storageProvider = storageProvider;
    }

    @Transactional
    public VideoResponse publishVideo(Long publisherUserId, CreateVideoRequest request) {
        if (publisherUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        User publisher = userRepository.findById(publisherUserId)
            .filter(u -> u.getDeletedAt() == null && u.getStatus() == UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        String normalizedCaption = normalizeCaption(request.getCaption());

        Product taggedProduct = null;
        if (request.getProductId() != null) {
            taggedProduct = productService.getEligiblePublicProduct(request.getProductId());
        }

        Video video = Video.builder()
            .user(publisher)
            .product(taggedProduct)
            .caption(normalizedCaption)
            .build();
        Video saved = videoRepository.saveAndFlush(video);

        mediaLinkService.attachMedia(
            publisherUserId,
            MediaEntityType.VIDEO,
            saved.getId(),
            List.of(new MediaAttachItem(request.getMediaId(), 0))
        );

        return hydrateVideos(List.of(saved), publisherUserId).get(0);
    }

    @Transactional(readOnly = true)
    public VideoFeedResponse getPublicFeed(String cursor, Integer size, Long viewerUserId) {
        int effectiveSize = resolveBoundedSize(size, DEFAULT_FEED_SIZE, MAX_FEED_SIZE);
        Pageable fetchLimit = PageRequest.of(0, effectiveSize + 1);

        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        List<Video> rows;
        if (cursor == null || cursor.isBlank()) {
            rows = videoRepository.findFeedFirstPage(now, fetchLimit);
        } else {
            DecodedCursor decoded = decodeCursor(cursor, now);
            rows = videoRepository.findFeedAfterCursorV2(
                decoded.effectivePinned(),
                decoded.effectivePriority(),
                decoded.createdAt(),
                decoded.id(),
                now,
                fetchLimit
            );
        }

        boolean hasNext = rows.size() > effectiveSize;
        List<Video> slice = hasNext ? rows.subList(0, effectiveSize) : rows;

        String nextCursor = null;
        if (hasNext && !slice.isEmpty()) {
            Video last = slice.get(slice.size() - 1);
            nextCursor = encodeCursorV2(last, now);
        }

        List<VideoResponse> items = hydrateVideos(slice, viewerUserId);
        return VideoFeedResponse.builder()
            .items(items)
            .nextCursor(nextCursor)
            .hasNext(hasNext)
            .build();
    }

    @Transactional(readOnly = true)
    public VideoResponse getPublicVideoDetail(Long videoId, Long viewerUserId) {
        Video video = videoRepository.findWithDetailsById(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));
        return hydrateVideos(List.of(video), viewerUserId).get(0);
    }

    @Transactional(readOnly = true)
    public Page<VideoResponse> getMyVideos(Long userId, Integer page, Integer size) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        return loadUserVideosPage(userId, userId, page, size);
    }

    @Transactional(readOnly = true)
    public Page<VideoResponse> getPublicUserVideos(Long userId, Long viewerUserId, Integer page, Integer size) {
        userRepository.findByIdAndStatusAndDeletedAtIsNull(userId, UserStatus.ACTIVE)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));
        return loadUserVideosPage(userId, viewerUserId, page, size);
    }

    private Page<VideoResponse> loadUserVideosPage(Long targetUserId, Long viewerUserId, Integer page, Integer size) {
        int effectivePage = page == null ? 0 : page;
        if (effectivePage < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page index must be >= 0");
        }
        int effectiveSize = resolveBoundedSize(size, DEFAULT_MY_VIDEOS_SIZE, MAX_MY_VIDEOS_SIZE);
        Pageable pageable = PageRequest.of(effectivePage, effectiveSize);

        Page<Video> videoPage = videoRepository.findByUserIdOrderByCreatedAtDescIdDesc(targetUserId, pageable);
        List<VideoResponse> hydrated = hydrateVideos(videoPage.getContent(), viewerUserId);
        return new PageImpl<>(hydrated, pageable, videoPage.getTotalElements());
    }

    @Transactional
    public void deleteVideo(Long actorUserId, Long videoId) {
        if (actorUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }

        Video video = videoRepository.lockByIdForUpdate(videoId)
            .orElseThrow(() -> new ResourceNotFoundException("VIDEO_NOT_FOUND", "Video not found"));

        if (!video.getUser().getId().equals(actorUserId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "You do not have permission to delete this video");
        }

        List<MediaLink> mediaLinks = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.VIDEO,
            videoId
        );
        if (!mediaLinks.isEmpty()) {
            List<Long> mediaIds = mediaLinks.stream()
                .map(link -> link.getMedia().getId())
                .toList();
            mediaLinkService.detachMedia(actorUserId, MediaEntityType.VIDEO, videoId, mediaIds);
        }

        List<Long> commentIds = videoCommentRepository.findIdsByVideoIdOrderByIdAsc(videoId);
        if (!commentIds.isEmpty()) {
            mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.VIDEO_COMMENT, commentIds);
        }

        videoLikeRepository.deleteByVideoId(videoId);
        videoCommentLikeRepository.deleteByVideoId(videoId);
        videoCommentRepository.deleteRepliesByVideoId(videoId);
        videoCommentRepository.deleteByVideoId(videoId);
        videoRepository.delete(video);
        videoRepository.flush();
    }

    private List<VideoResponse> hydrateVideos(List<Video> videos, Long viewerUserId) {
        if (videos.isEmpty()) {
            return List.of();
        }

        List<Long> videoIds = videos.stream().map(Video::getId).toList();

        Map<Long, VideoMediaSummary> mediaByVideoId = loadVideoMedia(videoIds);
        Map<Long, Long> likeCounts = toCountMap(videoLikeRepository.countByVideoIdIn(videoIds));
        Map<Long, Long> commentCounts = toCountMap(videoCommentRepository.countByVideoIdIn(videoIds));
        Set<Long> likedVideoIds = viewerUserId == null
            ? Set.of()
            : new HashSet<>(videoLikeRepository.findLikedVideoIdsByUserIdAndVideoIdIn(viewerUserId, videoIds));

        List<Long> eligibleProductIds = videos.stream()
            .map(Video::getProduct)
            .filter(this::isProductPubliclyEligible)
            .map(Product::getId)
            .distinct()
            .toList();

        Map<Long, BigDecimal> minPrices = new HashMap<>();
        Map<Long, String> primaryImages = new HashMap<>();
        if (!eligibleProductIds.isEmpty()) {
            for (ProductVariant v : productVariantRepository.findByProductIdInAndStatus(eligibleProductIds, VariantStatus.ACTIVE)) {
                minPrices.merge(v.getProduct().getId(), v.getPrice(), BigDecimal::min);
            }
            primaryImages = resolvePrimaryProductImages(eligibleProductIds);
        }

        Map<Long, String> finalPrimaryImages = primaryImages;
        return videos.stream().map(video -> {
            User publisher = video.getUser();
            VideoPublisherSummary publisherSummary = VideoPublisherSummary.builder()
                .id(publisher.getId())
                .fullName(publisher.getFullName())
                .avatarUrl(publisher.getAvatarUrl())
                .build();

            VideoProductSummary productSummary = null;
            Product product = video.getProduct();
            if (isProductPubliclyEligible(product)) {
                productSummary = VideoProductSummary.builder()
                    .id(product.getId())
                    .name(product.getName())
                    .slug(product.getSlug())
                    .minPrice(minPrices.get(product.getId()))
                    .primaryImageUrl(finalPrimaryImages.get(product.getId()))
                    .build();
            }

            return VideoResponse.builder()
                .id(video.getId())
                .caption(video.getCaption())
                .createdAt(video.getCreatedAt())
                .publisher(publisherSummary)
                .media(mediaByVideoId.get(video.getId()))
                .product(productSummary)
                .likeCount(likeCounts.getOrDefault(video.getId(), 0L))
                .commentCount(commentCounts.getOrDefault(video.getId(), 0L))
                .likedByMe(likedVideoIds.contains(video.getId()))
                .build();
        }).toList();
    }

    private Map<Long, VideoMediaSummary> loadVideoMedia(List<Long> videoIds) {
        List<MediaLink> links = mediaLinkRepository.findEntityMediaLinksByEntityIds(
            MediaEntityType.VIDEO,
            videoIds,
            MediaVisibility.PUBLIC,
            MediaPurpose.VIDEO_SHOPPING,
            MediaStatus.ATTACHED
        );
        Map<Long, VideoMediaSummary> result = new HashMap<>();
        for (MediaLink link : links) {
            result.computeIfAbsent(link.getEntityId(), ignored -> VideoMediaSummary.builder()
                .mediaId(link.getMedia().getId())
                .url(storageProvider.buildPublicUrl(link.getMedia().getStorageKey()))
                .mimeType(link.getMedia().getMimeType())
                .sizeBytes(link.getMedia().getSizeBytes())
                .build());
        }
        return result;
    }

    private Map<Long, String> resolvePrimaryProductImages(List<Long> productIds) {
        Map<Long, String> images = new HashMap<>();
        for (ProductImage img : productImageRepository.findByProductIdInAndIsPrimaryTrue(productIds)) {
            images.putIfAbsent(img.getProduct().getId(), img.getImageUrl());
        }
        List<Long> missingIds = productIds.stream()
            .filter(id -> !images.containsKey(id))
            .toList();
        if (!missingIds.isEmpty()) {
            List<MediaLink> links = mediaLinkRepository.findEntityMediaLinksByEntityIds(
                MediaEntityType.PRODUCT,
                missingIds,
                MediaVisibility.PUBLIC,
                MediaPurpose.PRODUCT_IMAGE,
                MediaStatus.ATTACHED
            );
            for (MediaLink link : links) {
                images.computeIfAbsent(
                    link.getEntityId(),
                    ignored -> storageProvider.buildPublicUrl(link.getMedia().getStorageKey())
                );
            }
        }
        return images;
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

    private Map<Long, Long> toCountMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            Long id = ((Number) row[0]).longValue();
            Long count = ((Number) row[1]).longValue();
            map.put(id, count);
        }
        return map;
    }

    private int resolveBoundedSize(Integer requestedSize, int defaultSize, int maxSize) {
        int effective = requestedSize == null ? defaultSize : requestedSize;
        if (effective <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE_SIZE", "Page size must be > 0");
        }
        return Math.min(effective, maxSize);
    }

    private String normalizeCaption(String rawCaption) {
        if (rawCaption == null) {
            return null;
        }
        String trimmed = rawCaption.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_CAPTION_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "VIDEO_CAPTION_TOO_LONG",
                "Caption must not exceed " + MAX_CAPTION_LENGTH + " characters"
            );
        }
        return trimmed;
    }

    private int resolveEffectivePinned(Video video, LocalDateTime now) {
        boolean activeWindow = video.getPriorityUntil() == null || video.getPriorityUntil().isAfter(now);
        return (video.isPinned() && activeWindow) ? 1 : 0;
    }

    private int resolveEffectivePriority(Video video, LocalDateTime now) {
        boolean activeWindow = video.getPriorityUntil() == null || video.getPriorityUntil().isAfter(now);
        return (video.getPriorityLevel() > 0 && activeWindow) ? video.getPriorityLevel() : 0;
    }

    private String encodeCursorV2(Video video, LocalDateTime now) {
        int effectivePinned = resolveEffectivePinned(video, now);
        int effectivePriority = resolveEffectivePriority(video, now);
        String raw = "v2|" + effectivePinned + "|" + effectivePriority + "|" + video.getCreatedAt() + "|" + video.getId();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private DecodedCursor decodeCursor(String cursor, LocalDateTime now) {
        try {
            String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            if (decoded.startsWith("v2|")) {
                String[] parts = decoded.split("\\|");
                if (parts.length != 5) {
                    throw new IllegalArgumentException("Invalid v2 cursor format");
                }
                int pinned = Integer.parseInt(parts[1]);
                int priority = Integer.parseInt(parts[2]);
                if ((pinned != 0 && pinned != 1) || priority < 0 || priority > 1000) {
                    throw new IllegalArgumentException("Invalid v2 cursor values");
                }
                LocalDateTime createdAt = LocalDateTime.parse(parts[3]);
                Long id = Long.parseLong(parts[4]);
                return new DecodedCursor(pinned, priority, createdAt, id);
            }
            // Backward-compatible V1 cursor: <createdAt>|<id> -> resolve actual effective Pin/Priority at query time
            int sep = decoded.indexOf('|');
            if (sep <= 0 || sep == decoded.length() - 1) {
                throw new IllegalArgumentException("Missing separator");
            }
            LocalDateTime createdAt = LocalDateTime.parse(decoded.substring(0, sep));
            Long id = Long.parseLong(decoded.substring(sep + 1));
            return videoRepository.findById(id)
                .map(video -> new DecodedCursor(
                    resolveEffectivePinned(video, now),
                    resolveEffectivePriority(video, now),
                    createdAt,
                    id
                ))
                .orElseGet(() -> new DecodedCursor(0, 0, createdAt, id));
        } catch (RuntimeException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_CURSOR", "Invalid feed cursor");
        }
    }

    private record DecodedCursor(int effectivePinned, int effectivePriority, LocalDateTime createdAt, Long id) {
    }
}
