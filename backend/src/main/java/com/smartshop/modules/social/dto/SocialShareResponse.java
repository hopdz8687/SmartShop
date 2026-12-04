package com.smartshop.modules.social.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class SocialShareResponse {

    private final Long postId;
    private final Integer shareCount;
    private final String sharePath;
}
