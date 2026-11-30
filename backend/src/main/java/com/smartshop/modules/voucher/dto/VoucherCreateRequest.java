package com.smartshop.modules.voucher.dto;

import com.smartshop.modules.voucher.entity.VoucherDiscountType;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import com.smartshop.modules.voucher.entity.VoucherStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoucherCreateRequest {

    @NotBlank(message = "Voucher code is required")
    @Size(max = 40, message = "Voucher code must not exceed 40 characters")
    @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Voucher code may only contain letters, numbers, '-' and '_'")
    private String code;

    @NotBlank(message = "Voucher name is required")
    @Size(max = 150, message = "Voucher name must not exceed 150 characters")
    private String name;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    @NotNull(message = "Scope type is required")
    private VoucherScopeType scopeType;

    @NotNull(message = "Discount type is required")
    private VoucherDiscountType discountType;

    @NotNull(message = "Discount value is required")
    @DecimalMin(value = "0.01", message = "Discount value must be greater than 0")
    private BigDecimal discountValue;

    @DecimalMin(value = "0.01", message = "Max discount amount must be greater than 0")
    private BigDecimal maxDiscountAmount;

    @DecimalMin(value = "0.00", message = "Minimum order amount must not be negative")
    private BigDecimal minOrderAmount;

    @Min(value = 1, message = "Usage limit must be at least 1")
    private Integer usageLimit;

    @Min(value = 1, message = "Usage limit per user must be at least 1")
    private Integer usageLimitPerUser;

    @NotNull(message = "Start date is required")
    private LocalDateTime startAt;

    @NotNull(message = "End date is required")
    private LocalDateTime endAt;

    private VoucherStatus status;
}
