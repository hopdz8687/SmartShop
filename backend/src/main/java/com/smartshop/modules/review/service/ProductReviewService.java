package com.smartshop.modules.review.service;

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
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.review.dto.ProductReviewRequest;
import com.smartshop.modules.review.dto.ProductReviewResponse;
import com.smartshop.modules.review.dto.ReviewMediaResponse;
import com.smartshop.modules.review.dto.ReviewReplyResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.mapper.ReviewMapper;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewReplyRepository;
import com.smartshop.modules.review.repository.ReviewReportRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ProductReviewService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_COMMENT_LENGTH = 2000;
    private static final Set<ReturnRequestStatus> LOCKING_RETURN_STATUSES = EnumSet.of(
        ReturnRequestStatus.REQUESTED,
        ReturnRequestStatus.APPROVED,
        ReturnRequestStatus.DISPUTED,
        ReturnRequestStatus.RETURN_SHIPPED,
        ReturnRequestStatus.RETURN_RECEIVED,
        ReturnRequestStatus.REFUNDED
    );

    private final ProductReviewRepository productReviewRepository;
    private final OrderItemRepository orderItemRepository;
    private final SellerOrderRepository sellerOrderRepository;
    private final ReturnRequestRepository returnRequestRepository;
    private final ReviewReplyRepository reviewReplyRepository;
    private final ReviewReportRepository reviewReportRepository;
    private final MediaLinkRepository mediaLinkRepository;
    private final MediaLinkService mediaLinkService;
    private final StorageProvider storageProvider;
    private final ReviewMapper reviewMapper;

    public ProductReviewService(
        ProductReviewRepository productReviewRepository,
        OrderItemRepository orderItemRepository,
        SellerOrderRepository sellerOrderRepository,
        ReturnRequestRepository returnRequestRepository,
        ReviewReplyRepository reviewReplyRepository,
        ReviewReportRepository reviewReportRepository,
        MediaLinkRepository mediaLinkRepository,
        MediaLinkService mediaLinkService,
        StorageProvider storageProvider,
        ReviewMapper reviewMapper
    ) {
        this.productReviewRepository = productReviewRepository;
        this.orderItemRepository = orderItemRepository;
        this.sellerOrderRepository = sellerOrderRepository;
        this.returnRequestRepository = returnRequestRepository;
        this.reviewReplyRepository = reviewReplyRepository;
        this.reviewReportRepository = reviewReportRepository;
        this.mediaLinkRepository = mediaLinkRepository;
        this.mediaLinkService = mediaLinkService;
        this.storageProvider = storageProvider;
        this.reviewMapper = reviewMapper;
    }

    @Transactional
    public ProductReviewResponse createProductReview(Long customerId, ProductReviewRequest request) {
        requireAuthenticatedUser(customerId);
        if (request == null || request.getOrderItemId() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "ORDER_ITEM_ID_REQUIRED", "Order item ID is required");
        }
        validateRatingAndComment(request.getRating(), request.getComment());
        List<Long> desiredMediaIds = normalizeMediaIds(request.getMediaIds());

        OrderItem orderItem = orderItemRepository.findWithOrderContextById(request.getOrderItemId())
            .orElseThrow(() -> new ResourceNotFoundException("ORDER_ITEM_NOT_FOUND", "Order item not found"));

        if (!orderItem.getSellerOrder().getOrder().getUser().getId().equals(customerId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You can only review items from your own orders"
            );
        }

        Long sellerOrderId = orderItem.getSellerOrder().getId();
        sellerOrderRepository.lockByIdForUpdate(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SELLER_ORDER_NOT_FOUND", "Seller order not found"));

        if (orderItem.getSellerOrder().getStatus() != SellerOrderStatus.DELIVERED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_ORDER_STATE",
                "Product review is only allowed for DELIVERED orders"
            );
        }

        if (returnRequestRepository.existsBySellerOrderIdAndStatusIn(sellerOrderId, LOCKING_RETURN_STATUSES)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_LOCKED_BY_RETURN",
                "Cannot create review while a return request is active or refunded"
            );
        }

        if (productReviewRepository.existsByOrderItemId(orderItem.getId())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_ALREADY_EXISTS",
                "A product review already exists for this order item"
            );
        }

        ProductReview saved;
        try {
            saved = productReviewRepository.saveAndFlush(ProductReview.builder()
                .user(orderItem.getSellerOrder().getOrder().getUser())
                .product(orderItem.getVariant().getProduct())
                .orderItem(orderItem)
                .rating(request.getRating())
                .comment(trimToNull(request.getComment()))
                .status(ReviewStatus.VISIBLE)
                .build());
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_ALREADY_EXISTS",
                "A product review already exists for this order item"
            );
        }

        if (!desiredMediaIds.isEmpty()) {
            List<MediaAttachItem> items = new ArrayList<>(desiredMediaIds.size());
            for (int i = 0; i < desiredMediaIds.size(); i++) {
                items.add(new MediaAttachItem(desiredMediaIds.get(i), i));
            }
            mediaLinkService.attachMedia(customerId, MediaEntityType.PRODUCT_REVIEW, saved.getId(), items);
        }

        return buildResponse(saved);
    }

    @Transactional
    public ProductReviewResponse updateProductReview(
        Long customerId,
        Long reviewId,
        ProductReviewRequest request
    ) {
        if (request == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Review update request is required");
        }
        return updateProductReview(customerId, reviewId, request.getRating(), request.getComment(), request.getMediaIds());
    }

    @Transactional
    public ProductReviewResponse updateProductReview(
        Long customerId,
        Long reviewId,
        Integer rating,
        String comment,
        List<Long> mediaIds
    ) {
        requireAuthenticatedUser(customerId);
        validateRatingAndComment(rating, comment);
        List<Long> desiredMediaIds = normalizeMediaIds(mediaIds);

        ProductReview review = productReviewRepository.lockByIdForUpdate(reviewId)
            .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Product review not found"));

        if (!review.getUser().getId().equals(customerId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You can only edit your own product review"
            );
        }

        if (review.getStatus() == ReviewStatus.HIDDEN) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_HIDDEN",
                "Hidden review cannot be edited"
            );
        }

        ProductReview detailed = productReviewRepository.findWithDetailsById(reviewId)
            .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Product review not found"));
        Long sellerOrderId = detailed.getOrderItem().getSellerOrder().getId();

        sellerOrderRepository.lockByIdForUpdate(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SELLER_ORDER_NOT_FOUND", "Seller order not found"));

        if (returnRequestRepository.existsBySellerOrderIdAndStatusIn(sellerOrderId, LOCKING_RETURN_STATUSES)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_LOCKED_BY_RETURN",
                "Cannot edit review while a return request is active or refunded"
            );
        }

        detailed.setRating(rating);
        detailed.setComment(trimToNull(comment));
        detailed.setEditedAt(LocalDateTime.now(APP_ZONE));
        ProductReview saved = productReviewRepository.saveAndFlush(detailed);

        reconcileReviewMedia(customerId, saved.getId(), desiredMediaIds);

        return buildResponse(saved);
    }

    @Transactional
    public void deleteProductReview(Long customerId, Long reviewId) {
        requireAuthenticatedUser(customerId);

        ProductReview review = productReviewRepository.lockByIdForUpdate(reviewId)
            .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Product review not found"));

        if (!review.getUser().getId().equals(customerId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You can only delete your own product review"
            );
        }

        // 1. Detach media while review still exists so MediaLinkService can lock & authorize target
        List<MediaLink> existingLinks = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT_REVIEW,
            reviewId
        );
        if (!existingLinks.isEmpty()) {
            List<Long> mediaIds = existingLinks.stream()
                .map(link -> link.getMedia().getId())
                .toList();
            mediaLinkService.detachMedia(customerId, MediaEntityType.PRODUCT_REVIEW, reviewId, mediaIds);
        }

        // 2. Delete related Seller Reply and Reports (Moderation Logs preserved via ON DELETE SET NULL)
        reviewReplyRepository.deleteByReviewTypeAndReviewId(ReviewType.PRODUCT, reviewId);
        reviewReportRepository.deleteByReviewTypeAndReviewId(ReviewType.PRODUCT, reviewId);

        // 3. Hard delete the Review row (re-fetch managed instance after modifying clearAutomatically)
        productReviewRepository.findById(reviewId).ifPresent(productReviewRepository::delete);
        productReviewRepository.flush();
    }

    // ─── Helpers ────────────────────────────────────────────────────────────────

    private void reconcileReviewMedia(Long customerId, Long reviewId, List<Long> desiredMediaIds) {
        List<MediaLink> existingLinks = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT_REVIEW,
            reviewId
        );

        Set<Long> existingIds = new HashSet<>();
        for (MediaLink link : existingLinks) {
            existingIds.add(link.getMedia().getId());
        }
        Set<Long> desiredSet = new HashSet<>(desiredMediaIds);

        List<Long> toDetach = existingLinks.stream()
            .map(link -> link.getMedia().getId())
            .filter(id -> !desiredSet.contains(id))
            .toList();
        if (!toDetach.isEmpty()) {
            mediaLinkService.detachMedia(customerId, MediaEntityType.PRODUCT_REVIEW, reviewId, toDetach);
        }

        List<MediaAttachItem> toAttach = new ArrayList<>();
        for (int i = 0; i < desiredMediaIds.size(); i++) {
            Long mediaId = desiredMediaIds.get(i);
            if (!existingIds.contains(mediaId)) {
                toAttach.add(new MediaAttachItem(mediaId, i));
            }
        }
        if (!toAttach.isEmpty()) {
            mediaLinkService.attachMedia(customerId, MediaEntityType.PRODUCT_REVIEW, reviewId, toAttach);
        }

        if (!desiredMediaIds.isEmpty()) {
            Map<Long, Integer> orderMap = new HashMap<>();
            for (int i = 0; i < desiredMediaIds.size(); i++) {
                orderMap.put(desiredMediaIds.get(i), i);
            }
            List<MediaLink> currentLinks = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
                MediaEntityType.PRODUCT_REVIEW,
                reviewId
            );
            for (MediaLink link : currentLinks) {
                Integer targetOrder = orderMap.get(link.getMedia().getId());
                if (targetOrder != null) {
                    link.setDisplayOrder(targetOrder);
                }
            }
            mediaLinkRepository.saveAllAndFlush(currentLinks);
        }
    }

    private ProductReviewResponse buildResponse(ProductReview review) {
        ProductReview hydrated = productReviewRepository.findWithDetailsById(review.getId())
            .orElse(review);

        List<MediaLink> links = mediaLinkRepository.findEntityMediaLinks(
            MediaEntityType.PRODUCT_REVIEW,
            hydrated.getId(),
            MediaVisibility.PUBLIC,
            MediaPurpose.PRODUCT_REVIEW,
            MediaStatus.ATTACHED
        );
        List<ReviewMediaResponse> mediaDtos = links.stream()
            .map(link -> reviewMapper.toMediaResponse(
                link,
                storageProvider.buildPublicUrl(link.getMedia().getStorageKey())
            ))
            .toList();

        ReviewReplyResponse replyDto = reviewReplyRepository
            .findByReviewTypeAndReviewId(ReviewType.PRODUCT, hydrated.getId())
            .map(reviewMapper::toReplyResponse)
            .orElse(null);

        return reviewMapper.toProductReviewResponse(hydrated, mediaDtos, replyDto);
    }

    private void requireAuthenticatedUser(Long userId) {
        if (userId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
    }

    private void validateRatingAndComment(Integer rating, String comment) {
        if (rating == null || rating < 1 || rating > 5) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_RATING", "Rating must be between 1 and 5");
        }
        if (comment != null && comment.length() > MAX_COMMENT_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "COMMENT_TOO_LONG",
                "Comment must not exceed " + MAX_COMMENT_LENGTH + " characters"
            );
        }
    }

    private List<Long> normalizeMediaIds(List<Long> rawMediaIds) {
        if (rawMediaIds == null || rawMediaIds.isEmpty()) {
            return List.of();
        }
        List<Long> normalized = new ArrayList<>(rawMediaIds.size());
        Set<Long> seen = new HashSet<>();
        for (Long id : rawMediaIds) {
            if (id == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_ID_REQUIRED", "Media ID must not be null");
            }
            if (!seen.add(id)) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "MEDIA_DUPLICATE_ID",
                    "Duplicate mediaId in request: " + id
                );
            }
            normalized.add(id);
        }
        return normalized;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
