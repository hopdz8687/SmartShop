package com.smartshop.modules.order.dto;

import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.entity.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentResponse {

    private Long id;
    private Long sellerOrderId;
    private PaymentMethod paymentMethod;
    private BigDecimal amount;
    private PaymentStatus paymentStatus;
    private LocalDateTime paidAt;
    private String collectedBy;
    private String note;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static PaymentResponse from(Payment payment) {
        return PaymentResponse.builder()
            .id(payment.getId())
            .sellerOrderId(payment.getSellerOrder().getId())
            .paymentMethod(payment.getPaymentMethod())
            .amount(payment.getAmount())
            .paymentStatus(payment.getPaymentStatus())
            .paidAt(payment.getPaidAt())
            .collectedBy(payment.getCollectedBy())
            .note(payment.getNote())
            .createdAt(payment.getCreatedAt())
            .updatedAt(payment.getUpdatedAt())
            .build();
    }
}
