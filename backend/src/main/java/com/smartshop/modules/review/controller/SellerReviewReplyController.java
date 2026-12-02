package com.smartshop.modules.review.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.review.dto.ReviewReplyRequest;
import com.smartshop.modules.review.dto.ReviewReplyResponse;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.service.ReviewReplyService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller/reviews")
@PreAuthorize("hasRole('SELLER')")
public class SellerReviewReplyController {

    private final ReviewReplyService reviewReplyService;

    public SellerReviewReplyController(ReviewReplyService reviewReplyService) {
        this.reviewReplyService = reviewReplyService;
    }

    @PutMapping("/{reviewType}/{reviewId}/reply")
    public ResponseEntity<ApiResponse<ReviewReplyResponse>> upsertReply(
        @PathVariable ReviewType reviewType,
        @PathVariable Long reviewId,
        @Valid @RequestBody ReviewReplyRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReviewReplyResponse response = reviewReplyService.upsertReply(
            currentUser.getUserId(),
            reviewType,
            reviewId,
            request
        );
        return ResponseEntity.ok(ApiResponse.ok("Seller reply saved", response));
    }

    @DeleteMapping("/{reviewType}/{reviewId}/reply")
    public ResponseEntity<ApiResponse<Void>> deleteReply(
        @PathVariable ReviewType reviewType,
        @PathVariable Long reviewId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        reviewReplyService.deleteReply(currentUser.getUserId(), reviewType, reviewId);
        return ResponseEntity.ok(ApiResponse.ok("Seller reply deleted", null));
    }
}
