package com.smartshop.modules.returns.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShipReturnRequest {

    @NotNull(message = "Return shipping provider ID is required")
    private Long returnProviderId;

    @NotBlank(message = "Return tracking code is required")
    @Size(max = 100, message = "Return tracking code must not exceed 100 characters")
    private String returnTrackingCode;

    private LocalDateTime returnShippedAt;

    @Size(max = 1000, message = "Note must not exceed 1000 characters")
    private String note;
}
