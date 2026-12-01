package com.smartshop.modules.media.dto;

import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class MediaUploadResponse {

    private Long mediaId;
    private MediaVisibility visibility;
    private MediaPurpose purpose;
    private MediaType mediaType;
    private String mimeType;
    private String originalFilename;
    private Long sizeBytes;
    private String checksumSha256;
    private MediaStatus status;
    private String publicUrl;
    private LocalDateTime expiresAt;
}
