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
import com.smartshop.modules.social.config.SocialFeedProperties;
import com.smartshop.modules.social.dto.CreateSocialPostRequest;
import com.smartshop.modules.social.dto.SocialPostMediaItem;
import com.smartshop.modules.social.dto.SocialPostProductItem;
import com.smartshop.modules.social.dto.SocialPostResponse;
import com.smartshop.modules.social.dto.UpdateSocialPostRequest;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostProduct;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReactionType;
import com.smartshop.modules.social.repository.SocialCommentRepository;
import com.smartshop.modules.social.repository.SocialPostProductRepository;
import com.smartshop.modules.social.repository.SocialPostReactionRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
    private static final int MAX_PRODUCT_TAGS = 5;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 20;

    private final SocialPostRepository socialPostRepository;
    private final SocialCommentRepository socialCommentRepository;
    private final SocialPostProductRepository socialPostProductRepository;
    private final SocialPostReactionRepository socialPostReactionRepository;
    private final UserRepository userRepository;
    private final MediaLinkService mediaLinkService;
    private final MediaLinkRepository mediaLinkRepository;
    private final StorageProvider storageProvider;
    private final ProductService productService;
    private final ProductRepository productRepository;
    private final ProductVariantRepository productVariantRepository;
    private final ProductImageRepository productImageRepository;
    private final SocialFeedProperties socialFeedProperties;

    public SocialPostService(
        SocialPostRepository socialPostRepository,
        SocialCommentRepository socialCommentRepository,
        SocialPostProductRepository socialPostProductRepository,
        SocialPostReactionRepository socialPostReactionRepository,
        UserRepository userRepository,
        MediaLinkService mediaLinkService,
        MediaLinkRepository mediaLinkRepository,
        StorageProvider storageProvider,
        ProductService productService,
        ProductRepository productRepository,
        ProductVariantRepository productVariantRepository,
        ProductImageRepository productImageRepository,
        SocialFeedProperties socialFeedProperties
    ) {
        this.socialPostRepository = socialPostRepository;
        this.socialCommentRepository = socialCommentRepository;
        this.socialPostProductRepository = socialPostProductRepository;
        this.socialPostReactionRepository = socialPostReactionRepository;
        this.userRepository = userRepository;
        this.mediaLinkService = mediaLinkService;
        this.mediaLinkRepository = mediaLinkRepository;
        this.storageProvider = storageProvider;
        this.productService = productService;
        this.productRepository = productRepository;
        this.productVariantRepository = productVariantRepository;
        this.productImageRepository = productImageRepository;
        this.socialFeedProperties = socialFeedProperties;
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
        List<Long> productIds = validateRequestedProductIds(request != null ? request.getProductIds() : null);

        if (normalizedContent == null && mediaIds.isEmpty()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "POST_EMPTY_CONTENT",
                "Post must contain non-blank content or at least one media item"
            );
        }

        List<Product> eligibleProducts = resolveEligibleProducts(productIds);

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

        if (!eligibleProducts.isEmpty()) {
            List<SocialPostProduct> productLinks = new ArrayList<>(eligibleProducts.size());
            for (int i = 0; i < eligibleProducts.size(); i++) {
                productLinks.add(SocialPostProduct.builder()
                    .post(saved)
                    .product(eligibleProducts.get(i))
                    .displayOrder(i)
                    .build());
            }
            socialPostProductRepository.saveAllAndFlush(productLinks);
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
        List<Long> requestedProductIds = request != null && request.getProductIds() != null
            ? validateRequestedProductIds(request.getProductIds())
            : null;

        List<Product> eligibleProducts = requestedProductIds != null
            ? resolveEligibleProducts(requestedProductIds)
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
        if (eligibleProducts != null) {
            reconcilePostProducts(updated, eligibleProducts);
        }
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

        // Coordinator lock order: social_posts -> social_comments (id ASC) -> media_files (id ASC).
        List<Long> commentIds = socialCommentRepository.lockIdsByPostIdOrderByIdAsc(postId);

        // Detach post and comment media BEFORE transitioning status to DELETED.
        mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_POST, List.of(postId));
        if (!commentIds.isEmpty()) {
            mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.SOCIAL_COMMENT, commentIds);
        }

        post.setStatus(SocialPostStatus.DELETED);
        post.setDeletedAt(LocalDateTime.now(APP_ZONE));
        socialPostRepository.saveAndFlush(post);
    }

    @Transactional(readOnly = true)
    public Page<SocialPostResponse> getPublicFeed(Integer page, Integer size, String sort) {
        return getPublicFeed(page, size, sort, null, null);
    }

    @Transactional(readOnly = true)
    public Page<SocialPostResponse> getPublicFeed(Integer page, Integer size, String sort, Long viewerUserId) {
        return getPublicFeed(page, size, sort, null, viewerUserId);
    }

    @Transactional(readOnly = true)
    public Page<SocialPostResponse> getPublicFeed(
        Integer page,
        Integer size,
        String sort,
        Long authorUserId,
        Long viewerUserId
    ) {
        String effectiveSort = (sort == null || sort.isBlank())
            ? "RANKED"
            : sort.trim().toUpperCase(Locale.ROOT);
        if (!"RANKED".equals(effectiveSort) && !"LATEST".equals(effectiveSort)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_FEED_SORT",
                "Feed sort must be RANKED or LATEST"
            );
        }

        int effectivePage = resolvePage(page);
        int effectiveSize = resolveBoundedSize(size);
        PageRequest pageable = PageRequest.of(effectivePage, effectiveSize);
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        boolean applyPriority = authorUserId == null;

        if ("LATEST".equals(effectiveSort)) {
            Page<SocialPost> postPage = socialPostRepository.findLatestFeed(
                SocialPostStatus.PUBLISHED,
                authorUserId,
                applyPriority,
                now,
                pageable
            );
            List<SocialPostResponse> hydrated = hydratePosts(postPage.getContent(), viewerUserId);
            return new PageImpl<>(hydrated, postPage.getPageable(), postPage.getTotalElements());
        }

        LocalDateTime cutoff = now.minusDays(socialFeedProperties.getRankedWindowDays());
        long offset = (long) effectivePage * effectiveSize;
        int applyPriorityFlag = applyPriority ? 1 : 0;

        List<Long> rankedIds = socialPostRepository.findRankedPostIds(
            cutoff,
            now,
            authorUserId,
            applyPriorityFlag,
            socialFeedProperties.getWeightReaction(),
            socialFeedProperties.getWeightComment(),
            socialFeedProperties.getWeightShare(),
            socialFeedProperties.getGravityAlpha(),
            effectiveSize,
            offset
        );
        long total = socialPostRepository.countRankedPosts(cutoff, now, authorUserId, applyPriorityFlag);
        if (rankedIds.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, total);
        }

        Map<Long, SocialPost> postsById = new HashMap<>(rankedIds.size());
        for (SocialPost post : socialPostRepository.findAllWithAuthorByIdIn(rankedIds)) {
            postsById.put(post.getId(), post);
        }
        List<SocialPost> orderedPosts = new ArrayList<>(rankedIds.size());
        for (Long id : rankedIds) {
            SocialPost post = postsById.get(id);
            if (post != null) {
                orderedPosts.add(post);
            }
        }
        List<SocialPostResponse> hydrated = hydratePosts(orderedPosts, viewerUserId);
        return new PageImpl<>(hydrated, pageable, total);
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

        Map<Long, List<SocialPostProductItem>> productsByPostId = hydrateTaggedProducts(postIds);

        return posts.stream()
            .map(post -> SocialPostResponse.from(
                post,
                mediaByPostId.getOrDefault(post.getId(), List.of()),
                productsByPostId.getOrDefault(post.getId(), List.of()),
                breakdownByPostId.getOrDefault(post.getId(), Map.of()),
                myReactionByPostId.get(post.getId())
            ))
            .toList();
    }

    private void reconcilePostProducts(SocialPost post, List<Product> targetProducts) {
        List<SocialPostProduct> currentLinks = socialPostProductRepository
            .findByPostIdOrderByDisplayOrderAscIdAsc(post.getId());

        Map<Long, Integer> targetOrderByProductId = new HashMap<>(targetProducts.size());
        for (int i = 0; i < targetProducts.size(); i++) {
            targetOrderByProductId.put(targetProducts.get(i).getId(), i);
        }

        List<SocialPostProduct> toDelete = new ArrayList<>();
        List<SocialPostProduct> toKeepUpdate = new ArrayList<>();
        Set<Long> currentProductIdSet = new HashSet<>();

        for (SocialPostProduct link : currentLinks) {
            Long productId = link.getProduct().getId();
            currentProductIdSet.add(productId);
            Integer newOrder = targetOrderByProductId.get(productId);
            if (newOrder == null) {
                toDelete.add(link);
            } else if (link.getDisplayOrder() != newOrder) {
                link.setDisplayOrder(newOrder);
                toKeepUpdate.add(link);
            }
        }

        List<SocialPostProduct> toInsert = new ArrayList<>();
        for (int i = 0; i < targetProducts.size(); i++) {
            Product product = targetProducts.get(i);
            if (!currentProductIdSet.contains(product.getId())) {
                toInsert.add(SocialPostProduct.builder()
                    .post(post)
                    .product(product)
                    .displayOrder(i)
                    .build());
            }
        }

        if (!toDelete.isEmpty()) {
            socialPostProductRepository.deleteAllInBatch(toDelete);
            socialPostProductRepository.flush();
        }
        if (!toKeepUpdate.isEmpty()) {
            socialPostProductRepository.saveAllAndFlush(toKeepUpdate);
        }
        if (!toInsert.isEmpty()) {
            socialPostProductRepository.saveAllAndFlush(toInsert);
        }
    }

    private Map<Long, List<SocialPostProductItem>> hydrateTaggedProducts(List<Long> postIds) {
        List<SocialPostProduct> links = socialPostProductRepository
            .findByPostIdInOrderByPostIdAscDisplayOrderAscIdAsc(postIds);
        if (links.isEmpty()) {
            return Map.of();
        }

        List<Long> distinctProductIds = links.stream()
            .map(link -> link.getProduct().getId())
            .distinct()
            .toList();

        Map<Long, Product> productsById = new HashMap<>(distinctProductIds.size());
        for (Product product : productRepository.findWithDetailsByIdIn(distinctProductIds)) {
            productsById.put(product.getId(), product);
        }

        List<Long> eligibleProductIds = distinctProductIds.stream()
            .filter(id -> isProductPubliclyEligible(productsById.get(id)))
            .toList();

        Map<Long, BigDecimal> minPrices = new HashMap<>();
        Map<Long, String> primaryImages = Map.of();
        if (!eligibleProductIds.isEmpty()) {
            for (ProductVariant variant : productVariantRepository.findByProductIdInAndStatus(
                eligibleProductIds,
                VariantStatus.ACTIVE
            )) {
                minPrices.merge(variant.getProduct().getId(), variant.getPrice(), BigDecimal::min);
            }
            primaryImages = resolvePrimaryProductImages(eligibleProductIds);
        }

        Map<Long, List<SocialPostProductItem>> result = new HashMap<>();
        for (SocialPostProduct link : links) {
            Long postId = link.getPost().getId();
            Long productId = link.getProduct().getId();
            Product product = productsById.get(productId);

            SocialPostProductItem item;
            if (isProductPubliclyEligible(product)) {
                item = SocialPostProductItem.builder()
                    .id(product.getId())
                    .name(product.getName())
                    .slug(product.getSlug())
                    .minPrice(minPrices.get(productId))
                    .primaryImageUrl(primaryImages.get(productId))
                    .available(true)
                    .build();
            } else {
                item = SocialPostProductItem.builder()
                    .id(productId)
                    .name(product != null ? product.getName() : null)
                    .slug(null)
                    .minPrice(null)
                    .primaryImageUrl(null)
                    .available(false)
                    .build();
            }

            result.computeIfAbsent(postId, ignored -> new ArrayList<>()).add(item);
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

    private List<Long> validateRequestedProductIds(List<Long> rawProductIds) {
        if (rawProductIds == null || rawProductIds.isEmpty()) {
            return List.of();
        }
        Set<Long> seen = new HashSet<>();
        for (Long productId : rawProductIds) {
            if (productId == null || productId <= 0) {
                throw new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Product not found");
            }
            if (!seen.add(productId)) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "DUPLICATE_PRODUCT_TAG",
                    "Duplicate productId in request: " + productId
                );
            }
        }
        if (rawProductIds.size() > MAX_PRODUCT_TAGS) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "PRODUCT_TAG_LIMIT_EXCEEDED",
                "Exceeded maximum product tag limit: max " + MAX_PRODUCT_TAGS
            );
        }
        return rawProductIds;
    }

    private List<Product> resolveEligibleProducts(List<Long> productIds) {
        if (productIds.isEmpty()) {
            return List.of();
        }
        List<Product> products = new ArrayList<>(productIds.size());
        for (Long productId : productIds) {
            products.add(productService.getEligiblePublicProduct(productId));
        }
        return products;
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
