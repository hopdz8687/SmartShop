package com.smartshop.modules.video.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VideoResponse {

    private Long id;
    private String caption;
    private LocalDateTime createdAt;
    private VideoPublisherSummary publisher;
    private VideoMediaSummary media;
    private VideoProductSummary product;
    private long likeCount;
    private long commentCount;
    private boolean likedByMe;
}
