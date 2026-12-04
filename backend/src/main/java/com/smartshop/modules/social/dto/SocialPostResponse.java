package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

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
    private final int reactionCount;
    private final int commentCount;
    private final int shareCount;
    private final LocalDateTime editedAt;
    private final LocalDateTime createdAt;

    public static SocialPostResponse from(SocialPost post) {
        return from(post, List.of());
    }

    public static SocialPostResponse from(SocialPost post, List<SocialPostMediaItem> media) {
        return SocialPostResponse.builder()
            .id(post.getId())
            .content(post.getContent())
            .status(post.getStatus())
            .author(SocialAuthorSummary.from(post.getAuthorUser()))
            .media(media != null ? media : List.of())
            .reactionCount(post.getReactionCount())
            .commentCount(post.getCommentCount())
            .shareCount(post.getShareCount())
            .editedAt(post.getEditedAt())
            .createdAt(post.getCreatedAt())
            .build();
    }
}
