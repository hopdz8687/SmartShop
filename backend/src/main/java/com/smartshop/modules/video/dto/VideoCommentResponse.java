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
public class VideoCommentResponse {

    private Long id;
    private Long videoId;
    private VideoPublisherSummary author;
    private String content;
    private LocalDateTime createdAt;
}
