package com.smartshop.modules.review.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.review.dto.OrderReviewStatusResponse;
import com.smartshop.modules.review.service.OrderReviewEligibilityService;
import com.smartshop.security.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/orders")
@PreAuthorize("hasRole('CUSTOMER')")
public class OrderReviewEligibilityController {

    private final OrderReviewEligibilityService orderReviewEligibilityService;

    public OrderReviewEligibilityController(OrderReviewEligibilityService orderReviewEligibilityService) {
        this.orderReviewEligibilityService = orderReviewEligibilityService;
    }

    @GetMapping("/{orderId}/review-status")
    public ResponseEntity<ApiResponse<OrderReviewStatusResponse>> getOrderReviewStatus(
        @PathVariable Long orderId,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        OrderReviewStatusResponse status = orderReviewEligibilityService.getOrderReviewStatus(
            currentUser.getUserId(),
            orderId
        );
        return ResponseEntity.ok(ApiResponse.ok("Order review status retrieved", status));
    }
}
