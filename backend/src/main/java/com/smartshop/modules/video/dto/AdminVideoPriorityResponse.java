package com.smartshop.modules.video.dto;

import com.smartshop.modules.video.entity.Video;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Getter
@AllArgsConstructor
@Builder
public class AdminVideoPriorityResponse {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final Long videoId;
    private final boolean pinned;
    private final int priorityLevel;
    private final LocalDateTime priorityUntil;
    private final boolean priorityActive;
    private final LocalDateTime priorityUpdatedAt;
    private final Long priorityUpdatedById;
    private final String priorityUpdatedByName;

    public static AdminVideoPriorityResponse from(Video video) {
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        boolean active = (video.isPinned() || video.getPriorityLevel() > 0)
            && (video.getPriorityUntil() == null || video.getPriorityUntil().isAfter(now));

        return AdminVideoPriorityResponse.builder()
            .videoId(video.getId())
            .pinned(video.isPinned())
            .priorityLevel(video.getPriorityLevel())
            .priorityUntil(video.getPriorityUntil())
            .priorityActive(active)
            .priorityUpdatedAt(video.getPriorityUpdatedAt())
            .priorityUpdatedById(video.getPriorityUpdatedBy() != null ? video.getPriorityUpdatedBy().getId() : null)
            .priorityUpdatedByName(video.getPriorityUpdatedBy() != null ? video.getPriorityUpdatedBy().getFullName() : null)
            .build();
    }
}
