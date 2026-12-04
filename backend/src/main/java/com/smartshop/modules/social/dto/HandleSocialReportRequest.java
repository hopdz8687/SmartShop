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
public class HandleSocialReportRequest {

    @NotNull(message = "action is required")
    private SocialReportHandleAction action;

    private String note;
}
