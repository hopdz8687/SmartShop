package com.smartshop.modules.payment.dto;

import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.payment.entity.PaymentProvider;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AdminReconciliationSummaryResponse(
    Long id,
    String txnRef,
    PaymentProvider provider,
    BigDecimal amount,
    PaymentTransactionStatus status,
    ReconciliationOutcome reconciliationOutcome,
    Long orderId,
    String orderCode,
    OrderStatus orderStatus,
    Long customerId,
    String customerEmail,
    String gatewayTransactionNo,
    String gatewayResponseCode,
    String bankCode,
    String payDate,
    LocalDateTime expiresAt,
    LocalDateTime reconciledAt,
    LocalDateTime createdAt
) {
}
