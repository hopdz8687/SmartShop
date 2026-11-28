package com.smartshop.modules.shipment.dto;

import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.shipment.entity.Shipment;
import com.smartshop.modules.shipment.entity.ShipmentStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class AdminPendingShipmentResponse {

    private Long id;
    private Long sellerOrderId;
    private String sellerOrderCode;
    private Long storeId;
    private String storeName;
    private String recipientName;
    private String recipientPhone;
    private String shippingAddress;
    private String shippingWard;
    private String shippingDistrict;
    private String shippingProvince;
    private Long providerId;
    private String providerName;
    private String trackingCode;
    private ShipmentStatus shipmentStatus;
    private String sellerOrderStatus;
    private LocalDateTime shippedAt;
    private String note;

    public static AdminPendingShipmentResponse from(Shipment shipment) {
        SellerOrder sellerOrder = shipment.getSellerOrder();
        Order order = sellerOrder.getOrder();
        return AdminPendingShipmentResponse.builder()
            .id(shipment.getId())
            .sellerOrderId(sellerOrder.getId())
            .sellerOrderCode(sellerOrder.getSellerOrderCode())
            .storeId(sellerOrder.getStore().getId())
            .storeName(sellerOrder.getStore().getStoreName())
            .recipientName(order.getRecipientName())
            .recipientPhone(order.getRecipientPhone())
            .shippingAddress(order.getShippingAddress())
            .shippingWard(order.getShippingWard())
            .shippingDistrict(order.getShippingDistrict())
            .shippingProvince(order.getShippingProvince())
            .providerId(shipment.getProvider() != null ? shipment.getProvider().getId() : null)
            .providerName(shipment.getProvider() != null ? shipment.getProvider().getName() : null)
            .trackingCode(shipment.getTrackingCode())
            .shipmentStatus(shipment.getShipmentStatus())
            .sellerOrderStatus(sellerOrder.getStatus().name())
            .shippedAt(shipment.getShippedAt())
            .note(shipment.getNote())
            .build();
    }
}
