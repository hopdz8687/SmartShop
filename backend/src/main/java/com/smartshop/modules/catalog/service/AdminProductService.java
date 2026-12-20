package com.smartshop.modules.catalog.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.dto.AdminProductDetailResponse;
import com.smartshop.modules.catalog.dto.AdminProductPriorityResponse;
import com.smartshop.modules.catalog.dto.AdminProductSummaryResponse;
import com.smartshop.modules.catalog.dto.ProductImageResponse;
import com.smartshop.modules.catalog.dto.ProductMediaResponse;
import com.smartshop.modules.catalog.dto.ProductModerationLogResponse;
import com.smartshop.modules.catalog.dto.ProductVariantResponse;
import com.smartshop.modules.catalog.dto.UpdateProductPriorityRequest;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductImage;
import com.smartshop.modules.catalog.entity.ProductModerationAction;
import com.smartshop.modules.catalog.entity.ProductModerationLog;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.catalog.repository.ProductModerationLogRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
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
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AdminProductService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_REASON_LENGTH = 1000;
    private static final int MAX_STATE_LENGTH = 500;
    private static final String ADMIN_ROLE = "ADMIN";

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final ProductModerationLogRepository logRepository;
    private final MediaLinkRepository mediaLinkRepository;
    private final MediaLinkService mediaLinkService;
    private final StorageProvider storageProvider;
    private final ProductReviewRepository productReviewRepository;
    private final OrderItemRepository orderItemRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;

    public AdminProductService(
        ProductRepository productRepository,
        ProductVariantRepository variantRepository,
        ProductImageRepository imageRepository,
        ProductModerationLogRepository logRepository,
        MediaLinkRepository mediaLinkRepository,
        MediaLinkService mediaLinkService,
        StorageProvider storageProvider,
        ProductReviewRepository productReviewRepository,
        OrderItemRepository orderItemRepository,
        UserRepository userRepository,
        UserRoleRepository userRoleRepository
    ) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
        this.logRepository = logRepository;
        this.mediaLinkRepository = mediaLinkRepository;
        this.mediaLinkService = mediaLinkService;
        this.storageProvider = storageProvider;
        this.productReviewRepository = productReviewRepository;
        this.orderItemRepository = orderItemRepository;
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
    }

    @Transactional(readOnly = true)
    public Page<AdminProductSummaryResponse> listProducts(
        Long adminUserId,
        ProductStatus status,
        Long storeId,
        Long categoryId,
        String keyword,
        Boolean includeDeleted,
        Boolean deletedOnly,
        Boolean pinnedOnly,
        Integer page,
        Integer size,
        String sort
    ) {
        requireAdmin(adminUserId);
        int effectivePage = normalizePage(page);
        int effectiveSize = normalizeSize(size);
        String cleanKeyword = trimToNull(keyword);
        boolean effectiveDeletedOnly = Boolean.TRUE.equals(deletedOnly);
        boolean effectiveIncludeDeleted = !effectiveDeletedOnly && Boolean.TRUE.equals(includeDeleted);
        ProductStatus effectiveStatus = effectiveDeletedOnly ? null : status;
        String cleanSort = sort == null || sort.isBlank() ? "newest" : sort.trim().toLowerCase(Locale.ROOT);
        LocalDateTime now = LocalDateTime.now(APP_ZONE);

        Page<Product> productPage = switch (cleanSort) {
            case "oldest" -> productRepository.findAllForAdminFiltered(
                effectiveStatus,
                storeId,
                categoryId,
                cleanKeyword,
                effectiveIncludeDeleted,
                effectiveDeletedOnly,
                pinnedOnly,
                now,
                PageRequest.of(effectivePage, effectiveSize, Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id")))
            );
            case "updated" -> productRepository.findAllForAdminFiltered(
                effectiveStatus,
                storeId,
                categoryId,
                cleanKeyword,
                effectiveIncludeDeleted,
                effectiveDeletedOnly,
                pinnedOnly,
                now,
                PageRequest.of(effectivePage, effectiveSize, Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.desc("id")))
            );
            case "priority" -> productRepository.findAllForAdminFilteredOrderByPriority(
                effectiveStatus,
                storeId,
                categoryId,
                cleanKeyword,
                effectiveIncludeDeleted,
                effectiveDeletedOnly,
                pinnedOnly,
                now,
                PageRequest.of(effectivePage, effectiveSize)
            );
            case "newest" -> productRepository.findAllForAdminFiltered(
                effectiveStatus,
                storeId,
                categoryId,
                cleanKeyword,
                effectiveIncludeDeleted,
                effectiveDeletedOnly,
                pinnedOnly,
                now,
                PageRequest.of(effectivePage, effectiveSize, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id")))
            );
            default -> throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_SORT", "Unsupported sort value: " + sort);
        };

        List<Product> products = productPage.getContent();
        if (products.isEmpty()) {
            return Page.empty(productPage.getPageable());
        }

        List<Long> productIds = products.stream().map(Product::getId).toList();

        // Batch load variants
        Map<Long, List<ProductVariant>> variantsByProduct = new HashMap<>();
        for (ProductVariant v : variantRepository.findByProductIdIn(productIds)) {
            variantsByProduct.computeIfAbsent(v.getProduct().getId(), ignored -> new ArrayList<>()).add(v);
        }

        // Batch load primary images (legacy + media)
        Map<Long, String> primaryImageByProduct = new HashMap<>();
        for (ProductImage img : imageRepository.findByProductIdInAndIsPrimaryTrue(productIds)) {
            primaryImageByProduct.putIfAbsent(img.getProduct().getId(), img.getImageUrl());
        }
        List<MediaLink> productMediaLinks = mediaLinkRepository.findEntityMediaLinksByEntityIds(
            MediaEntityType.PRODUCT,
            productIds,
            MediaVisibility.PUBLIC,
            MediaPurpose.PRODUCT_IMAGE,
            MediaStatus.ATTACHED
        );
        for (MediaLink link : productMediaLinks) {
            if (primaryImageByProduct.containsKey(link.getEntityId())) {
                continue;
            }
            String url = safeBuildPublicUrl(link.getMedia().getStorageKey());
            if (url != null) {
                primaryImageByProduct.put(link.getEntityId(), url);
            }
        }

        // Batch load rating & sold metrics
        Map<Long, double[]> ratingByProduct = loadRatingStats(productIds);
        Map<Long, Long> soldByProduct = loadSoldCounts(productIds);

        return productPage.map(p -> {
            List<ProductVariant> variants = variantsByProduct.getOrDefault(p.getId(), List.of());
            BigDecimal minPrice = null;
            BigDecimal maxPrice = null;
            int totalStock = 0;
            for (ProductVariant v : variants) {
                totalStock += v.getStockQuantity() != null ? v.getStockQuantity() : 0;
                if (v.getStatus() == VariantStatus.ACTIVE && v.getPrice() != null) {
                    if (minPrice == null || v.getPrice().compareTo(minPrice) < 0) {
                        minPrice = v.getPrice();
                    }
                    if (maxPrice == null || v.getPrice().compareTo(maxPrice) > 0) {
                        maxPrice = v.getPrice();
                    }
                }
            }
            double[] ratingStats = ratingByProduct.getOrDefault(p.getId(), new double[]{0.0, 0.0});
            User seller = p.getStore() != null ? p.getStore().getUser() : null;
            boolean priorityActive = isPriorityActive(p, now);

            return AdminProductSummaryResponse.builder()
                .id(p.getId())
                .storeId(p.getStore().getId())
                .storeName(p.getStore().getStoreName())
                .sellerUserId(seller != null ? seller.getId() : null)
                .sellerName(seller != null ? seller.getFullName() : null)
                .categoryId(p.getCategory().getId())
                .categoryName(p.getCategory().getName())
                .name(p.getName())
                .slug(p.getSlug())
                .brand(p.getBrand())
                .status(p.getStatus())
                .minPrice(minPrice)
                .maxPrice(maxPrice)
                .variantCount(variants.size())
                .totalStock(totalStock)
                .primaryImageUrl(primaryImageByProduct.get(p.getId()))
                .averageRating(ratingStats[0])
                .reviewCount((long) ratingStats[1])
                .soldCount(soldByProduct.getOrDefault(p.getId(), 0L))
                .pinned(p.isPinned())
                .priorityLevel(p.getPriorityLevel())
                .priorityUntil(p.getPriorityUntil())
                .priorityActive(priorityActive)
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .deletedAt(p.getDeletedAt())
                .build();
        });
    }

    @Transactional(readOnly = true)
    public AdminProductDetailResponse getProductDetail(Long adminUserId, Long productId) {
        requireAdmin(adminUserId);
        Product product = productRepository.findWithDetailsById(productId)
            .orElseThrow(() -> new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Product not found"));
        return buildDetailResponse(product);
    }

    @Transactional
    public AdminProductDetailResponse updateProductStatus(
        Long adminUserId,
        Long productId,
        ProductStatus newStatus,
        String reason
    ) {
        User admin = requireAdmin(adminUserId);
        if (newStatus == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "STATUS_REQUIRED", "Product status is required");
        }
        String cleanReason = validateReason(reason);

        Product locked = productRepository.lockByIdForUpdate(productId)
            .orElseThrow(() -> new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Product not found"));

        if (locked.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PRODUCT_ALREADY_DELETED",
                "Cannot change status of a soft-deleted product"
            );
        }

        String beforeState = formatState(locked);
        locked.setStatus(newStatus);
        Product saved = productRepository.saveAndFlush(locked);
        String afterState = formatState(saved);

        saveLog(saved, admin, ProductModerationAction.UPDATE_STATUS, beforeState, afterState, cleanReason);

        Product hydrated = productRepository.findWithDetailsById(saved.getId()).orElse(saved);
        return buildDetailResponse(hydrated);
    }

    @Transactional
    public ProductModerationLogResponse deleteProduct(Long adminUserId, Long productId, String reason) {
        User admin = requireAdmin(adminUserId);
        String cleanReason = validateReason(reason);

        Product locked = productRepository.lockByIdForUpdate(productId)
            .orElseThrow(() -> new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Product not found"));

        if (locked.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PRODUCT_ALREADY_DELETED",
                "Product has already been deleted"
            );
        }

        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        String beforeState = formatState(locked);

        // Soft delete product; keep ProductVariant.status and legacy product_images untouched per PO decision
        locked.setDeletedAt(now);
        locked.setStatus(ProductStatus.INACTIVE);
        locked.setPinned(false);
        locked.setPriorityLevel(0);
        locked.setPriorityUntil(null);
        locked.setPriorityUpdatedAt(now);
        locked.setPriorityUpdatedBy(admin);
        Product saved = productRepository.saveAndFlush(locked);

        // Detach MediaLinks for async outbox cleanup (Safety Gate protects order_items & legacy product_images)
        mediaLinkService.detachAllMediaForCascadeCleanup(MediaEntityType.PRODUCT, List.of(productId));

        String afterState = formatState(saved);
        ProductModerationLog log = saveLog(
            saved,
            admin,
            ProductModerationAction.ADMIN_DELETE_PRODUCT,
            beforeState,
            afterState,
            cleanReason
        );

        return ProductModerationLogResponse.from(log, admin.getFullName());
    }

    @Transactional
    public AdminProductPriorityResponse updateProductPriority(
        Long adminUserId,
        Long productId,
        UpdateProductPriorityRequest request
    ) {
        User admin = requireAdmin(adminUserId);
        if (request == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Priority update request is required");
        }
        String cleanReason = validateReason(request.getReason());

        Product locked = productRepository.lockByIdForUpdate(productId)
            .orElseThrow(() -> new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Product not found"));

        if (locked.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PRODUCT_ALREADY_DELETED",
                "Cannot update priority of a soft-deleted product"
            );
        }
        if (locked.getStatus() != ProductStatus.ACTIVE) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PRODUCT_NOT_ACTIVE",
                "Pin/Priority is only allowed for ACTIVE products"
            );
        }

        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        boolean wasPinned = locked.isPinned();
        String beforeState = formatState(locked);

        if (request.getPinned() != null) {
            locked.setPinned(request.getPinned());
        }
        if (request.getPriorityLevel() != null) {
            int level = request.getPriorityLevel();
            if (level < 0 || level > 1000) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PRIORITY_LEVEL", "priorityLevel must be between 0 and 1000");
            }
            locked.setPriorityLevel(level);
        }
        if (Boolean.TRUE.equals(request.getClearPriorityUntil())) {
            locked.setPriorityUntil(null);
        } else if (request.getPriorityUntil() != null) {
            if (!request.getPriorityUntil().isAfter(now)) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PRIORITY_UNTIL", "priorityUntil must be in the future");
            }
            locked.setPriorityUntil(request.getPriorityUntil());
        }

        locked.setPriorityUpdatedAt(now);
        locked.setPriorityUpdatedBy(admin);
        Product saved = productRepository.saveAndFlush(locked);
        String afterState = formatState(saved);

        ProductModerationAction action = ProductModerationAction.UPDATE_PRIORITY;
        if (request.getPinned() != null && request.getPinned() != wasPinned) {
            action = request.getPinned() ? ProductModerationAction.PIN_PRODUCT : ProductModerationAction.UNPIN_PRODUCT;
        }
        saveLog(saved, admin, action, beforeState, afterState, cleanReason);

        return AdminProductPriorityResponse.from(saved);
    }

    @Transactional
    public AdminProductPriorityResponse resetProductPriority(Long adminUserId, Long productId, String reason) {
        User admin = requireAdmin(adminUserId);
        String cleanReason = validateReason(reason);

        Product locked = productRepository.lockByIdForUpdate(productId)
            .orElseThrow(() -> new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Product not found"));

        if (locked.getDeletedAt() != null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PRODUCT_ALREADY_DELETED",
                "Cannot reset priority of a soft-deleted product"
            );
        }

        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        String beforeState = formatState(locked);

        locked.setPinned(false);
        locked.setPriorityLevel(0);
        locked.setPriorityUntil(null);
        locked.setPriorityUpdatedAt(now);
        locked.setPriorityUpdatedBy(admin);
        Product saved = productRepository.saveAndFlush(locked);
        String afterState = formatState(saved);

        saveLog(saved, admin, ProductModerationAction.RESET_PRIORITY, beforeState, afterState, cleanReason);
        return AdminProductPriorityResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<ProductModerationLogResponse> getModerationLogs(
        Long adminUserId,
        Long productId,
        Long actorUserId,
        ProductModerationAction action,
        Integer page,
        Integer size
    ) {
        requireAdmin(adminUserId);
        int effectivePage = normalizePage(page);
        int effectiveSize = normalizeSize(size);

        Page<ProductModerationLog> logPage = logRepository.findForAdmin(
            productId,
            actorUserId,
            action,
            PageRequest.of(effectivePage, effectiveSize)
        );
        List<ProductModerationLog> logs = logPage.getContent();
        if (logs.isEmpty()) {
            return Page.empty(logPage.getPageable());
        }

        List<Long> actorIds = logs.stream()
            .map(l -> l.getActorUser().getId())
            .distinct()
            .toList();
        Map<Long, String> actorNames = new HashMap<>();
        for (User user : userRepository.findAllById(actorIds)) {
            actorNames.put(user.getId(), user.getFullName());
        }

        return logPage.map(l -> ProductModerationLogResponse.from(l, actorNames.get(l.getActorUser().getId())));
    }

    // ─── Helpers ────────────────────────────────────────────────────────────────

    private AdminProductDetailResponse buildDetailResponse(Product product) {
        Long productId = product.getId();
        List<ProductVariantResponse> variants = variantRepository
            .findByProductIdOrderByIsDefaultDescIdAsc(productId)
            .stream()
            .map(ProductVariantResponse::from)
            .toList();
        List<ProductImageResponse> images = imageRepository
            .findByProductIdOrderByIsPrimaryDescDisplayOrderAscIdAsc(productId)
            .stream()
            .map(ProductImageResponse::from)
            .toList();
        boolean hasLegacyPrimary = images.stream().anyMatch(i -> Boolean.TRUE.equals(i.getIsPrimary()));

        List<MediaLink> links = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT,
            productId
        );
        List<ProductMediaResponse> mediaImages = new ArrayList<>();
        for (int i = 0; i < links.size(); i++) {
            MediaLink link = links.get(i);
            if (!isEligibleProductMedia(link.getMedia())) {
                continue;
            }
            String url = safeBuildPublicUrl(link.getMedia().getStorageKey());
            if (url != null) {
                boolean isPrimary = !hasLegacyPrimary && mediaImages.isEmpty();
                mediaImages.add(ProductMediaResponse.from(link, url, isPrimary));
            }
        }

        double[] ratingStats = loadRatingStats(List.of(productId)).getOrDefault(productId, new double[]{0.0, 0.0});
        long soldCount = loadSoldCounts(List.of(productId)).getOrDefault(productId, 0L);
        long orderItemCount = orderItemRepository.countByProductId(productId);
        User seller = product.getStore() != null ? product.getStore().getUser() : null;
        User updater = product.getPriorityUpdatedBy();
        LocalDateTime now = LocalDateTime.now(APP_ZONE);

        return AdminProductDetailResponse.builder()
            .id(product.getId())
            .storeId(product.getStore().getId())
            .storeName(product.getStore().getStoreName())
            .sellerUserId(seller != null ? seller.getId() : null)
            .sellerName(seller != null ? seller.getFullName() : null)
            .categoryId(product.getCategory().getId())
            .categoryName(product.getCategory().getName())
            .name(product.getName())
            .slug(product.getSlug())
            .description(product.getDescription())
            .brand(product.getBrand())
            .status(product.getStatus())
            .createdAt(product.getCreatedAt())
            .updatedAt(product.getUpdatedAt())
            .deletedAt(product.getDeletedAt())
            .variants(variants)
            .images(images)
            .mediaImages(mediaImages)
            .averageRating(ratingStats[0])
            .reviewCount((long) ratingStats[1])
            .soldCount(soldCount)
            .orderItemCount(orderItemCount)
            .pinned(product.isPinned())
            .priorityLevel(product.getPriorityLevel())
            .priorityUntil(product.getPriorityUntil())
            .priorityActive(isPriorityActive(product, now))
            .priorityUpdatedAt(product.getPriorityUpdatedAt())
            .priorityUpdatedById(updater != null ? updater.getId() : null)
            .priorityUpdatedByName(updater != null ? updater.getFullName() : null)
            .build();
    }

    private ProductModerationLog saveLog(
        Product product,
        User admin,
        ProductModerationAction action,
        String beforeState,
        String afterState,
        String reason
    ) {
        return logRepository.saveAndFlush(ProductModerationLog.builder()
            .productId(product.getId())
            .storeId(product.getStore().getId())
            .productNameSnapshot(truncate(product.getName(), 255))
            .actorUser(admin)
            .action(action)
            .beforeState(truncate(beforeState, MAX_STATE_LENGTH))
            .afterState(truncate(afterState, MAX_STATE_LENGTH))
            .reason(reason)
            .build());
    }

    private Map<Long, double[]> loadRatingStats(List<Long> productIds) {
        Map<Long, double[]> map = new HashMap<>();
        for (Object[] row : productReviewRepository.findVisibleRatingStatsByProductIdIn(productIds, ReviewStatus.VISIBLE)) {
            Long productId = ((Number) row[0]).longValue();
            long count = ((Number) row[1]).longValue();
            long sum = ((Number) row[2]).longValue();
            double avg = count == 0 ? 0.0
                : BigDecimal.valueOf(sum)
                    .divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP)
                    .doubleValue();
            map.put(productId, new double[]{avg, count});
        }
        return map;
    }

    private Map<Long, Long> loadSoldCounts(List<Long> productIds) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : orderItemRepository.findNetDeliveredSoldCountsByProductIdIn(
            productIds,
            SellerOrderStatus.DELIVERED,
            ReturnRequestStatus.REFUNDED
        )) {
            map.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return map;
    }

    private boolean isEligibleProductMedia(MediaFile media) {
        return media != null
            && media.getPurpose() == MediaPurpose.PRODUCT_IMAGE
            && media.getStatus() == MediaStatus.ATTACHED
            && media.getVisibility() == MediaVisibility.PUBLIC;
    }

    private String safeBuildPublicUrl(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return null;
        }
        try {
            return storageProvider.buildPublicUrl(storageKey);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private boolean isPriorityActive(Product p, LocalDateTime now) {
        return p.getDeletedAt() == null
            && p.getStatus() == ProductStatus.ACTIVE
            && (p.isPinned() || p.getPriorityLevel() > 0)
            && (p.getPriorityUntil() == null || p.getPriorityUntil().isAfter(now));
    }

    private String formatState(Product p) {
        return "status=" + p.getStatus()
            + ",deleted=" + (p.getDeletedAt() != null)
            + ",pinned=" + p.isPinned()
            + ",priorityLevel=" + p.getPriorityLevel()
            + ",priorityUntil=" + (p.getPriorityUntil() != null ? p.getPriorityUntil() : "null");
    }

    private User requireAdmin(Long adminUserId) {
        if (adminUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        User user = userRepository.findById(adminUserId)
            .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Admin user not found"));
        boolean isAdmin = userRoleRepository.findWithRoleByUserId(adminUserId).stream()
            .anyMatch(ur -> ur.getRole() != null && ADMIN_ROLE.equalsIgnoreCase(ur.getRole().getName()));
        if (!isAdmin) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Admin role is required");
        }
        return user;
    }

    private int normalizePage(Integer page) {
        int effective = page == null ? 0 : page;
        if (effective < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page index must be >= 0");
        }
        return effective;
    }

    private int normalizeSize(Integer size) {
        int effective = size == null ? DEFAULT_PAGE_SIZE : size;
        if (effective <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE_SIZE", "Page size must be > 0");
        }
        return Math.min(effective, MAX_PAGE_SIZE);
    }

    private String validateReason(String reason) {
        String trimmed = trimToNull(reason);
        if (trimmed != null && trimmed.length() > MAX_REASON_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "REASON_TOO_LONG",
                "Reason must not exceed " + MAX_REASON_LENGTH + " characters"
            );
        }
        return trimmed;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String truncate(String value, int maxLen) {
        if (value == null || value.length() <= maxLen) {
            return value;
        }
        return value.substring(0, maxLen);
    }
}
