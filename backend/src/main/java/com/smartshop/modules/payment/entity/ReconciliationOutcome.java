package com.smartshop.modules.payment.entity;

public enum ReconciliationOutcome {
    NONE,
    REFUNDED_TO_CUSTOMER,
    SETTLED_MANUALLY,
    DUPLICATE_OR_INVALID
}
