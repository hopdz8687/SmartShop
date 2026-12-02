package com.smartshop.modules.review.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.review.dto.ReviewModerationLogResponse;
import com.smartshop.modules.review.dto.ReviewReportResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewModerationAction;
import com.smartshop.modules.review.entity.ReviewModerationLog;
import com.smartshop.modules.review.entity.ReviewReport;
import com.smartshop.modules.review.entity.ReviewReportStatus;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.mapper.ReviewMapper;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewModerationLogRepository;
import com.smartshop.modules.review.repository.ReviewReportRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Service
public class ReviewModerationService {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final int MAX_REASON_LENGTH = 1000;
    private static final String ADMIN_ROLE = "ADMIN";

    private final ProductReviewRepository productReviewRepository;
    private final StoreReviewRepository storeReviewRepository;
    private final ReviewReportRepository reviewReportRepository;
    private final ReviewModerationLogRepository reviewModerationLogRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final ReviewMapper reviewMapper;

    public ReviewModerationService(
        ProductReviewRepository productReviewRepository,
        StoreReviewRepository storeReviewRepository,
        ReviewReportRepository reviewReportRepository,
        ReviewModerationLogRepository reviewModerationLogRepository,
        UserRepository userRepository,
        UserRoleRepository userRoleRepository,
        ReviewMapper reviewMapper
    ) {
        this.productReviewRepository = productReviewRepository;
        this.storeReviewRepository = storeReviewRepository;
        this.reviewReportRepository = reviewReportRepository;
        this.reviewModerationLogRepository = reviewModerationLogRepository;
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.reviewMapper = reviewMapper;
    }

    private record LockedReview(
        ReviewType reviewType,
        Long reviewId,
        ReviewStatus status,
        User author,
        ProductReview productReview,
        StoreReview storeReview
    ) {
        void updateStatus(ReviewStatus newStatus) {
            if (productReview != null) {
                productReview.setStatus(newStatus);
            } else if (storeReview != null) {
                storeReview.setStatus(newStatus);
            }
        }
    }

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 10;
    private static final int MAX_SIZE = 50;

    @Transactional(readOnly = true)
    public Page<ReviewReportResponse> getReportsForAdmin(
        Long adminUserId,
        ReviewReportStatus status,
        Integer page,
        Integer size
    ) {
        requireAdmin(adminUserId);
        int effectivePage = page == null ? DEFAULT_PAGE : page;
        if (effectivePage < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE", "Page index must be >= 0");
        }
        int effectiveSize = size == null ? DEFAULT_SIZE : size;
        if (effectiveSize <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_PAGE_SIZE", "Page size must be > 0");
        }
        Pageable pageable = PageRequest.of(effectivePage, Math.min(effectiveSize, MAX_SIZE));
        Page<ReviewReport> reports = status != null
            ? reviewReportRepository.findByStatusOrderByCreatedAtDescIdDesc(status, pageable)
            : reviewReportRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);
        return reports.map(reviewMapper::toReportResponse);
    }

    @Transactional
    public ReviewModerationLogResponse hideReview(
        Long adminUserId,
        ReviewType reviewType,
        Long reviewId,
        String reason
    ) {
        User adminUser = requireAdmin(adminUserId);
        if (reviewType == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "REVIEW_TYPE_REQUIRED", "Review type is required");
        }
        if (reviewId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "REVIEW_ID_REQUIRED", "Review ID is required");
        }
        String normalizedReason = validateAndTrimReason(reason);

        LockedReview target = lockReviewTarget(reviewType, reviewId);
        if (target.status() != ReviewStatus.VISIBLE) {
            return null;
        }

        target.updateStatus(ReviewStatus.HIDDEN);
        saveReviewTarget(target);

        ReviewModerationLog log = reviewModerationLogRepository.saveAndFlush(ReviewModerationLog.builder()
            .reviewType(reviewType)
            .reviewId(reviewId)
            .targetAuthorUser(target.author())
            .report(null)
            .actorUser(adminUser)
            .action(ReviewModerationAction.HIDE)
            .reviewStatusBefore(ReviewStatus.VISIBLE.name())
            .reviewStatusAfter(ReviewStatus.HIDDEN.name())
            .reportStatusBefore(null)
            .reportStatusAfter(null)
            .reason(normalizedReason)
            .build());

        return reviewMapper.toModerationLogResponse(log);
    }

    @Transactional
    public ReviewModerationLogResponse unhideReview(
        Long adminUserId,
        ReviewType reviewType,
        Long reviewId,
        String reason
    ) {
        User adminUser = requireAdmin(adminUserId);
        if (reviewType == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "REVIEW_TYPE_REQUIRED", "Review type is required");
        }
        if (reviewId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "REVIEW_ID_REQUIRED", "Review ID is required");
        }
        String normalizedReason = validateAndTrimReason(reason);

        LockedReview target = lockReviewTarget(reviewType, reviewId);
        if (target.status() != ReviewStatus.HIDDEN) {
            return null;
        }

        target.updateStatus(ReviewStatus.VISIBLE);
        saveReviewTarget(target);

        ReviewModerationLog log = reviewModerationLogRepository.saveAndFlush(ReviewModerationLog.builder()
            .reviewType(reviewType)
            .reviewId(reviewId)
            .targetAuthorUser(target.author())
            .report(null)
            .actorUser(adminUser)
            .action(ReviewModerationAction.UNHIDE)
            .reviewStatusBefore(ReviewStatus.HIDDEN.name())
            .reviewStatusAfter(ReviewStatus.VISIBLE.name())
            .reportStatusBefore(null)
            .reportStatusAfter(null)
            .reason(normalizedReason)
            .build());

        return reviewMapper.toModerationLogResponse(log);
    }

    @Transactional
    public ReviewReportResponse resolveReportAndHideReview(
        Long adminUserId,
        Long reportId,
        String resolutionNote
    ) {
        User adminUser = requireAdmin(adminUserId);
        if (reportId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "REPORT_ID_REQUIRED", "Report ID is required");
        }
        String normalizedNote = validateAndTrimReason(resolutionNote);

        // Read report target scalar projection first (without loading ReviewReport into L1 cache)
        // so we always lock parent Review BEFORE ReviewReport FOR UPDATE (prevents AB-BA deadlock & stale L1 reads).
        ReviewReportRepository.ReviewTargetProjection reportTarget = reviewReportRepository.findTargetById(reportId)
            .orElseThrow(() -> new ResourceNotFoundException("REVIEW_REPORT_NOT_FOUND", "Review report not found: " + reportId));

        LockedReview target = lockReviewTarget(reportTarget.getReviewType(), reportTarget.getReviewId());
        ReviewReport report = reviewReportRepository.lockByIdForUpdate(reportId)
            .orElseThrow(() -> new ResourceNotFoundException("REVIEW_REPORT_NOT_FOUND", "Review report not found: " + reportId));

        if (report.getStatus() != ReviewReportStatus.PENDING) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_REPORT_ALREADY_HANDLED",
                "Report has already been handled with status " + report.getStatus()
            );
        }

        String reviewStatusBefore = null;
        String reviewStatusAfter = null;
        if (target.status() == ReviewStatus.VISIBLE) {
            target.updateStatus(ReviewStatus.HIDDEN);
            saveReviewTarget(target);
            reviewStatusBefore = ReviewStatus.VISIBLE.name();
            reviewStatusAfter = ReviewStatus.HIDDEN.name();
        }

        report.setStatus(ReviewReportStatus.RESOLVED_HIDDEN);
        report.setHandledByUser(adminUser);
        report.setResolutionNote(normalizedNote);
        report.setHandledAt(LocalDateTime.now(APP_ZONE));
        ReviewReport savedReport = reviewReportRepository.saveAndFlush(report);

        reviewModerationLogRepository.saveAndFlush(ReviewModerationLog.builder()
            .reviewType(target.reviewType())
            .reviewId(target.reviewId())
            .targetAuthorUser(target.author())
            .report(savedReport)
            .actorUser(adminUser)
            .action(ReviewModerationAction.RESOLVE_REPORT_HIDE)
            .reviewStatusBefore(reviewStatusBefore)
            .reviewStatusAfter(reviewStatusAfter)
            .reportStatusBefore(ReviewReportStatus.PENDING.name())
            .reportStatusAfter(ReviewReportStatus.RESOLVED_HIDDEN.name())
            .reason(normalizedNote)
            .build());

        return reviewMapper.toReportResponse(savedReport);
    }

    @Transactional
    public ReviewReportResponse dismissReport(
        Long adminUserId,
        Long reportId,
        String resolutionNote
    ) {
        User adminUser = requireAdmin(adminUserId);
        if (reportId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "REPORT_ID_REQUIRED", "Report ID is required");
        }
        String normalizedNote = validateAndTrimReason(resolutionNote);

        // Read report target scalar projection first (without loading ReviewReport into L1 cache)
        // so we always lock parent Review BEFORE ReviewReport FOR UPDATE.
        ReviewReportRepository.ReviewTargetProjection reportTarget = reviewReportRepository.findTargetById(reportId)
            .orElseThrow(() -> new ResourceNotFoundException("REVIEW_REPORT_NOT_FOUND", "Review report not found: " + reportId));

        LockedReview target = lockReviewTarget(reportTarget.getReviewType(), reportTarget.getReviewId());
        ReviewReport report = reviewReportRepository.lockByIdForUpdate(reportId)
            .orElseThrow(() -> new ResourceNotFoundException("REVIEW_REPORT_NOT_FOUND", "Review report not found: " + reportId));

        if (report.getStatus() != ReviewReportStatus.PENDING) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "REVIEW_REPORT_ALREADY_HANDLED",
                "Report has already been handled with status " + report.getStatus()
            );
        }

        report.setStatus(ReviewReportStatus.DISMISSED);
        report.setHandledByUser(adminUser);
        report.setResolutionNote(normalizedNote);
        report.setHandledAt(LocalDateTime.now(APP_ZONE));
        ReviewReport savedReport = reviewReportRepository.saveAndFlush(report);

        reviewModerationLogRepository.saveAndFlush(ReviewModerationLog.builder()
            .reviewType(target.reviewType())
            .reviewId(target.reviewId())
            .targetAuthorUser(target.author())
            .report(savedReport)
            .actorUser(adminUser)
            .action(ReviewModerationAction.DISMISS_REPORT)
            .reviewStatusBefore(null)
            .reviewStatusAfter(null)
            .reportStatusBefore(ReviewReportStatus.PENDING.name())
            .reportStatusAfter(ReviewReportStatus.DISMISSED.name())
            .reason(normalizedNote)
            .build());

        return reviewMapper.toReportResponse(savedReport);
    }

    private User requireAdmin(Long adminUserId) {
        if (adminUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        User user = userRepository.findById(adminUserId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.UNAUTHORIZED,
                "UNAUTHORIZED",
                "Authenticated user not found"
            ));
        boolean isAdmin = userRoleRepository.findWithRoleByUserId(adminUserId).stream()
            .anyMatch(ur -> ur.getRole() != null && ADMIN_ROLE.equalsIgnoreCase(ur.getRole().getName()));
        if (!isAdmin) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "Admin role is required for review moderation"
            );
        }
        return user;
    }

    private LockedReview lockReviewTarget(ReviewType reviewType, Long reviewId) {
        if (reviewType == ReviewType.PRODUCT) {
            ProductReview review = productReviewRepository.lockByIdForUpdate(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Product review not found: " + reviewId));
            return new LockedReview(ReviewType.PRODUCT, reviewId, review.getStatus(), review.getUser(), review, null);
        }

        StoreReview review = storeReviewRepository.lockByIdForUpdate(reviewId)
            .orElseThrow(() -> new ResourceNotFoundException("REVIEW_NOT_FOUND", "Store review not found: " + reviewId));
        return new LockedReview(ReviewType.STORE, reviewId, review.getStatus(), review.getUser(), null, review);
    }

    private void saveReviewTarget(LockedReview target) {
        if (target.productReview() != null) {
            productReviewRepository.saveAndFlush(target.productReview());
        } else if (target.storeReview() != null) {
            storeReviewRepository.saveAndFlush(target.storeReview());
        }
    }

    private String validateAndTrimReason(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_REASON_LENGTH) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "MODERATION_REASON_TOO_LONG",
                "Reason/note must not exceed " + MAX_REASON_LENGTH + " characters"
            );
        }
        return trimmed;
    }
}
