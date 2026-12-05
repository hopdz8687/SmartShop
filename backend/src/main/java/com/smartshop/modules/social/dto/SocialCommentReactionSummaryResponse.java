package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialReactionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.Map;

@Getter
@AllArgsConstructor
@Builder
public class SocialCommentReactionSummaryResponse {

    private final Long commentId;
    private final SocialReactionType myReaction;
    private final long reactionCount;
    private final Map<SocialReactionType, Long> reactionBreakdown;
}
