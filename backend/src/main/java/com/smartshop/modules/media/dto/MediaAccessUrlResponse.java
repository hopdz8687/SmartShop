package com.smartshop.modules.media.dto;

import java.time.LocalDateTime;

public record MediaAccessUrlResponse(
    String signedUrl,
    LocalDateTime expiresAt
) {
}
