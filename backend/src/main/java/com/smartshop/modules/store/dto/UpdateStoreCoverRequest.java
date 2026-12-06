package com.smartshop.modules.store.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateStoreCoverRequest {

    @NotNull(message = "Media ID is required")
    @Positive(message = "Media ID must be positive")
    private Long mediaId;
}
