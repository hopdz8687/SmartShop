package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialModerationAction;
import com.smartshop.modules.social.entity.SocialModerationLog;
import com.smartshop.modules.social.entity.SocialTargetType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
@Builder
public class SocialModerationLogResponse {

    private final Long id;
    private final SocialTargetType targetType;
    private final Long targetId;
    private final Long targetAuthorUserId;
    private final String targetAuthorName;
    private final Long reportId;
    private final Long actorUserId;
    private final String actorName;
    private final SocialModerationAction action;
    private final String statusBefore;
    private final String statusAfter;
    private final String reason;
    private final LocalDateTime createdAt;

    public static SocialModerationLogResponse from(SocialModerationLog log) {
        return from(log, null, null);
    }

    public static SocialModerationLogResponse from(
        SocialModerationLog log,
        String actorName,
        String targetAuthorName
    ) {
        return SocialModerationLogResponse.builder()
            .id(log.getId())
            .targetType(log.getTargetType())
            .targetId(log.getTargetId())
            .targetAuthorUserId(log.getTargetAuthorUser().getId())
            .targetAuthorName(targetAuthorName)
            .reportId(log.getReport() != null ? log.getReport().getId() : null)
            .actorUserId(log.getActorUser().getId())
            .actorName(actorName)
            .action(log.getAction())
            .statusBefore(log.getStatusBefore())
            .statusAfter(log.getStatusAfter())
            .reason(log.getReason())
            .createdAt(log.getCreatedAt())
            .build();
    }
}
