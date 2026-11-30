package com.smartshop.modules.order.dto;

import com.smartshop.modules.voucher.entity.VoucherScopeType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppliedVoucherResponse {

    private String voucherCode;
    private String voucherName;
    private VoucherScopeType scopeType;
    private Long storeId;
    private BigDecimal discountAmount;
}
