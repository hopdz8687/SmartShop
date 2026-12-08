package com.smartshop.modules.media.dto;

import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;

import java.time.LocalDateTime;

public record AdminMediaItemResponse(
    Long id,
    Long ownerUserId,
    String ownerEmail,
    MediaVisibility visibility,
    MediaPurpose purpose,
    MediaType mediaType,
    String originalFilename,
    String mimeType,
    Long sizeBytes,
    Boolean snapshotProtected,
    MediaStatus status,
    LocalDateTime expiresAt,
    LocalDateTime deletedAt,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {
}
