package com.smartshop.modules.review.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.review.dto.ProductReviewResponse;
import com.smartshop.modules.review.dto.ReviewMediaResponse;
import com.smartshop.modules.review.dto.ReviewReplyResponse;
import com.smartshop.modules.review.dto.ReviewSummaryResponse;
import com.smartshop.modules.review.dto.StoreReviewResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewReply;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.mapper.ReviewMapper;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewReplyRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class PublicReviewQueryService {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 10;
    private static final int MAX_SIZE = 50;
    private static final Set<String> ALLOWED_MEDIA_FILTERS = Set.of("ALL", "IMAGE", "VIDEO", "IMAGE_AND_VIDEO");

    private final ProductReviewRepository productReviewRepository;
    private final StoreReviewRepository storeReviewRepository;
    private final ReviewReplyRepository reviewReplyRepository;
    private final MediaLinkRepository mediaLinkRepository;
    private final ProductRepository productRepository;
    private final StoreRepository storeRepository;
    private final StorageProvider storageProvider;
    private final ReviewMapper reviewMapper;

    public PublicReviewQueryService(
        ProductReviewRepository productReviewRepository,
        StoreReviewRepository storeReviewRepository,
        ReviewReplyRepository reviewReplyRepository,
        MediaLinkRepository mediaLinkRepository,
        ProductRepository productRepository,
        StoreRepository storeRepository,
        StorageProvider storageProvider,
        ReviewMapper reviewMapper
    ) {
        this.productReviewRepository = productReviewRepository;
        this.storeReviewRepository = storeReviewRepository;
        this.reviewReplyRepository = reviewReplyRepository;
        this.mediaLinkRepository = mediaLinkRepository;
        this.productRepository = productRepository;
        this.storeRepository = storeRepository;
        this.storageProvider = storageProvider;
        this.reviewMapper = reviewMapper;
    }

    @Transactional(readOnly = true)
    public Page<ProductReviewResponse> getProductReviews(
        Long productId,
        Integer rating,
        String mediaFilter,
        Boolean hasComment,
        String sort,
        Integer page,
        Integer size
    ) {
        requireExistingProduct(productId);
        validateRating(rating);
        String normalizedMediaFilter = normalizeMediaFilter(mediaFilter);
        validateSort(sort);
        Pageable pageable = buildPageable(page, size);

        Page<ProductReview> pageResult = productReviewRepository.findPublicVisibleReviews(
            productId,
            ReviewStatus.VISIBLE,
            rating,
            hasComment,
            normalizedMediaFilter,
            MediaEntityType.PRODUCT_REVIEW,
            MediaPurpose.PRODUCT_REVIEW,
            MediaStatus.ATTACHED,
            MediaVisibility.PUBLIC,
            MediaType.IMAGE,
            MediaType.VIDEO,
            pageable
        );

        List<ProductReview> reviews = pageResult.getContent();
        if (reviews.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, pageResult.getTotalElements());
        }

        List<Long> reviewIds = reviews.stream().map(ProductReview::getId).toList();
        Map<Long, List<ReviewMediaResponse>> mediaByReviewId = loadMediaByReviewIds(
            MediaEntityType.PRODUCT_REVIEW,
            MediaPurpose.PRODUCT_REVIEW,
            reviewIds
        );
        Map<Long, ReviewReplyResponse> replyByReviewId = loadRepliesByReviewIds(ReviewType.PRODUCT, reviewIds);

        List<ProductReviewResponse> content = reviews.stream()
            .map(review -> reviewMapper.toProductReviewResponse(
                review,
                mediaByReviewId.getOrDefault(review.getId(), List.of()),
                replyByReviewId.get(review.getId())
            ))
            .toList();

        return new PageImpl<>(content, pageable, pageResult.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ReviewSummaryResponse getProductReviewSummary(Long productId) {
        requireExistingProduct(productId);
        List<Object[]> ratingRows = productReviewRepository.findVisibleRatingCountsByProductId(
            productId,
            ReviewStatus.VISIBLE
        );
        List<Object[]> mediaRows = productReviewRepository.findVisibleMediaStatsByProductId(productId);
        return buildSummary(ratingRows, mediaRows);
    }

    @Transactional(readOnly = true)
    public Page<StoreReviewResponse> getStoreReviews(
        Long storeId,
        Integer rating,
        String mediaFilter,
        Boolean hasComment,
        String sort,
        Integer page,
        Integer size
    ) {
        requireActiveStore(storeId);
        validateRating(rating);
        String normalizedMediaFilter = normalizeMediaFilter(mediaFilter);
        validateSort(sort);
        Pageable pageable = buildPageable(page, size);

        Page<StoreReview> pageResult = storeReviewRepository.findPublicVisibleReviews(
            storeId,
            ReviewStatus.VISIBLE,
            rating,
            hasComment,
            normalizedMediaFilter,
            MediaEntityType.STORE_REVIEW,
            MediaPurpose.STORE_REVIEW,
            MediaStatus.ATTACHED,
            MediaVisibility.PUBLIC,
            MediaType.IMAGE,
            MediaType.VIDEO,
            pageable
        );

        List<StoreReview> reviews = pageResult.getContent();
        if (reviews.isEmpty()) {
            return new PageImpl<>(List.of(), pageable, pageResult.getTotalElements());
        }

        List<Long> reviewIds = reviews.stream().map(StoreReview::getId).toList();
        Map<Long, List<ReviewMediaResponse>> mediaByReviewId = loadMediaByReviewIds(
            MediaEntityType.STORE_REVIEW,
            MediaPurpose.STORE_REVIEW,
            reviewIds
        );
        Map<Long, ReviewReplyResponse> replyByReviewId = loadRepliesByReviewIds(ReviewType.STORE, reviewIds);

        List<StoreReviewResponse> content = reviews.stream()
            .map(review -> reviewMapper.toStoreReviewResponse(
                review,
                mediaByReviewId.getOrDefault(review.getId(), List.of()),
                replyByReviewId.get(review.getId())
            ))
            .toList();

        return new PageImpl<>(content, pageable, pageResult.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ReviewSummaryResponse getStoreReviewSummary(Long storeId) {
        requireActiveStore(storeId);
        List<Object[]> ratingRows = storeReviewRepository.findVisibleRatingCountsByStoreId(
            storeId,
            ReviewStatus.VISIBLE
        );
        List<Object[]> mediaRows = storeReviewRepository.findVisibleMediaStatsByStoreId(storeId);
        return buildSummary(ratingRows, mediaRows);
    }

    private void requireExistingProduct(Long productId) {
        if (productId == null || productRepository.findWithDetailsByIdAndDeletedAtIsNull(productId).isEmpty()) {
            throw new ResourceNotFoundException("PRODUCT_NOT_FOUND", "Product not found: " + productId);
        }
    }

    private void requireActiveStore(Long storeId) {
        boolean active = storeId != null
            && storeRepository.findByIdAndStatusAndDeletedAtIsNull(storeId, StoreStatus.ACTIVE)
                .filter(s -> s.getUser() != null
                    && s.getUser().getDeletedAt() == null
                    && s.getUser().getStatus() == UserStatus.ACTIVE)
                .isPresent();
        if (!active) {
            throw new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found: " + storeId);
        }
    }

    private void validateRating(Integer rating) {
        if (rating != null && (rating < 1 || rating > 5)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_RATING_FILTER",
                "Rating filter must be between 1 and 5"
            );
        }
    }

    private String normalizeMediaFilter(String mediaFilter) {
        if (mediaFilter == null || mediaFilter.isBlank()) {
            return "ALL";
        }
        String normalized = mediaFilter.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_MEDIA_FILTERS.contains(normalized)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_MEDIA_FILTER",
                "Unsupported mediaFilter: " + mediaFilter
            );
        }
        return normalized;
    }

    private void validateSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return;
        }
        String normalized = sort.trim().toLowerCase(Locale.ROOT);
        if (!"newest".equals(normalized)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_SORT",
                "Unsupported sort: " + sort
            );
        }
    }

    private Pageable buildPageable(Integer page, Integer size) {
        int effectivePage = page == null ? DEFAULT_PAGE : page;
        if (effectivePage < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page index must be >= 0");
        }
        int effectiveSize = size == null ? DEFAULT_SIZE : size;
        if (effectiveSize <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE_SIZE", "Page size must be > 0");
        }
        return PageRequest.of(effectivePage, Math.min(effectiveSize, MAX_SIZE));
    }

    private Map<Long, List<ReviewMediaResponse>> loadMediaByReviewIds(
        MediaEntityType entityType,
        MediaPurpose purpose,
        List<Long> reviewIds
    ) {
        List<MediaLink> links = mediaLinkRepository.findEntityMediaLinksByEntityIds(
            entityType,
            reviewIds,
            MediaVisibility.PUBLIC,
            purpose,
            MediaStatus.ATTACHED
        );
        Map<Long, List<ReviewMediaResponse>> mediaByReviewId = new HashMap<>();
        for (MediaLink link : links) {
            ReviewMediaResponse dto = reviewMapper.toMediaResponse(
                link,
                storageProvider.buildPublicUrl(link.getMedia().getStorageKey())
            );
            mediaByReviewId.computeIfAbsent(link.getEntityId(), ignored -> new ArrayList<>()).add(dto);
        }
        return mediaByReviewId;
    }

    private Map<Long, ReviewReplyResponse> loadRepliesByReviewIds(ReviewType reviewType, List<Long> reviewIds) {
        List<ReviewReply> replies = reviewReplyRepository.findWithStoreByReviewTypeAndReviewIdIn(reviewType, reviewIds);
        Map<Long, ReviewReplyResponse> replyByReviewId = new HashMap<>();
        for (ReviewReply reply : replies) {
            replyByReviewId.put(reply.getReviewId(), reviewMapper.toReplyResponse(reply));
        }
        return replyByReviewId;
    }

    private ReviewSummaryResponse buildSummary(List<Object[]> ratingRows, List<Object[]> mediaRows) {
        Map<Integer, Long> ratingCounts = new LinkedHashMap<>();
        for (int star = 1; star <= 5; star++) {
            ratingCounts.put(star, 0L);
        }

        long totalVisibleReviews = 0L;
        long ratingSum = 0L;
        for (Object[] row : ratingRows) {
            if (row == null || row.length < 2 || row[0] == null || row[1] == null) {
                continue;
            }
            int rating = ((Number) row[0]).intValue();
            long count = ((Number) row[1]).longValue();
            if (rating >= 1 && rating <= 5) {
                ratingCounts.put(rating, count);
                totalVisibleReviews += count;
                ratingSum += rating * count;
            }
        }

        double averageRating = totalVisibleReviews == 0L
            ? 0.0
            : BigDecimal.valueOf(ratingSum)
                .divide(BigDecimal.valueOf(totalVisibleReviews), 1, RoundingMode.HALF_UP)
                .doubleValue();

        long withImageCount = 0L;
        long withVideoCount = 0L;
        long withImageAndVideoCount = 0L;
        if (mediaRows != null && !mediaRows.isEmpty() && mediaRows.get(0) != null) {
            Object[] row = mediaRows.get(0);
            withImageCount = row.length > 0 && row[0] != null ? ((Number) row[0]).longValue() : 0L;
            withVideoCount = row.length > 1 && row[1] != null ? ((Number) row[1]).longValue() : 0L;
            withImageAndVideoCount = row.length > 2 && row[2] != null ? ((Number) row[2]).longValue() : 0L;
        }

        return ReviewSummaryResponse.builder()
            .averageRating(averageRating)
            .totalVisibleReviews(totalVisibleReviews)
            .ratingCounts(ratingCounts)
            .withImageCount(withImageCount)
            .withVideoCount(withVideoCount)
            .withImageAndVideoCount(withImageAndVideoCount)
            .build();
    }
}
