package com.smartshop.modules.video.dto;

import com.smartshop.modules.media.entity.MediaType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VideoCommentMediaSummary {

    private Long mediaId;
    private MediaType mediaType;
    private String mimeType;
    private String url;
    private Long sizeBytes;
}
