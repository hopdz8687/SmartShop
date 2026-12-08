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
    private final boolean pinned;
    private final int priorityLevel;
    private final LocalDateTime priorityUntil;
    private final boolean priorityActive;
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
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        boolean isActive = post.getStatus() == SocialPostStatus.PUBLISHED
            && post.getDeletedAt() == null
            && (post.isPinned() || post.getPriorityLevel() > 0)
            && (post.getPriorityUntil() == null || post.getPriorityUntil().isAfter(now));

        return AdminSocialPostSummaryResponse.builder()
            .id(post.getId())
            .contentPreview(truncatePreview(post.getContent()))
            .status(post.getStatus())
            .author(SocialAuthorSummary.from(post.getAuthorUser()))
            .reactionCount(post.getReactionCount())
            .commentCount(post.getCommentCount())
            .shareCount(post.getShareCount())
            .pinned(post.isPinned())
            .priorityLevel(post.getPriorityLevel())
            .priorityUntil(post.getPriorityUntil())
            .priorityActive(isActive)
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
