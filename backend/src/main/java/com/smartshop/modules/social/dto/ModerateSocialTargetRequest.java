package com.smartshop.modules.social.dto;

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
public class ModerateSocialTargetRequest {

    @NotNull(message = "action is required")
    private SocialDirectModerationAction action;

    private String reason;
}
