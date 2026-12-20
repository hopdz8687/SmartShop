package com.smartshop.modules.social.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductImage;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.social.dto.AdminSocialCommentNodeResponse;
import com.smartshop.modules.social.dto.AdminSocialPostDetailResponse;
import com.smartshop.modules.social.dto.AdminSocialPostSummaryResponse;
import com.smartshop.modules.social.dto.SocialAuthorSummary;
import com.smartshop.modules.social.dto.SocialPostMediaItem;
import com.smartshop.modules.social.dto.SocialPostProductItem;
import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostProduct;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReactionType;
import com.smartshop.modules.social.entity.SocialReportStatus;
import com.smartshop.modules.social.entity.SocialTargetType;
import com.smartshop.modules.social.repository.SocialCommentRepository;
import com.smartshop.modules.social.repository.SocialPostProductRepository;
import com.smartshop.modules.social.repository.SocialPostReactionRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.social.repository.SocialReportRepository;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class AdminSocialQueryService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MEDIA_PREVIEW_LIMIT = 4;

    private final SocialPostRepository socialPostRepository;
    private final SocialCommentRepository socialCommentRepository;
    private final SocialReportRepository socialReportRepository;
    private final SocialPostReactionRepository socialPostReactionRepository;
    private final SocialPostProductRepository socialPostProductRepository;
    private final MediaLinkRepository mediaLinkRepository;
    private final StorageProvider storageProvider;
    private final UserRepository userRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;
    private final ProductImageRepository productImageRepository;

    public AdminSocialQueryService(
        SocialPostRepository socialPostRepository,
        SocialCommentRepository socialCommentRepository,
        SocialReportRepository socialReportRepository,
        SocialPostReactionRepository socialPostReactionRepository,
        SocialPostProductRepository socialPostProductRepository,
        MediaLinkRepository mediaLinkRepository,
        StorageProvider storageProvider,
        UserRepository userRepository,
        ProductRepository productRepository,
        ProductVariantRepository productVariantRepository,
        ProductImageRepository productImageRepository
    ) {
        this.socialPostRepository = socialPostRepository;
        this.socialCommentRepository = socialCommentRepository;
        this.socialReportRepository = socialReportRepository;
        this.socialPostReactionRepository = socialPostReactionRepository;
        this.socialPostProductRepository = socialPostProductRepository;
        this.mediaLinkRepository = mediaLinkRepository;
        this.storageProvider = storageProvider;
        this.userRepository = userRepository;
        this.productRepository = productRepository;
        this.productVariantRepository = productVariantRepository;
        this.productImageRepository = productImageRepository;
    }

    @Transactional(readOnly = true)
    public Page<AdminSocialPostSummaryResponse> getPostsForAdmin(
        Long adminUserId,
        SocialPostStatus status,
        Long authorUserId,
        String keyword,
        Boolean hasMedia,
        Integer page,
        Integer size,
        String sort
    ) {
        requireActiveUser(adminUserId);
        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);
        Sort effectiveSort = resolveAdminPostSort(sort);
        String normalizedKeyword = normalizeKeyword(keyword);

        Page<SocialPost> postPage = socialPostRepository.findAllForAdmin(
            status,
            authorUserId,
            normalizedKeyword,
            hasMedia,
            PageRequest.of(effectivePage, effectiveSize, effectiveSort)
        );

        if (postPage.isEmpty()) {
            return Page.empty(postPage.getPageable());
        }

        List<Long> postIds = postPage.getContent().stream().map(SocialPost::getId).toList();
        Map<Long, List<SocialPostMediaItem>> mediaPreviewsByPost = new HashMap<>();
        Map<Long, Long> mediaCounts = new HashMap<>();
        List<MediaLink> postMediaLinks = mediaLinkRepository.findEntityMediaLinksByEntityIds(
            MediaEntityType.SOCIAL_POST,
            postIds,
            MediaVisibility.PUBLIC,
            MediaPurpose.SOCIAL_POST,
            MediaStatus.ATTACHED
        );
        for (MediaLink link : postMediaLinks) {
            Long postId = link.getEntityId();
            mediaCounts.merge(postId, 1L, Long::sum);
            List<SocialPostMediaItem> previews = mediaPreviewsByPost.computeIfAbsent(postId, ignored -> new ArrayList<>());
            if (previews.size() < MEDIA_PREVIEW_LIMIT) {
                previews.add(SocialPostMediaItem.builder()
                    .mediaId(link.getMedia().getId())
                    .mediaType(link.getMedia().getMediaType())
                    .mimeType(link.getMedia().getMimeType())
                    .url(storageProvider.buildPublicUrl(link.getMedia().getStorageKey()))
                    .displayOrder(link.getDisplayOrder())
                    .build());
            }
        }
        Map<Long, Long> pendingReportCounts = loadPendingReportCounts(SocialTargetType.POST, postIds);

        return postPage.map(post -> AdminSocialPostSummaryResponse.from(
            post,
            mediaCounts.getOrDefault(post.getId(), 0L),
            pendingReportCounts.getOrDefault(post.getId(), 0L),
            mediaPreviewsByPost.getOrDefault(post.getId(), List.of())
        ));
    }

    @Transactional(readOnly = true)
    public AdminSocialPostDetailResponse getPostDetailForAdmin(Long adminUserId, Long postId) {
        requireActiveUser(adminUserId);
        if (postId == null || postId <= 0) {
            throw new ResourceNotFoundException("POST_NOT_FOUND", "Post not found");
        }

        SocialPost post = socialPostRepository.findWithAuthorById(postId)
            .orElseThrow(() -> new ResourceNotFoundException("POST_NOT_FOUND", "Post not found"));

        List<SocialPostMediaItem> media = loadMediaItems(
            MediaEntityType.SOCIAL_POST,
            MediaPurpose.SOCIAL_POST,
            List.of(postId)
        ).getOrDefault(postId, List.of());

        List<SocialPostProductItem> products = loadTaggedProducts(postId);

        Map<SocialReactionType, Long> breakdown = new EnumMap<>(SocialReactionType.class);
        for (Object[] row : socialPostReactionRepository.countBreakdownByPostIds(List.of(postId))) {
            SocialReactionType type = (SocialReactionType) row[1];
            long count = ((Number) row[2]).longValue();
            if (count > 0) {
                breakdown.put(type, count);
            }
        }

        long pendingReportCount = socialReportRepository.countByTargetTypeAndTargetIdAndStatus(
            SocialTargetType.POST,
            postId,
            SocialReportStatus.PENDING
        );
        long totalReportCount = socialReportRepository.countByTargetTypeAndTargetId(
            SocialTargetType.POST,
            postId
        );

        return AdminSocialPostDetailResponse.from(
            post,
            media,
            products,
            breakdown,
            pendingReportCount,
            totalReportCount
        );
    }

    @Transactional(readOnly = true)
    public Page<AdminSocialCommentNodeResponse> getPostCommentsForAdmin(
        Long adminUserId,
        Long postId,
        Integer page,
        Integer size
    ) {
        requireActiveUser(adminUserId);
        if (postId == null || postId <= 0 || !socialPostRepository.existsById(postId)) {
            throw new ResourceNotFoundException("POST_NOT_FOUND", "Post not found");
        }

        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);

        Page<SocialComment> rootPage = socialCommentRepository
            .findByPostIdAndParentCommentIdIsNullOrderByCreatedAtAscIdAsc(
                postId,
                PageRequest.of(effectivePage, effectiveSize)
            );

        if (rootPage.isEmpty()) {
            return Page.empty(rootPage.getPageable());
        }

        List<SocialComment> roots = rootPage.getContent();
        List<Long> rootIds = roots.stream().map(SocialComment::getId).toList();
        List<SocialComment> descendants = socialCommentRepository
            .findByPostIdAndRootCommentIdInOrderByDepthAscCreatedAtAscIdAsc(postId, rootIds);

        List<Long> allCommentIds = new ArrayList<>(roots.size() + descendants.size());
        Set<Long> authorIds = new HashSet<>();
        for (SocialComment root : roots) {
            allCommentIds.add(root.getId());
            authorIds.add(root.getAuthorUser().getId());
        }
        for (SocialComment desc : descendants) {
            allCommentIds.add(desc.getId());
            authorIds.add(desc.getAuthorUser().getId());
        }

        Map<Long, SocialAuthorSummary> authorsById = loadAuthorsById(authorIds);
        Map<Long, List<SocialPostMediaItem>> mediaByCommentId = loadMediaItems(
            MediaEntityType.SOCIAL_COMMENT,
            MediaPurpose.SOCIAL_COMMENT,
            allCommentIds
        );
        Map<Long, Long> pendingReportsByCommentId = loadPendingReportCounts(
            SocialTargetType.COMMENT,
            allCommentIds
        );

        Map<Long, List<SocialComment>> childrenByParentId = new HashMap<>();
        for (SocialComment desc : descendants) {
            if (desc.getParentCommentId() != null) {
                childrenByParentId
                    .computeIfAbsent(desc.getParentCommentId(), ignored -> new ArrayList<>())
                    .add(desc);
            }
        }

        List<AdminSocialCommentNodeResponse> content = roots.stream()
            .map(root -> buildCommentNode(
                root,
                childrenByParentId,
                authorsById,
                mediaByCommentId,
                pendingReportsByCommentId
            ))
            .toList();

        return new PageImpl<>(content, rootPage.getPageable(), rootPage.getTotalElements());
    }

    private AdminSocialCommentNodeResponse buildCommentNode(
        SocialComment comment,
        Map<Long, List<SocialComment>> childrenByParentId,
        Map<Long, SocialAuthorSummary> authorsById,
        Map<Long, List<SocialPostMediaItem>> mediaByCommentId,
        Map<Long, Long> pendingReportsByCommentId
    ) {
        List<SocialComment> directChildren = childrenByParentId.getOrDefault(comment.getId(), List.of());
        List<AdminSocialCommentNodeResponse> childNodes = directChildren.stream()
            .map(child -> buildCommentNode(
                child,
                childrenByParentId,
                authorsById,
                mediaByCommentId,
                pendingReportsByCommentId
            ))
            .toList();

        return AdminSocialCommentNodeResponse.from(
            comment,
            authorsById.get(comment.getAuthorUser().getId()),
            mediaByCommentId.getOrDefault(comment.getId(), List.of()),
            pendingReportsByCommentId.getOrDefault(comment.getId(), 0L),
            childNodes
        );
    }

    private Map<Long, Long> loadMediaCounts(
        MediaEntityType entityType,
        MediaPurpose purpose,
        List<Long> entityIds
    ) {
        if (entityIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : mediaLinkRepository.countEntityMediaLinksByEntityIds(
            entityType,
            entityIds,
            MediaVisibility.PUBLIC,
            purpose,
            MediaStatus.ATTACHED
        )) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return counts;
    }

    private Map<Long, Long> loadPendingReportCounts(SocialTargetType targetType, List<Long> targetIds) {
        if (targetIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : socialReportRepository.countByTargetTypeAndStatusAndTargetIdIn(
            targetType,
            SocialReportStatus.PENDING,
            targetIds
        )) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return counts;
    }

    private Map<Long, List<SocialPostMediaItem>> loadMediaItems(
        MediaEntityType entityType,
        MediaPurpose purpose,
        List<Long> entityIds
    ) {
        if (entityIds.isEmpty()) {
            return Map.of();
        }
        List<MediaLink> links = mediaLinkRepository.findEntityMediaLinksByEntityIds(
            entityType,
            entityIds,
            MediaVisibility.PUBLIC,
            purpose,
            MediaStatus.ATTACHED
        );
        Map<Long, List<SocialPostMediaItem>> result = new HashMap<>();
        for (MediaLink link : links) {
            result
                .computeIfAbsent(link.getEntityId(), ignored -> new ArrayList<>())
                .add(SocialPostMediaItem.builder()
                    .mediaId(link.getMedia().getId())
                    .mediaType(link.getMedia().getMediaType())
                    .mimeType(link.getMedia().getMimeType())
                    .url(storageProvider.buildPublicUrl(link.getMedia().getStorageKey()))
                    .displayOrder(link.getDisplayOrder())
                    .build());
        }
        return result;
    }

    private Map<Long, SocialAuthorSummary> loadAuthorsById(Set<Long> authorIds) {
        if (authorIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, SocialAuthorSummary> map = new HashMap<>(authorIds.size());
        for (User user : userRepository.findAllById(authorIds)) {
            map.put(user.getId(), SocialAuthorSummary.from(user));
        }
        return map;
    }

    private List<SocialPostProductItem> loadTaggedProducts(Long postId) {
        List<SocialPostProduct> links = socialPostProductRepository.findByPostIdOrderByDisplayOrderAscIdAsc(postId);
        if (links.isEmpty()) {
            return List.of();
        }
        List<Long> productIds = links.stream()
            .map(link -> link.getProduct().getId())
            .distinct()
            .toList();

        Map<Long, Product> productsById = new HashMap<>(productIds.size());
        for (Product product : productRepository.findWithDetailsByIdIn(productIds)) {
            productsById.put(product.getId(), product);
        }

        List<Long> eligibleIds = productIds.stream()
            .filter(id -> isProductPubliclyEligible(productsById.get(id)))
            .toList();

        Map<Long, BigDecimal> minPrices = new HashMap<>();
        Map<Long, String> primaryImages = Map.of();
        if (!eligibleIds.isEmpty()) {
            for (ProductVariant variant : productVariantRepository.findByProductIdInAndStatus(
                eligibleIds,
                VariantStatus.ACTIVE
            )) {
                minPrices.merge(variant.getProduct().getId(), variant.getPrice(), BigDecimal::min);
            }
            primaryImages = resolvePrimaryProductImages(eligibleIds);
        }

        List<SocialPostProductItem> items = new ArrayList<>(links.size());
        for (SocialPostProduct link : links) {
            Long productId = link.getProduct().getId();
            Product product = productsById.get(productId);
            if (isProductPubliclyEligible(product)) {
                items.add(SocialPostProductItem.builder()
                    .id(product.getId())
                    .name(product.getName())
                    .slug(product.getSlug())
                    .minPrice(minPrices.get(productId))
                    .primaryImageUrl(primaryImages.get(productId))
                    .available(true)
                    .build());
            } else {
                items.add(SocialPostProductItem.builder()
                    .id(productId)
                    .name(product != null ? product.getName() : null)
                    .slug(null)
                    .minPrice(null)
                    .primaryImageUrl(null)
                    .available(false)
                    .build());
            }
        }
        return items;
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

    private Sort resolveAdminPostSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        }
        return switch (sort.trim().toLowerCase(Locale.ROOT)) {
            case "newest" -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
            case "oldest" -> Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
            case "updated" -> Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id"));
            default -> throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_SORT",
                "Sort must be one of: newest, oldest, updated"
            );
        };
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String trimmed = keyword.trim();
        return trimmed.isEmpty() ? null : trimmed;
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
