package com.smartshop.modules.payment.dto;

import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrderStatus;

import java.math.BigDecimal;

public record AdminReconciliationAllocationResponse(
    Long itemId,
    Long sellerOrderId,
    String sellerOrderCode,
    SellerOrderStatus sellerOrderStatus,
    Long storeId,
    String storeName,
    Long paymentId,
    PaymentMethod paymentMethod,
    PaymentStatus paymentStatus,
    BigDecimal paymentAmount,
    BigDecimal allocatedAmount
) {
}
