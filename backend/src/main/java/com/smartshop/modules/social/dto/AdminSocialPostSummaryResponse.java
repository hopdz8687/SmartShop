package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
@Builder
public class AdminSocialPostSummaryResponse {

    private static final int CONTENT_PREVIEW_MAX_LENGTH = 200;

    private final Long id;
    private final String contentPreview;
    private final SocialPostStatus status;
    private final SocialAuthorSummary author;
    private final int reactionCount;
    private final int commentCount;
    private final int shareCount;
    private final long mediaCount;
    private final long pendingReportCount;
    private final LocalDateTime editedAt;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
    private final LocalDateTime deletedAt;

    public static AdminSocialPostSummaryResponse from(
        SocialPost post,
        long mediaCount,
        long pendingReportCount
    ) {
        return AdminSocialPostSummaryResponse.builder()
            .id(post.getId())
            .contentPreview(truncatePreview(post.getContent()))
            .status(post.getStatus())
            .author(SocialAuthorSummary.from(post.getAuthorUser()))
            .reactionCount(post.getReactionCount())
            .commentCount(post.getCommentCount())
            .shareCount(post.getShareCount())
            .mediaCount(Math.max(0L, mediaCount))
            .pendingReportCount(Math.max(0L, pendingReportCount))
            .editedAt(post.getEditedAt())
            .createdAt(post.getCreatedAt())
            .updatedAt(post.getUpdatedAt())
            .deletedAt(post.getDeletedAt())
            .build();
    }

    private static String truncatePreview(String content) {
        if (content == null) {
            return null;
        }
        if (content.length() <= CONTENT_PREVIEW_MAX_LENGTH) {
            return content;
        }
        return content.substring(0, CONTENT_PREVIEW_MAX_LENGTH);
    }
}
