package com.smartshop.modules.order.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.order.dto.CancelOrderRequest;
import com.smartshop.modules.order.dto.SellerOrderResponse;
import com.smartshop.modules.order.service.OrderService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller-orders")
public class CustomerSellerOrderController {

    private final OrderService orderService;

    public CustomerSellerOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PutMapping("/{id}/cancel")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<ApiResponse<SellerOrderResponse>> cancelByCustomer(
        @PathVariable Long id,
        @Valid @RequestBody(required = false) CancelOrderRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        SellerOrderResponse cancelled = orderService.cancelSellerOrderByCustomer(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Order cancelled successfully", cancelled));
    }
}
