package com.smartshop.modules.voucher.dto;

import com.smartshop.modules.voucher.entity.Voucher;
import com.smartshop.modules.voucher.entity.VoucherDiscountType;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import com.smartshop.modules.voucher.entity.VoucherStatus;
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
public class VoucherManageResponse {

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
    private Integer usageLimit;
    private Integer usedCount;
    private Integer usageLimitPerUser;
    private LocalDateTime startAt;
    private LocalDateTime endAt;
    private VoucherStatus status;
    private boolean expired;
    private Long createdByUserId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static VoucherManageResponse from(Voucher voucher, LocalDateTime now) {
        return VoucherManageResponse.builder()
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
            .usageLimit(voucher.getUsageLimit())
            .usedCount(voucher.getUsedCount())
            .usageLimitPerUser(voucher.getUsageLimitPerUser())
            .startAt(voucher.getStartAt())
            .endAt(voucher.getEndAt())
            .status(voucher.getStatus())
            .expired(voucher.getEndAt() != null && voucher.getEndAt().isBefore(now))
            .createdByUserId(voucher.getCreatedByUser() != null ? voucher.getCreatedByUser().getId() : null)
            .createdAt(voucher.getCreatedAt())
            .updatedAt(voucher.getUpdatedAt())
            .build();
    }
}
