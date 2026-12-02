package com.smartshop.modules.video.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VideoMediaSummary {

    private Long mediaId;
    private String url;
    private String mimeType;
    private Long sizeBytes;
}
