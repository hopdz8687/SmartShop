package com.smartshop.modules.voucher.dto;

import com.smartshop.modules.voucher.entity.Voucher;
import com.smartshop.modules.voucher.entity.VoucherDiscountType;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PublicVoucherResponse {

    private Long id;
    private String code;
    private String name;
    private String description;
    private VoucherScopeType scopeType;
    private Long storeId;
    private String storeName;
    private VoucherDiscountType discountType;
    private BigDecimal discountValue;
    private BigDecimal maxDiscountAmount;
    private BigDecimal minOrderAmount;
    private LocalDateTime startAt;
    private LocalDateTime endAt;

    public static PublicVoucherResponse from(Voucher voucher) {
        return PublicVoucherResponse.builder()
            .id(voucher.getId())
            .code(voucher.getCode())
            .name(voucher.getName())
            .description(voucher.getDescription())
            .scopeType(voucher.getScopeType())
            .storeId(voucher.getStore() != null ? voucher.getStore().getId() : null)
            .storeName(voucher.getStore() != null ? voucher.getStore().getStoreName() : null)
            .discountType(voucher.getDiscountType())
            .discountValue(voucher.getDiscountValue())
            .maxDiscountAmount(voucher.getMaxDiscountAmount())
            .minOrderAmount(voucher.getMinOrderAmount())
            .startAt(voucher.getStartAt())
            .endAt(voucher.getEndAt())
            .build();
    }
}
