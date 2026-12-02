package com.smartshop.modules.review.dto;

import com.smartshop.modules.media.entity.MediaType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReviewMediaResponse {

    private Long mediaId;
    private MediaType mediaType;
    private String url;
    private String originalFilename;
    private String mimeType;
    private Long sizeBytes;
    private Integer displayOrder;
}
