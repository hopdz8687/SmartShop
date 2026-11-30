package com.smartshop.modules.shipment.controller;

import com.smartshop.common.response.ApiResponse;
import com.smartshop.modules.shipment.dto.ShippingProviderResponse;
import com.smartshop.modules.shipment.service.ShipmentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/shipping-providers")
public class ShippingProviderController {

    private final ShipmentService shipmentService;

    public ShippingProviderController(ShipmentService shipmentService) {
        this.shipmentService = shipmentService;
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<ShippingProviderResponse>>> getActiveProviders() {
        List<ShippingProviderResponse> providers = shipmentService.getActiveShippingProviders();
        return ResponseEntity.ok(ApiResponse.ok("Active shipping providers retrieved", providers));
    }
}
