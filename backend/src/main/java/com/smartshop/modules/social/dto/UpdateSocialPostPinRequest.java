package com.smartshop.modules.social.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class UpdateSocialPostPinRequest {

    @NotNull(message = "pinned is required")
    private Boolean pinned;

    private LocalDateTime priorityUntil;

    private Boolean clearPriorityUntil;

    private String reason;
}
