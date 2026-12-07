package com.smartshop.modules.order.dto;

import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.shipment.dto.ShipmentSummaryResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CustomerSellerOrderHistoryItemResponse {

    private Long id;
    private Long parentOrderId;
    private String parentOrderCode;
    private LocalDateTime parentOrderCreatedAt;
    private Long siblingCount;
    private Long storeId;
    private String storeName;
    private String sellerOrderCode;
    private BigDecimal subtotal;
    private BigDecimal shippingFee;
    private BigDecimal discountAmount;
    private BigDecimal totalAmount;
    private SellerOrderStatus status;
    private LocalDateTime createdAt;
    private List<OrderItemResponse> items;
    private PaymentResponse payment;
    private ShipmentSummaryResponse shipment;

    public static CustomerSellerOrderHistoryItemResponse of(
        SellerOrder sellerOrder,
        long siblingCount,
        List<OrderItemResponse> items,
        PaymentResponse payment,
        ShipmentSummaryResponse shipment
    ) {
        Order parentOrder = sellerOrder.getOrder();
        return CustomerSellerOrderHistoryItemResponse.builder()
            .id(sellerOrder.getId())
            .parentOrderId(parentOrder != null ? parentOrder.getId() : null)
            .parentOrderCode(parentOrder != null ? parentOrder.getOrderCode() : null)
            .parentOrderCreatedAt(parentOrder != null ? parentOrder.getCreatedAt() : null)
            .siblingCount(siblingCount)
            .storeId(sellerOrder.getStore() != null ? sellerOrder.getStore().getId() : null)
            .storeName(sellerOrder.getStore() != null ? sellerOrder.getStore().getStoreName() : null)
            .sellerOrderCode(sellerOrder.getSellerOrderCode())
            .subtotal(sellerOrder.getSubtotal())
            .shippingFee(sellerOrder.getShippingFee())
            .discountAmount(sellerOrder.getDiscountAmount())
            .totalAmount(sellerOrder.getTotalAmount())
            .status(sellerOrder.getStatus())
            .createdAt(sellerOrder.getCreatedAt())
            .items(items != null ? items : List.of())
            .payment(payment)
            .shipment(shipment)
            .build();
    }
}
