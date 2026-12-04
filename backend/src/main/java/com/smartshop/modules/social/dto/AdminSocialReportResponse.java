package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialReport;
import com.smartshop.modules.social.entity.SocialReportReasonCode;
import com.smartshop.modules.social.entity.SocialReportStatus;
import com.smartshop.modules.social.entity.SocialTargetType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
@Builder
public class AdminSocialReportResponse {

    private final Long id;
    private final SocialTargetType targetType;
    private final Long targetId;
    private final Long reporterUserId;
    private final String reporterName;
    private final SocialReportReasonCode reasonCode;
    private final String reasonDetail;
    private final SocialReportStatus status;
    private final Long handledByUserId;
    private final String resolutionNote;
    private final LocalDateTime handledAt;
    private final LocalDateTime createdAt;
    private final SocialReportTargetPreview targetPreview;

    public static AdminSocialReportResponse from(SocialReport report, SocialReportTargetPreview targetPreview) {
        return AdminSocialReportResponse.builder()
            .id(report.getId())
            .targetType(report.getTargetType())
            .targetId(report.getTargetId())
            .reporterUserId(report.getReporterUser().getId())
            .reporterName(report.getReporterUser().getFullName())
            .reasonCode(report.getReasonCode())
            .reasonDetail(report.getReasonDetail())
            .status(report.getStatus())
            .handledByUserId(report.getHandledByUser() != null ? report.getHandledByUser().getId() : null)
            .resolutionNote(report.getResolutionNote())
            .handledAt(report.getHandledAt())
            .createdAt(report.getCreatedAt())
            .targetPreview(targetPreview)
            .build();
    }
}
