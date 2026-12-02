package com.smartshop.modules.review.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.review.dto.ReviewReplyRequest;
import com.smartshop.modules.review.dto.ReviewReplyResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewReply;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.mapper.ReviewMapper;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewReplyRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewReplyService {

    private static final int MAX_REPLY_LENGTH = 2000;

    private final ReviewReplyRepository reviewReplyRepository;
    private final ProductReviewRepository productReviewRepository;
    private final StoreReviewRepository storeReviewRepository;
    private final UserRepository userRepository;
    private final ReviewMapper reviewMapper;

    public ReviewReplyService(
        ReviewReplyRepository reviewReplyRepository,
        ProductReviewRepository productReviewRepository,
        StoreReviewRepository storeReviewRepository,
        UserRepository userRepository,
        ReviewMapper reviewMapper
    ) {
        this.reviewReplyRepository = reviewReplyRepository;
        this.productReviewRepository = productReviewRepository;
        this.storeReviewRepository = storeReviewRepository;
        this.userRepository = userRepository;
        this.reviewMapper = reviewMapper;
    }

    private record ReviewTarget(ReviewStatus status, Store store) {}

    @Transactional
    public ReviewReplyResponse createReply(
        Long sellerUserId,
        ReviewType reviewType,
        Long reviewId,
        ReviewReplyRequest request
    ) {
        ReviewTarget target = lockAndAuthorizeReview(sellerUserId, reviewType, reviewId);
        String replyText = validateAndTrimReplyText(request);

        if (target.status() == ReviewStatus.HIDDEN) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_HIDDEN",
                "Cannot reply to a hidden review"
            );
        }

        if (reviewReplyRepository.findByReviewTypeAndReviewId(reviewType, reviewId).isPresent()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_REPLY_ALREADY_EXISTS",
                "A seller reply already exists for this review"
            );
        }

        User sellerUser = userRepository.getReferenceById(sellerUserId);
        ReviewReply saved;
        try {
            saved = reviewReplyRepository.saveAndFlush(ReviewReply.builder()
                .reviewType(reviewType)
                .reviewId(reviewId)
                .store(target.store())
                .sellerUser(sellerUser)
                .replyText(replyText)
                .build());
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_REPLY_ALREADY_EXISTS",
                "A seller reply already exists for this review"
            );
        }

        return reviewMapper.toReplyResponse(saved);
    }

    @Transactional
    public ReviewReplyResponse upsertReply(
        Long sellerUserId,
        ReviewType reviewType,
        Long reviewId,
        ReviewReplyRequest request
    ) {
        ReviewTarget target = lockAndAuthorizeReview(sellerUserId, reviewType, reviewId);
        String replyText = validateAndTrimReplyText(request);

        if (target.status() == ReviewStatus.HIDDEN) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_HIDDEN",
                "Cannot reply to or edit reply for a hidden review"
            );
        }

        ReviewReply existing = reviewReplyRepository
            .lockByReviewTypeAndReviewIdForUpdate(reviewType.name(), reviewId)
            .orElse(null);
        if (existing != null) {
            existing.setReplyText(replyText);
            return reviewMapper.toReplyResponse(reviewReplyRepository.saveAndFlush(existing));
        }

        User sellerUser = userRepository.getReferenceById(sellerUserId);
        try {
            ReviewReply saved = reviewReplyRepository.saveAndFlush(ReviewReply.builder()
                .reviewType(reviewType)
                .reviewId(reviewId)
                .store(target.store())
                .sellerUser(sellerUser)
                .replyText(replyText)
                .build());
            return reviewMapper.toReplyResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_REPLY_ALREADY_EXISTS",
                "A seller reply already exists for this review"
            );
        }
    }

    @Transactional
    public ReviewReplyResponse updateReply(
        Long sellerUserId,
        ReviewType reviewType,
        Long reviewId,
        ReviewReplyRequest request
    ) {
        ReviewTarget target = lockAndAuthorizeReview(sellerUserId, reviewType, reviewId);
        String replyText = validateAndTrimReplyText(request);

        if (target.status() == ReviewStatus.HIDDEN) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_HIDDEN",
                "Cannot edit reply for a hidden review"
            );
        }

        ReviewReply reply = reviewReplyRepository
            .lockByReviewTypeAndReviewIdForUpdate(reviewType.name(), reviewId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "REVIEW_REPLY_NOT_FOUND",
                "Seller reply not found"
            ));

        reply.setReplyText(replyText);
        ReviewReply saved = reviewReplyRepository.saveAndFlush(reply);
        return reviewMapper.toReplyResponse(saved);
    }

    @Transactional
    public void deleteReply(Long sellerUserId, ReviewType reviewType, Long reviewId) {
        lockAndAuthorizeReview(sellerUserId, reviewType, reviewId);

        ReviewReply reply = reviewReplyRepository
            .lockByReviewTypeAndReviewIdForUpdate(reviewType.name(), reviewId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "REVIEW_REPLY_NOT_FOUND",
                "Seller reply not found"
            ));

        reviewReplyRepository.delete(reply);
        reviewReplyRepository.flush();
    }

    // ─── Helpers ────────────────────────────────────────────────────────────────

    private ReviewTarget lockAndAuthorizeReview(Long sellerUserId, ReviewType reviewType, Long reviewId) {
        if (sellerUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        if (reviewType == null || reviewId == null) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "REVIEW_TARGET_REQUIRED",
                "reviewType and reviewId are required"
            );
        }

        return switch (reviewType) {
            case PRODUCT -> {
                productReviewRepository.lockByIdForUpdate(reviewId)
                    .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Product review not found"));
                ProductReview detailed = productReviewRepository.findWithDetailsById(reviewId)
                    .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Product review not found"));
                Store store = detailed.getProduct().getStore();
                if (!store.getUser().getId().equals(sellerUserId)) {
                    throw new BusinessException(
                        HttpStatus.FORBIDDEN,
                        "ACCESS_DENIED",
                        "You do not have permission to manage replies for this store's review"
                    );
                }
                yield new ReviewTarget(detailed.getStatus(), store);
            }
            case STORE -> {
                storeReviewRepository.lockByIdForUpdate(reviewId)
                    .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Store review not found"));
                StoreReview detailed = storeReviewRepository.findWithDetailsById(reviewId)
                    .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Store review not found"));
                Store store = detailed.getStore();
                if (!store.getUser().getId().equals(sellerUserId)) {
                    throw new BusinessException(
                        HttpStatus.FORBIDDEN,
                        "ACCESS_DENIED",
                        "You do not have permission to manage replies for this store's review"
                    );
                }
                yield new ReviewTarget(detailed.getStatus(), store);
            }
        };
    }

    private String validateAndTrimReplyText(ReviewReplyRequest request) {
        if (request == null || request.getReplyText() == null || request.getReplyText().trim().isEmpty()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "REPLY_TEXT_REQUIRED",
                "Reply text must not be blank"
            );
        }
        String trimmed = request.getReplyText().trim();
        if (trimmed.length() > MAX_REPLY_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "REPLY_TEXT_TOO_LONG",
                "Reply text must not exceed " + MAX_REPLY_LENGTH + " characters"
            );
        }
        return trimmed;
    }
}
