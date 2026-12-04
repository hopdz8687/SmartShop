package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialReactionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.Map;

@Getter
@AllArgsConstructor
@Builder
public class SocialReactionSummaryResponse {

    private final Long postId;
    private final SocialReactionType myReaction;
    private final int reactionCount;
    private final Map<SocialReactionType, Long> reactionBreakdown;
}
