package com.smartshop.modules.shipment.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.shipment.dto.AdminPendingShipmentResponse;
import com.smartshop.modules.shipment.dto.ShipmentResponse;
import com.smartshop.modules.shipment.service.ShipmentService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/shipments")
public class AdminShipmentController {

    private final ShipmentService shipmentService;

    public AdminShipmentController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @GetMapping("/pending-delivery")
    public ResponseEntity<ApiResponse<Page<AdminPendingShipmentResponse>>> getPendingDelivery(
        @RequestParam(required = false) String keyword,
        @PageableDefault(size = 10) Pageable pageable
    ) {
        Page<AdminPendingShipmentResponse> page = shipmentService.getPendingDeliveryShipments(keyword, pageable);
        return ResponseEntity.ok(ApiResponse.ok("Pending delivery shipments retrieved", page));
    }

    @PutMapping("/{id}/delivered")
    public ResponseEntity<ApiResponse<ShipmentResponse>> confirmDelivered(@PathVariable Long id) {
        ShipmentResponse response = shipmentService.confirmShipmentDelivered(id);
        return ResponseEntity.ok(ApiResponse.ok("Shipment marked as delivered", response));
    }
}
