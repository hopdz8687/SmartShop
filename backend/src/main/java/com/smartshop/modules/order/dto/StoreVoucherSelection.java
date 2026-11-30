package com.smartshop.modules.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StoreVoucherSelection {

    @NotNull(message = "Store ID is required")
    private Long storeId;

    @NotBlank(message = "Voucher code is required")
    @Size(max = 40, message = "Voucher code must not exceed 40 characters")
    private String voucherCode;
}
