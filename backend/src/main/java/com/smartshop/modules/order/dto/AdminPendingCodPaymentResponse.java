package com.smartshop.modules.order.dto;

import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Builder
public class AdminPendingCodPaymentResponse {

    private Long id;
    private Long sellerOrderId;
    private String sellerOrderCode;
    private Long storeId;
    private String storeName;
    private String recipientName;
    private String recipientPhone;
    private PaymentMethod paymentMethod;
    private PaymentStatus paymentStatus;
    private BigDecimal amount;
    private LocalDateTime deliveredAt;
    private LocalDateTime createdAt;

    public static AdminPendingCodPaymentResponse from(Payment payment, LocalDateTime deliveredAt) {
        SellerOrder sellerOrder = payment.getSellerOrder();
        Order order = sellerOrder.getOrder();
        return AdminPendingCodPaymentResponse.builder()
            .id(payment.getId())
            .sellerOrderId(sellerOrder.getId())
            .sellerOrderCode(sellerOrder.getSellerOrderCode())
            .storeId(sellerOrder.getStore().getId())
            .storeName(sellerOrder.getStore().getStoreName())
            .recipientName(order.getRecipientName())
            .recipientPhone(order.getRecipientPhone())
            .paymentMethod(payment.getPaymentMethod())
            .paymentStatus(payment.getPaymentStatus())
            .amount(payment.getAmount())
            .deliveredAt(deliveredAt)
            .createdAt(payment.getCreatedAt())
            .build();
    }
}
