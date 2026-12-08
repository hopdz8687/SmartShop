package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@AllArgsConstructor
@Builder
public class AdminSocialCommentNodeResponse {

    private final Long id;
    private final Long postId;
    private final Long rootCommentId;
    private final Long parentCommentId;
    private final int depth;
    private final String content;
    private final SocialCommentStatus status;
    private final Long hiddenByLogId;
    private final SocialAuthorSummary author;
    @Builder.Default
    private final List<SocialPostMediaItem> media = List.of();
    private final long pendingReportCount;
    private final LocalDateTime editedAt;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
    private final LocalDateTime deletedAt;
    @Builder.Default
    private final List<AdminSocialCommentNodeResponse> replies = List.of();

    public static AdminSocialCommentNodeResponse from(
        SocialComment comment,
        SocialAuthorSummary author,
        List<SocialPostMediaItem> media,
        long pendingReportCount,
        List<AdminSocialCommentNodeResponse> replies
    ) {
        return AdminSocialCommentNodeResponse.builder()
            .id(comment.getId())
            .postId(comment.getPost().getId())
            .rootCommentId(comment.getRootCommentId())
            .parentCommentId(comment.getParentCommentId())
            .depth(comment.getDepth())
            .content(comment.getContent())
            .status(comment.getStatus())
            .hiddenByLogId(comment.getHiddenByLogId())
            .author(author)
            .media(media != null ? media : List.of())
            .pendingReportCount(Math.max(0L, pendingReportCount))
            .editedAt(comment.getEditedAt())
            .createdAt(comment.getCreatedAt())
            .updatedAt(comment.getUpdatedAt())
            .deletedAt(comment.getDeletedAt())
            .replies(replies != null ? replies : List.of())
            .build();
    }
}
