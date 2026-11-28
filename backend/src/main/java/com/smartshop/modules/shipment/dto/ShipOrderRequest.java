package com.smartshop.modules.shipment.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShipOrderRequest {

    private Long providerId;

    @Size(max = 100, message = "Tracking code must not exceed 100 characters")
    private String trackingCode;

    @Size(max = 1000, message = "Note must not exceed 1000 characters")
    private String note;
}
