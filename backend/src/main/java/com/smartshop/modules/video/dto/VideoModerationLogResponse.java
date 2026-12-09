package com.smartshop.modules.video.dto;

import com.smartshop.modules.video.entity.VideoModerationAction;
import com.smartshop.modules.video.entity.VideoModerationLog;
import com.smartshop.modules.video.entity.VideoModerationTargetType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
@Builder
public class VideoModerationLogResponse {

    private final Long id;
    private final VideoModerationTargetType targetType;
    private final Long targetId;
    private final Long targetAuthorUserId;
    private final String targetAuthorName;
    private final Long actorUserId;
    private final String actorName;
    private final VideoModerationAction action;
    private final String beforeState;
    private final String afterState;
    private final String reason;
    private final LocalDateTime createdAt;

    public static VideoModerationLogResponse from(
        VideoModerationLog log,
        String actorName,
        String targetAuthorName
    ) {
        return VideoModerationLogResponse.builder()
            .id(log.getId())
            .targetType(log.getTargetType())
            .targetId(log.getTargetId())
            .targetAuthorUserId(log.getTargetAuthorUser().getId())
            .targetAuthorName(targetAuthorName)
            .actorUserId(log.getActorUser().getId())
            .actorName(actorName)
            .action(log.getAction())
            .beforeState(log.getBeforeState())
            .afterState(log.getAfterState())
            .reason(log.getReason())
            .createdAt(log.getCreatedAt())
            .build();
    }
}
