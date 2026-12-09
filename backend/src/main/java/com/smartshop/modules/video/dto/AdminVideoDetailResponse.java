package com.smartshop.modules.video.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
@Builder
public class AdminVideoDetailResponse {

    private final Long id;
    private final String caption;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
    private final VideoPublisherSummary publisher;
    private final VideoMediaSummary media;
    private final VideoProductSummary product;
    private final long likeCount;
    private final long commentCount;
    private final boolean pinned;
    private final int priorityLevel;
    private final LocalDateTime priorityUntil;
    private final boolean priorityActive;
    private final LocalDateTime priorityUpdatedAt;
    private final Long priorityUpdatedById;
    private final String priorityUpdatedByName;
}
