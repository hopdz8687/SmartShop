package com.smartshop.modules.returns.dto;

import jakarta.validation.constraints.NotBlank;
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
public class DisputeReturnRequest {

    @NotBlank(message = "Dispute reason is required")
    @Size(max = 1000, message = "Dispute reason must not exceed 1000 characters")
    private String reason;
}
