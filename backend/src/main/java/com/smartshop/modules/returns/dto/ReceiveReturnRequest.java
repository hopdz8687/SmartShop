package com.smartshop.modules.returns.dto;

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
public class ReceiveReturnRequest {

    @NotNull(message = "Restock flag is required")
    private Boolean restock;

    @Size(max = 1000, message = "Note must not exceed 1000 characters")
    private String note;
}
