package com.smartshop.modules.returns.dto;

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
public class ConfirmRefundRequest {

    private Boolean includeShippingFee;

    @Size(max = 120, message = "Refund reference must not exceed 120 characters")
    private String refundReference;

    @Size(max = 1000, message = "Note must not exceed 1000 characters")
    private String note;
}
