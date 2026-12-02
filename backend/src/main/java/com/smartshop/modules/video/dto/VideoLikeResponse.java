package com.smartshop.modules.video.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VideoLikeResponse {

    private Long videoId;
    private boolean likedByMe;
    private long likeCount;
}
