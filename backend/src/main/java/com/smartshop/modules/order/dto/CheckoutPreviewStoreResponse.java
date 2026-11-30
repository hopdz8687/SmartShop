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
public class CheckoutPreviewStoreResponse {

    private Long storeId;
    private String storeName;
    private BigDecimal subtotal;
    private BigDecimal shippingFee;
    private BigDecimal discountAmount;
    private BigDecimal totalAmount;
    private ShippingMethod shippingMethod;
    private List<CheckoutPreviewItemResponse> items;
}
