package com.smartshop.modules.media.dto;

import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;

import java.time.LocalDateTime;
import java.util.List;

public record AdminMediaDetailResponse(
    Long id,
    MediaPurpose purpose,
    MediaType mediaType,
    MediaVisibility visibility,
    String storageKey,
    String originalFilename,
    String mimeType,
    Long sizeBytes,
    String checksumSha256,
    MediaStatus status,
    Boolean snapshotProtected,
    LocalDateTime createdAt,
    LocalDateTime updatedAt,
    LocalDateTime expiresAt,
    LocalDateTime deletedAt,
    AdminMediaOwnerSummary owner,
    List<AdminMediaLinkSummary> links,
    AdminMediaOutboxSummary outbox
) {

    public record AdminMediaOwnerSummary(
        Long userId,
        String email,
        String fullName
    ) {
    }

    public record AdminMediaLinkSummary(
        Long id,
        MediaEntityType entityType,
        Long entityId,
        Integer displayOrder,
        LocalDateTime createdAt
    ) {
    }

    public record AdminMediaOutboxSummary(
        Long id,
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
}
