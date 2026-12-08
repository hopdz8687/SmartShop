package com.smartshop.modules.media.dto;

import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;

import java.util.Map;

/**
 * Aggregated DB metadata statistics for Admin Media Storage.
 * Note: {@code totalTrackedBytes} and {@code activeTrackedBytes} reflect DB metadata in {@code media_files},
 * not the raw physical size of the Cloudflare R2 bucket.
 */
public record AdminMediaStatsResponse(
    long totalFiles,
    long totalTrackedBytes,
    long activeTrackedBytes,
    long snapshotProtectedCount,
    Map<MediaStatus, Long> countsByStatus,
    Map<MediaStatus, Long> bytesByStatus,
    Map<MediaType, Long> countsByMediaType,
    Map<MediaType, Long> bytesByMediaType,
    Map<MediaPurpose, Long> countsByPurpose,
    Map<MediaDeleteOutboxStatus, Long> outboxCountsByStatus
) {
}
