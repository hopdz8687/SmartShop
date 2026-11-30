package com.smartshop.modules.order.service;

import com.smartshop.modules.order.entity.ShippingMethod;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class ShippingFeeService {

    private final BigDecimal standardShippingFee;

    public ShippingFeeService(
        @Value("${app.shipping.standard-fee:25000.00}") BigDecimal standardShippingFee
    ) {
        if (standardShippingFee == null || standardShippingFee.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("app.shipping.standard-fee must be non-negative");
        }
        this.standardShippingFee = standardShippingFee.setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Calculates shipping fee for a single Seller Order.
     * MVP uses a fixed standard fee per Seller Order, configurable via app.shipping.standard-fee.
     */
    public BigDecimal calculateSellerOrderShippingFee(
        Long storeId,
        BigDecimal storeSubtotal,
        String shippingProvince,
        ShippingMethod shippingMethod
    ) {
        ShippingMethod effectiveMethod = shippingMethod != null ? shippingMethod : ShippingMethod.STANDARD;
        if (effectiveMethod == ShippingMethod.STANDARD) {
            return standardShippingFee;
        }
        return standardShippingFee;
    }

    public ShippingMethod resolveShippingMethod(ShippingMethod requestedMethod) {
        return requestedMethod != null ? requestedMethod : ShippingMethod.STANDARD;
    }
}
