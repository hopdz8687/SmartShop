package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialComment;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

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
        List<SocialCommentNodeResponse> safeReplies = replies != null ? replies : List.of();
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
            .editedAt(comment.getEditedAt())
            .createdAt(comment.getCreatedAt())
            .replies(safeReplies)
            .build();
    }
}
