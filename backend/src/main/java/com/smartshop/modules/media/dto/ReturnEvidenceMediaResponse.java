package com.smartshop.modules.media.dto;

import com.smartshop.modules.media.entity.MediaType;

import java.time.LocalDateTime;

public record ReturnEvidenceMediaResponse(
    Long mediaId,
    MediaType mediaType,
    String originalFilename,
    String mimeType,
    Long sizeBytes,
    Integer displayOrder,
    LocalDateTime createdAt
) {
}
