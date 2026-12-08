package com.smartshop.modules.order.dto;

import com.smartshop.modules.order.entity.ShippingMethod;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CheckoutPreviewResponse {

    private BigDecimal subtotal;
    private BigDecimal shippingFee;
    private BigDecimal shippingDiscountAmount;
    private BigDecimal discountAmount;
    private BigDecimal totalAmount;
    private ShippingMethod shippingMethod;
    private Integer totalItems;
    private Integer storeCount;
    private AppliedVoucherResponse appliedPlatformVoucher;
    private AppliedVoucherResponse appliedShippingVoucher;
    private List<CheckoutPreviewStoreResponse> stores;
}
