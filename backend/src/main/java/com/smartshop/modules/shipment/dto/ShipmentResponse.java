package com.smartshop.modules.shipment.dto;

import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.shipment.entity.Shipment;
import com.smartshop.modules.shipment.entity.ShipmentStatus;
import com.smartshop.modules.shipment.entity.ShippingProvider;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShipmentResponse {

    private Long id;
    private Long sellerOrderId;
    private String sellerOrderCode;
    private SellerOrderStatus sellerOrderStatus;
    private Long providerId;
    private String providerName;
    private String providerCode;
    private String trackingCode;
    private ShipmentStatus shipmentStatus;
    private LocalDateTime shippedAt;
    private LocalDateTime deliveredAt;
    private String note;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static ShipmentResponse from(Shipment shipment) {
        SellerOrder so = shipment.getSellerOrder();
        ShippingProvider provider = shipment.getProvider();
        return ShipmentResponse.builder()
            .id(shipment.getId())
            .sellerOrderId(so.getId())
            .sellerOrderCode(so.getSellerOrderCode())
            .sellerOrderStatus(so.getStatus())
            .providerId(provider != null ? provider.getId() : null)
            .providerName(provider != null ? provider.getName() : null)
            .providerCode(provider != null ? provider.getCode() : null)
            .trackingCode(shipment.getTrackingCode())
            .shipmentStatus(shipment.getShipmentStatus())
            .shippedAt(shipment.getShippedAt())
            .deliveredAt(shipment.getDeliveredAt())
            .note(shipment.getNote())
            .createdAt(shipment.getCreatedAt())
            .updatedAt(shipment.getUpdatedAt())
            .build();
    }
}
