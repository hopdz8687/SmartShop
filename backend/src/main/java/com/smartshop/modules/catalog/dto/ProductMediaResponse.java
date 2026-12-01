package com.smartshop.modules.catalog.dto;

import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductMediaResponse {

    private Long mediaId;
    private String url;
    private String originalFilename;
    private String mimeType;
    private Long sizeBytes;
    private Integer displayOrder;
    private Boolean isPrimary;
    private LocalDateTime createdAt;

    public static ProductMediaResponse from(MediaLink link, String publicUrl, boolean isPrimary) {
        MediaFile media = link.getMedia();
        return ProductMediaResponse.builder()
            .mediaId(media.getId())
            .url(publicUrl)
            .originalFilename(media.getOriginalFilename())
            .mimeType(media.getMimeType())
            .sizeBytes(media.getSizeBytes())
            .displayOrder(link.getDisplayOrder())
            .isPrimary(isPrimary)
            .createdAt(link.getCreatedAt())
            .build();
    }
}
