package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialComment;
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
public class SocialCommentNodeResponse {

    private final Long id;
    private final Long postId;
    private final Long rootCommentId;
    private final Long parentCommentId;
    private final int depth;
    private final String content;
    private final SocialAuthorSummary author;
    private final long directReplyCount;
    private final boolean hasMoreReplies;
    private final SocialReactionType myReaction;
    private final long reactionCount;
    @Builder.Default
    private final Map<SocialReactionType, Long> reactionBreakdown = Map.of();
    @Builder.Default
    private final List<SocialPostMediaItem> media = List.of();
    private final LocalDateTime editedAt;
    private final LocalDateTime createdAt;
    @Builder.Default
    private final List<SocialCommentNodeResponse> replies = List.of();

    public static SocialCommentNodeResponse from(
        SocialComment comment,
        SocialAuthorSummary author,
        long directReplyCount,
        List<SocialCommentNodeResponse> replies
    ) {
        return from(comment, author, directReplyCount, replies, null, 0L, Map.of(), List.of());
    }

    public static SocialCommentNodeResponse from(
        SocialComment comment,
        SocialAuthorSummary author,
        long directReplyCount,
        List<SocialCommentNodeResponse> replies,
        SocialReactionType myReaction,
        long reactionCount,
        Map<SocialReactionType, Long> reactionBreakdown,
        List<SocialPostMediaItem> media
    ) {
        List<SocialCommentNodeResponse> safeReplies = replies != null ? replies : List.of();
        Map<SocialReactionType, Long> safeBreakdown = reactionBreakdown != null ? reactionBreakdown : Map.of();
        List<SocialPostMediaItem> safeMedia = media != null ? media : List.of();
        return SocialCommentNodeResponse.builder()
            .id(comment.getId())
            .postId(comment.getPost().getId())
            .rootCommentId(comment.getRootCommentId())
            .parentCommentId(comment.getParentCommentId())
            .depth(comment.getDepth())
            .content(comment.getContent())
            .author(author)
            .directReplyCount(directReplyCount)
            .hasMoreReplies(directReplyCount > safeReplies.size())
            .myReaction(myReaction)
            .reactionCount(Math.max(0L, reactionCount))
            .reactionBreakdown(safeBreakdown)
            .media(safeMedia)
            .editedAt(comment.getEditedAt())
            .createdAt(comment.getCreatedAt())
            .replies(safeReplies)
            .build();
    }
}
