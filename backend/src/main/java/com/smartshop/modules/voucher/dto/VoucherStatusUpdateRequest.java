package com.smartshop.modules.voucher.dto;

import com.smartshop.modules.voucher.entity.VoucherStatus;
import jakarta.validation.constraints.NotNull;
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
public class VoucherStatusUpdateRequest {

    @NotNull(message = "Voucher status is required")
    private VoucherStatus status;
}
