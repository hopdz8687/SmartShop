package com.smartshop.modules.shipment.dto;

import com.smartshop.modules.shipment.entity.Shipment;
import com.smartshop.modules.shipment.entity.ShipmentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShipmentSummaryResponse {

    private ShipmentStatus shipmentStatus;
    private String providerName;
    private String trackingCode;
    private LocalDateTime shippedAt;
    private LocalDateTime deliveredAt;

    public static ShipmentSummaryResponse from(Shipment shipment) {
        if (shipment == null) {
            return null;
        }
        return ShipmentSummaryResponse.builder()
            .shipmentStatus(shipment.getShipmentStatus())
            .providerName(shipment.getProvider() != null ? shipment.getProvider().getName() : null)
            .trackingCode(shipment.getTrackingCode())
            .shippedAt(shipment.getShippedAt())
            .deliveredAt(shipment.getDeliveredAt())
            .build();
    }
}
