package com.smartshop.modules.video.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VideoCommentResponse {

    private Long id;
    private Long videoId;
    private Long parentCommentId;
    private int depth;
    private VideoPublisherSummary author;
    private String content;
    private long likeCount;
    private boolean likedByMe;
    private long replyCount;
    private boolean hasMoreReplies;
    private VideoCommentMediaSummary media;
    private List<VideoCommentResponse> replies;
    private LocalDateTime createdAt;
}
