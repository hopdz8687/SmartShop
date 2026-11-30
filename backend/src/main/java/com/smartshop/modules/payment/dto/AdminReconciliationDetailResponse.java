package com.smartshop.modules.payment.dto;

import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.payment.entity.PaymentProvider;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record AdminReconciliationDetailResponse(
    Long id,
    String txnRef,
    PaymentProvider provider,
    BigDecimal amount,
    PaymentTransactionStatus status,
    Long orderId,
    String orderCode,
    OrderStatus orderStatus,
    Long customerId,
    String customerEmail,
    String customerFullName,
    String gatewayTransactionNo,
    String gatewayResponseCode,
    String bankCode,
    String payDate,
    LocalDateTime paidAt,
    LocalDateTime expiresAt,
    ReconciliationOutcome reconciliationOutcome,
    BigDecimal reconciledRefundAmount,
    String reconciliationReference,
    String reconciliationNote,
    LocalDateTime reconciledAt,
    Long reconciledByUserId,
    String reconciledByEmail,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    List<AdminReconciliationAllocationResponse> allocations
) {
}
