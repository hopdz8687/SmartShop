package com.smartshop.modules.social.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@AllArgsConstructor
@Builder
public class SocialReportTargetPreview {

    private final Long authorUserId;
    private final String authorName;
    private final String contentPreview;
    private final String targetStatus;
    private final boolean deleted;
}
