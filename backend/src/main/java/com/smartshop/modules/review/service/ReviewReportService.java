package com.smartshop.modules.review.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.review.dto.ReviewReportRequest;
import com.smartshop.modules.review.dto.ReviewReportResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewReport;
import com.smartshop.modules.review.entity.ReviewReportStatus;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.mapper.ReviewMapper;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewReportRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewReportService {

    private static final int MAX_REASON_DETAIL_LENGTH = 1000;

    private final ReviewReportRepository reviewReportRepository;
    private final ProductReviewRepository productReviewRepository;
    private final StoreReviewRepository storeReviewRepository;
    private final UserRepository userRepository;
    private final ReviewMapper reviewMapper;

    public ReviewReportService(
        ReviewReportRepository reviewReportRepository,
        ProductReviewRepository productReviewRepository,
        StoreReviewRepository storeReviewRepository,
        UserRepository userRepository,
        ReviewMapper reviewMapper
    ) {
        this.reviewReportRepository = reviewReportRepository;
        this.productReviewRepository = productReviewRepository;
        this.storeReviewRepository = storeReviewRepository;
        this.userRepository = userRepository;
        this.reviewMapper = reviewMapper;
    }

    @Transactional
    public ReviewReportResponse createReport(
        Long customerUserId,
        ReviewType reviewType,
        Long reviewId,
        ReviewReportRequest request
    ) {
        if (customerUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        if (reviewType == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "REVIEW_TYPE_REQUIRED", "Review type is required");
        }
        if (reviewId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "REVIEW_ID_REQUIRED", "Review ID is required");
        }
        if (request == null || request.getReasonCode() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "REASON_CODE_REQUIRED", "Reason code is required");
        }

        String reasonDetail = trimToNull(request.getReasonDetail());
        if (reasonDetail != null && reasonDetail.length() > MAX_REASON_DETAIL_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "REASON_DETAIL_TOO_LONG",
                "Reason detail must not exceed " + MAX_REASON_DETAIL_LENGTH + " characters"
            );
        }

        User reporter = userRepository.findById(customerUserId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED",
                "Authenticated user not found"
            ));

        // Lock target review FOR UPDATE to serialize with Hard Delete on the parent review.
        lockReviewTarget(reviewType, reviewId, customerUserId);

        if (reviewReportRepository.existsByReviewTypeAndReviewIdAndReporterUserId(
            reviewType,
            reviewId,
            customerUserId
        )) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_REPORT_ALREADY_EXISTS",
                "You have already reported this review"
            );
        }

        ReviewReport saved;
        try {
            saved = reviewReportRepository.saveAndFlush(ReviewReport.builder()
                .reviewType(reviewType)
                .reviewId(reviewId)
                .reporterUser(reporter)
                .reasonCode(request.getReasonCode())
                .reasonDetail(reasonDetail)
                .status(ReviewReportStatus.PENDING)
                .build());
        } catch (DataIntegrityViolationException ex) {
            if (isDuplicateReportConstraint(ex)) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "REVIEW_REPORT_ALREADY_EXISTS",
                    "You have already reported this review"
                );
            }
            throw ex;
        }

        return reviewMapper.toReportResponse(saved);
    }

    private void lockReviewTarget(ReviewType reviewType, Long reviewId, Long customerUserId) {
        ReviewStatus status;
        Long authorUserId;
        if (reviewType == ReviewType.PRODUCT) {
            ProductReview review = productReviewRepository.lockByIdForUpdate(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Product review not found: " + reviewId));
            status = review.getStatus();
            authorUserId = review.getUser().getId();
        } else {
            StoreReview review = storeReviewRepository.lockByIdForUpdate(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Store review not found: " + reviewId));
            status = review.getStatus();
            authorUserId = review.getUser().getId();
        }

        if (status != ReviewStatus.VISIBLE) {
            throw new ResourceNotFoundException("REVIEW_NOT_FOUND", "Review not found: " + reviewId);
        }
        if (authorUserId.equals(customerUserId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You cannot report your own review"
            );
        }
    }

    public boolean isDuplicateReportConstraint(DataIntegrityViolationException ex) {
        if (ex == null) {
            return false;
        }
        Throwable current = ex;
        while (current != null) {
            if (current instanceof ConstraintViolationException cve) {
                String constraintName = cve.getConstraintName();
                if (constraintName != null
                    && constraintName.toLowerCase().contains("uk_review_reports_unique_reporter")) {
                    return true;
                }
            }
            String message = current.getMessage();
            if (message != null && message.toLowerCase().contains("uk_review_reports_unique_reporter")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
