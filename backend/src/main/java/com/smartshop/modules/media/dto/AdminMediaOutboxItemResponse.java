package com.smartshop.modules.media.dto;

import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaVisibility;

import java.time.LocalDateTime;

public record AdminMediaOutboxItemResponse(
    Long id,
    Long mediaId,
    String originalFilename,
    MediaPurpose purpose,
    MediaVisibility visibility,
    String storageKey,
    MediaDeleteOutboxStatus status,
    Integer retryCount,
    LocalDateTime nextRetryAt,
    LocalDateTime lockedUntil,
    String lockedBy,
    String lastError,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {
}
