package com.smartshop.modules.video.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateVideoPriorityRequest {

    private Boolean pinned;

    @Min(value = 0, message = "priorityLevel must be between 0 and 1000")
    @Max(value = 1000, message = "priorityLevel must be between 0 and 1000")
    private Integer priorityLevel;

    private LocalDateTime priorityUntil;

    private Boolean clearPriorityUntil;

    private String reason;
}
