package com.smartshop.modules.catalog.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProductPriorityRequest {

    private Boolean pinned;

    @Min(value = 0, message = "priorityLevel must be between 0 and 1000")
    @Max(value = 1000, message = "priorityLevel must be between 0 and 1000")
    private Integer priorityLevel;

    private LocalDateTime priorityUntil;

    private Boolean clearPriorityUntil;

    @Size(max = 1000, message = "Reason must not exceed 1000 characters")
    private String reason;
}
