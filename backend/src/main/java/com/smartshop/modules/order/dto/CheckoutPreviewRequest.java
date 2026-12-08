package com.smartshop.modules.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CheckoutPreviewRequest {

    @NotEmpty(message = "At least one cart item must be selected")
    private List<Long> cartItemIds;

    @Size(max = 100, message = "Shipping province must not exceed 100 characters")
    private String shippingProvince;

    @Size(max = 100, message = "Shipping district must not exceed 100 characters")
    private String shippingDistrict;

    @Size(max = 100, message = "Shipping ward must not exceed 100 characters")
    private String shippingWard;

    @Size(max = 500, message = "Shipping address must not exceed 500 characters")
    private String shippingAddress;

    @Size(max = 40, message = "Platform voucher code must not exceed 40 characters")
    private String platformVoucherCode;

    @Size(max = 40, message = "Shipping voucher code must not exceed 40 characters")
    private String shippingVoucherCode;

    @Valid
    private List<StoreVoucherSelection> storeVouchers;
}
