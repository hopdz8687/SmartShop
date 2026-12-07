package com.smartshop.modules.order.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.order.dto.CancelOrderRequest;
import com.smartshop.modules.order.dto.SellerOrderManageResponse;
import com.smartshop.modules.order.service.OrderService;
import com.smartshop.modules.shipment.dto.ShipOrderRequest;
import com.smartshop.modules.shipment.dto.ShipmentResponse;
import com.smartshop.modules.shipment.service.ShipmentService;
import com.smartshop.security.CustomUserDetails;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/seller/orders")
public class SellerOrderController {

    private final OrderService orderService;
    private final ShipmentService shipmentService;

    public SellerOrderController(OrderService orderService, ShipmentService shipmentService) {
        this.orderService = orderService;
        this.shipmentService = shipmentService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<Page<SellerOrderManageResponse>>> listMyStoreOrders(
        @AuthenticationPrincipal CustomUserDetails currentUser,
        @RequestParam(required = false) String statusGroup,
        @PageableDefault(size = 10) Pageable pageable
    ) {
        Page<SellerOrderManageResponse> page = orderService.getSellerOrders(
            currentUser.getUserId(), statusGroup, pageable
        );
        return ResponseEntity.ok(ApiResponse.ok("Seller orders retrieved", page));
    }

    @GetMapping("/status-counts")
    public ResponseEntity<ApiResponse<java.util.Map<String, Long>>> getMyStoreOrderStatusCounts(
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
            "Seller order status counts retrieved",
            orderService.getSellerOrderStatusCounts(currentUser.getUserId())
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<SellerOrderManageResponse>> getMyStoreOrderDetail(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        SellerOrderManageResponse detail = orderService.getSellerOrderDetail(
            currentUser.getUserId(), id
        );
        return ResponseEntity.ok(ApiResponse.ok("Seller order retrieved", detail));
    }

    @PutMapping("/{id}/confirm")
    public ResponseEntity<ApiResponse<SellerOrderManageResponse>> confirmOrder(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        SellerOrderManageResponse updated = orderService.confirmSellerOrder(
            currentUser.getUserId(), id
        );
        return ResponseEntity.ok(ApiResponse.ok("Seller order confirmed", updated));
    }

    @PutMapping("/{id}/processing")
    public ResponseEntity<ApiResponse<SellerOrderManageResponse>> startProcessing(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        SellerOrderManageResponse updated = orderService.startProcessingSellerOrder(
            currentUser.getUserId(), id
        );
        return ResponseEntity.ok(ApiResponse.ok("Seller order is now processing", updated));
    }

    @PutMapping("/{id}/ship")
    public ResponseEntity<ApiResponse<ShipmentResponse>> shipOrder(
        @PathVariable Long id,
        @Valid @RequestBody(required = false) ShipOrderRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ShipmentResponse shipment = shipmentService.shipSellerOrder(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Seller order shipped", shipment));
    }

    @GetMapping("/{id}/shipment")
    public ResponseEntity<ApiResponse<ShipmentResponse>> getShipment(
        @PathVariable Long id,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        ShipmentResponse shipment = shipmentService.getSellerOrderShipment(
            currentUser.getUserId(), id
        );
        return ResponseEntity.ok(ApiResponse.ok("Shipment retrieved", shipment));
    }

    @PutMapping("/{id}/cancel")
    public ResponseEntity<ApiResponse<SellerOrderManageResponse>> cancelOrder(
        @PathVariable Long id,
        @Valid @RequestBody(required = false) CancelOrderRequest request,
        @AuthenticationPrincipal CustomUserDetails currentUser
    ) {
        SellerOrderManageResponse cancelled = orderService.cancelSellerOrderBySeller(
            currentUser.getUserId(), id, request
        );
        return ResponseEntity.ok(ApiResponse.ok("Seller order cancelled", cancelled));
    }
}
