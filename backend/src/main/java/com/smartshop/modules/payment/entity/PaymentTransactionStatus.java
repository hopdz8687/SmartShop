package com.smartshop.modules.payment.entity;

public enum PaymentTransactionStatus {
    PENDING,
    SUCCEEDED,
    FAILED,
    EXPIRED,
    CANCELLED,
    RECONCILIATION_REQUIRED,
    RECONCILED
}
