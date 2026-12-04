package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialReportReasonCode;
import com.smartshop.modules.social.entity.SocialTargetType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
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
public class CreateSocialReportRequest {

    @NotNull(message = "targetType is required")
    private SocialTargetType targetType;

    @NotNull(message = "targetId is required")
    @Positive(message = "targetId must be positive")
    private Long targetId;

    @NotNull(message = "reasonCode is required")
    private SocialReportReasonCode reasonCode;

    private String reasonDetail;
}
