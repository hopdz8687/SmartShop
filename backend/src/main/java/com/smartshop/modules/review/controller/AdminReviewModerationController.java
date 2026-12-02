package com.smartshop.modules.review.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.review.dto.AdminReviewModerationRequest;
import com.smartshop.modules.review.dto.AdminReviewReportHandleRequest;
import com.smartshop.modules.review.dto.ReviewModerationLogResponse;
import com.smartshop.modules.review.dto.ReviewReportResponse;
import com.smartshop.modules.review.entity.ReviewReportStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.service.ReviewModerationService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
}
