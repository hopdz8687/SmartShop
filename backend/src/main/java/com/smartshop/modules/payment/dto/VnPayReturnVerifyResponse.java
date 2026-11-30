package com.smartshop.modules.payment.dto;

import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record VnPayReturnVerifyResponse(
    Long transactionId,
    Long orderId,
    String orderCode,
    String txnRef,
    BigDecimal amount,
    PaymentTransactionStatus transactionStatus,
    OrderStatus orderStatus,
    boolean paymentConfirmed,
    boolean pendingConfirmation,
    String gatewayResponseCode,
    LocalDateTime paidAt,
    LocalDateTime expiresAt,
    String message
) {
}
