package com.smartshop.modules.review.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.review.dto.AdminReviewDeleteRequest;
import com.smartshop.modules.review.dto.AdminReviewItemResponse;
import com.smartshop.modules.review.dto.AdminReviewModerationRequest;
import com.smartshop.modules.review.dto.AdminReviewReportHandleRequest;
import com.smartshop.modules.review.dto.ReviewModerationLogResponse;
import com.smartshop.modules.review.dto.ReviewReportResponse;
import com.smartshop.modules.review.entity.ReviewModerationAction;
import com.smartshop.modules.review.entity.ReviewReportStatus;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.service.ReviewModerationService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/reviews")
@PreAuthorize("hasRole('ADMIN')")
public class AdminReviewModerationController {

    private final ReviewModerationService reviewModerationService;

    public AdminReviewModerationController(ReviewModerationService reviewModerationService) {
        this.reviewModerationService = reviewModerationService;
    }

    @GetMapping("/reports")
    public ResponseEntity<ApiResponse<Page<ReviewReportResponse>>> getReports(
        @RequestParam(required = false) ReviewReportStatus status,
        @RequestParam(defaultValue = "0") Integer page,
        @RequestParam(defaultValue = "10") Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Page<ReviewReportResponse> reports = reviewModerationService.getReportsForAdmin(
            currentUser.getUserId(),
            status,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Review reports retrieved", reports));
    }

    @PutMapping("/reports/{reportId}")
    public ResponseEntity<ApiResponse<ReviewReportResponse>> handleReport(
        @PathVariable Long reportId,
        @Valid @RequestBody AdminReviewReportHandleRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReviewReportResponse response = "RESOLVE_HIDE".equals(request.getAction())
            ? reviewModerationService.resolveReportAndHideReview(
                currentUser.getUserId(),
                reportId,
                request.getResolutionNote()
            )
            : reviewModerationService.dismissReport(
                currentUser.getUserId(),
                reportId,
                request.getResolutionNote()
            );
        return ResponseEntity.ok(ApiResponse.ok("Review report handled", response));
    }

    @PutMapping("/{reviewType}/{reviewId}/moderation")
    public ResponseEntity<ApiResponse<ReviewModerationLogResponse>> moderateReview(
        @PathVariable ReviewType reviewType,
        @PathVariable Long reviewId,
        @Valid @RequestBody AdminReviewModerationRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReviewModerationLogResponse response = "HIDE".equals(request.getAction())
            ? reviewModerationService.hideReview(
                currentUser.getUserId(),
                reviewType,
                reviewId,
                request.getReason()
            )
            : reviewModerationService.unhideReview(
                currentUser.getUserId(),
                reviewType,
                reviewId,
                request.getReason()
            );
        return ResponseEntity.ok(ApiResponse.ok("Review moderation processed", response));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<AdminReviewItemResponse>>> listReviews(
        @RequestParam(defaultValue = "PRODUCT") ReviewType reviewType,
        @RequestParam(required = false) ReviewStatus status,
        @RequestParam(required = false) Long targetId,
        @RequestParam(required = false) Long productId,
        @RequestParam(required = false) Long storeId,
        @RequestParam(required = false) Long userId,
        @RequestParam(required = false) Integer rating,
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "0") Integer page,
        @RequestParam(defaultValue = "10") Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Long effectiveTargetId = targetId != null
            ? targetId
            : (reviewType == ReviewType.PRODUCT ? productId : storeId);
        Page<AdminReviewItemResponse> result = reviewModerationService.getReviewsForAdmin(
            currentUser.getUserId(),
            reviewType,
            status,
            effectiveTargetId,
            userId,
            rating,
            keyword,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Reviews retrieved", result));
    }

    @DeleteMapping("/{reviewType}/{reviewId}")
    public ResponseEntity<ApiResponse<ReviewModerationLogResponse>> deleteReview(
        @PathVariable ReviewType reviewType,
        @PathVariable Long reviewId,
        @Valid @RequestBody(required = false) AdminReviewDeleteRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReviewModerationLogResponse response = reviewModerationService.deleteReviewByAdmin(
            currentUser.getUserId(),
            reviewType,
            reviewId,
            request != null ? request.getReason() : null
        );
        return ResponseEntity.ok(ApiResponse.ok("Review deleted by admin", response));
    }

    @GetMapping("/moderation-logs")
    public ResponseEntity<ApiResponse<Page<ReviewModerationLogResponse>>> getModerationLogs(
        @RequestParam(required = false) ReviewType reviewType,
        @RequestParam(required = false) Long reviewId,
        @RequestParam(required = false) Long actorUserId,
        @RequestParam(required = false) Long targetAuthorUserId,
        @RequestParam(required = false) ReviewModerationAction action,
        @RequestParam(defaultValue = "0") Integer page,
        @RequestParam(defaultValue = "10") Integer size,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        Page<ReviewModerationLogResponse> result = reviewModerationService.getModerationLogsForAdmin(
            currentUser.getUserId(),
            reviewType,
            reviewId,
            actorUserId,
            targetAuthorUserId,
            action,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Review moderation logs retrieved", result));
    }
}
