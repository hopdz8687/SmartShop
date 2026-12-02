package com.smartshop.modules.review.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.review.dto.ProductReviewResponse;
import com.smartshop.modules.review.dto.ReviewSummaryResponse;
import com.smartshop.modules.review.dto.StoreReviewResponse;
import com.smartshop.modules.review.service.PublicReviewQueryService;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PublicReviewController {

    private final PublicReviewQueryService publicReviewQueryService;

    public PublicReviewController(PublicReviewQueryService publicReviewQueryService) {
        this.publicReviewQueryService = publicReviewQueryService;
    }

    @GetMapping("/products/{productId}/reviews")
    public ResponseEntity<ApiResponse<Page<ProductReviewResponse>>> getProductReviews(
        @PathVariable Long productId,
        @RequestParam(required = false) Integer rating,
        @RequestParam(defaultValue = "ALL") String mediaFilter,
        @RequestParam(required = false) Boolean hasComment,
        @RequestParam(defaultValue = "newest") String sort,
        @RequestParam(defaultValue = "0") Integer page,
        @RequestParam(defaultValue = "10") Integer size
    ) {
        Page<ProductReviewResponse> reviews = publicReviewQueryService.getProductReviews(
            productId,
            rating,
            mediaFilter,
            hasComment,
            sort,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Product reviews retrieved", reviews));
    }

    @GetMapping("/products/{productId}/reviews/summary")
    public ResponseEntity<ApiResponse<ReviewSummaryResponse>> getProductReviewSummary(
        @PathVariable Long productId
    ) {
        ReviewSummaryResponse summary = publicReviewQueryService.getProductReviewSummary(productId);
        return ResponseEntity.ok(ApiResponse.ok("Product review summary retrieved", summary));
    }

    @GetMapping("/stores/{storeId}/reviews")
    public ResponseEntity<ApiResponse<Page<StoreReviewResponse>>> getStoreReviews(
        @PathVariable Long storeId,
        @RequestParam(required = false) Integer rating,
        @RequestParam(defaultValue = "ALL") String mediaFilter,
        @RequestParam(required = false) Boolean hasComment,
        @RequestParam(defaultValue = "newest") String sort,
        @RequestParam(defaultValue = "0") Integer page,
        @RequestParam(defaultValue = "10") Integer size
    ) {
        Page<StoreReviewResponse> reviews = publicReviewQueryService.getStoreReviews(
            storeId,
            rating,
            mediaFilter,
            hasComment,
            sort,
            page,
            size
        );
        return ResponseEntity.ok(ApiResponse.ok("Store reviews retrieved", reviews));
    }

    @GetMapping("/stores/{storeId}/reviews/summary")
    public ResponseEntity<ApiResponse<ReviewSummaryResponse>> getStoreReviewSummary(
        @PathVariable Long storeId
    ) {
        ReviewSummaryResponse summary = publicReviewQueryService.getStoreReviewSummary(storeId);
        return ResponseEntity.ok(ApiResponse.ok("Store review summary retrieved", summary));
    }
}
