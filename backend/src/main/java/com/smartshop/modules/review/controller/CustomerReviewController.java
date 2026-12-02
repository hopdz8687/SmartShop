package com.smartshop.modules.review.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.review.dto.ProductReviewRequest;
import com.smartshop.modules.review.dto.ProductReviewResponse;
import com.smartshop.modules.review.dto.ReviewReportRequest;
import com.smartshop.modules.review.dto.ReviewReportResponse;
import com.smartshop.modules.review.dto.ReviewUpdateRequest;
import com.smartshop.modules.review.dto.StoreReviewRequest;
import com.smartshop.modules.review.dto.StoreReviewResponse;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.service.ProductReviewService;
import com.smartshop.modules.review.service.ReviewReportService;
import com.smartshop.modules.review.service.StoreReviewService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reviews")
@PreAuthorize("hasRole('CUSTOMER')")
public class CustomerReviewController {

    private final ProductReviewService productReviewService;
    private final StoreReviewService storeReviewService;
    private final ReviewReportService reviewReportService;

    public CustomerReviewController(
        ProductReviewService productReviewService,
        StoreReviewService storeReviewService,
        ReviewReportService reviewReportService
    ) {
        this.productReviewService = productReviewService;
        this.storeReviewService = storeReviewService;
        this.reviewReportService = reviewReportService;
    }

    @PostMapping("/products")
    public ResponseEntity<ApiResponse<ProductReviewResponse>> createProductReview(
        @Valid @RequestBody ProductReviewRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ProductReviewResponse created = productReviewService.createProductReview(
            currentUser.getUserId(),
            request
        );
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Product review created", created));
    }

    @PutMapping("/products/{reviewId}")
    public ResponseEntity<ApiResponse<ProductReviewResponse>> updateProductReview(
        @PathVariable Long reviewId,
        @Valid @RequestBody ReviewUpdateRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ProductReviewResponse updated = productReviewService.updateProductReview(
            currentUser.getUserId(),
            reviewId,
            request.getRating(),
            request.getComment(),
            request.getMediaIds()
        );
        return ResponseEntity.ok(ApiResponse.ok("Product review updated", updated));
    }

    @DeleteMapping("/products/{reviewId}")
    public ResponseEntity<ApiResponse<Void>> deleteProductReview(
        @PathVariable Long reviewId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        productReviewService.deleteProductReview(currentUser.getUserId(), reviewId);
        return ResponseEntity.ok(ApiResponse.ok("Product review deleted", null));
    }

    @PostMapping("/stores")
    public ResponseEntity<ApiResponse<StoreReviewResponse>> createStoreReview(
        @Valid @RequestBody StoreReviewRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        StoreReviewResponse created = storeReviewService.createStoreReview(
            currentUser.getUserId(),
            request
        );
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Store review created", created));
    }

    @PutMapping("/stores/{reviewId}")
    public ResponseEntity<ApiResponse<StoreReviewResponse>> updateStoreReview(
        @PathVariable Long reviewId,
        @Valid @RequestBody ReviewUpdateRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        StoreReviewResponse updated = storeReviewService.updateStoreReview(
            currentUser.getUserId(),
            reviewId,
            request.getRating(),
            request.getComment(),
            request.getMediaIds()
        );
        return ResponseEntity.ok(ApiResponse.ok("Store review updated", updated));
    }

    @DeleteMapping("/stores/{reviewId}")
    public ResponseEntity<ApiResponse<Void>> deleteStoreReview(
        @PathVariable Long reviewId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        storeReviewService.deleteStoreReview(currentUser.getUserId(), reviewId);
        return ResponseEntity.ok(ApiResponse.ok("Store review deleted", null));
    }

    @PostMapping("/{reviewType}/{reviewId}/reports")
    public ResponseEntity<ApiResponse<ReviewReportResponse>> createReport(
        @PathVariable ReviewType reviewType,
        @PathVariable Long reviewId,
        @Valid @RequestBody ReviewReportRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ReviewReportResponse created = reviewReportService.createReport(
            currentUser.getUserId(),
            reviewType,
            reviewId,
            request
        );
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(ApiResponse.ok("Review report submitted", created));
    }
}
