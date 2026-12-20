package com.smartshop.modules.catalog.dto;

import com.smartshop.modules.catalog.entity.ProductStatus;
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
public class UpdateProductStatusRequest {

    @NotNull(message = "Product status is required")
    private ProductStatus status;

    @Size(max = 1000, message = "Reason must not exceed 1000 characters")
    private String reason;
}
