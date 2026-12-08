package com.smartshop.modules.media.dto;

import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;

public record AdminMediaOutboxRetryResponse(
    Long outboxId,
    Long mediaId,
    MediaDeleteOutboxStatus previousStatus,
    MediaDeleteOutboxStatus newStatus,
    Integer retryCount,
    String resolutionNote
) {
}
