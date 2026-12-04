package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReactionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Getter
@AllArgsConstructor
@Builder
public class SocialPostResponse {

    private final Long id;
    private final String content;
    private final SocialPostStatus status;
    private final SocialAuthorSummary author;
    @Builder.Default
    private final List<SocialPostMediaItem> media = List.of();
    @Builder.Default
    private final List<SocialPostProductItem> products = List.of();
    private final int reactionCount;
    @Builder.Default
    private final Map<SocialReactionType, Long> reactionBreakdown = Map.of();
    private final SocialReactionType myReaction;
    private final int commentCount;
    private final int shareCount;
    private final LocalDateTime editedAt;
    private final LocalDateTime createdAt;

    public static SocialPostResponse from(SocialPost post) {
        return from(post, List.of(), List.of(), Map.of(), null);
    }

    public static SocialPostResponse from(SocialPost post, List<SocialPostMediaItem> media) {
        return from(post, media, List.of(), Map.of(), null);
    }

    public static SocialPostResponse from(
        SocialPost post,
        List<SocialPostMediaItem> media,
        Map<SocialReactionType, Long> reactionBreakdown,
        SocialReactionType myReaction
    ) {
        return from(post, media, List.of(), reactionBreakdown, myReaction);
    }

    public static SocialPostResponse from(
        SocialPost post,
        List<SocialPostMediaItem> media,
        List<SocialPostProductItem> products,
        Map<SocialReactionType, Long> reactionBreakdown,
        SocialReactionType myReaction
    ) {
        return SocialPostResponse.builder()
            .id(post.getId())
            .content(post.getContent())
            .status(post.getStatus())
            .author(SocialAuthorSummary.from(post.getAuthorUser()))
            .media(media != null ? media : List.of())
            .products(products != null ? products : List.of())
            .reactionCount(post.getReactionCount())
            .reactionBreakdown(reactionBreakdown != null ? reactionBreakdown : Map.of())
            .myReaction(myReaction)
            .commentCount(post.getCommentCount())
            .shareCount(post.getShareCount())
            .editedAt(post.getEditedAt())
            .createdAt(post.getCreatedAt())
            .build();
    }
}
