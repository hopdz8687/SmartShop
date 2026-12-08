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
public class AdminSocialPostDetailResponse {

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
    private final int commentCount;
    private final int shareCount;
    private final boolean pinned;
    private final int priorityLevel;
    private final LocalDateTime priorityUntil;
    private final boolean priorityActive;
    private final long pendingReportCount;
    private final long totalReportCount;
    private final LocalDateTime editedAt;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
    private final LocalDateTime deletedAt;

    public static AdminSocialPostDetailResponse from(
        SocialPost post,
        List<SocialPostMediaItem> media,
        List<SocialPostProductItem> products,
        Map<SocialReactionType, Long> reactionBreakdown,
        long pendingReportCount,
        long totalReportCount
    ) {
        LocalDateTime now = LocalDateTime.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
        boolean isActive = post.getStatus() == SocialPostStatus.PUBLISHED
            && post.getDeletedAt() == null
            && (post.isPinned() || post.getPriorityLevel() > 0)
            && (post.getPriorityUntil() == null || post.getPriorityUntil().isAfter(now));

        return AdminSocialPostDetailResponse.builder()
            .id(post.getId())
            .content(post.getContent())
            .status(post.getStatus())
            .author(SocialAuthorSummary.from(post.getAuthorUser()))
            .media(media != null ? media : List.of())
            .products(products != null ? products : List.of())
            .reactionCount(post.getReactionCount())
            .reactionBreakdown(reactionBreakdown != null ? reactionBreakdown : Map.of())
            .commentCount(post.getCommentCount())
            .shareCount(post.getShareCount())
            .pinned(post.isPinned())
            .priorityLevel(post.getPriorityLevel())
            .priorityUntil(post.getPriorityUntil())
            .priorityActive(isActive)
            .pendingReportCount(Math.max(0L, pendingReportCount))
            .totalReportCount(Math.max(0L, totalReportCount))
            .editedAt(post.getEditedAt())
            .createdAt(post.getCreatedAt())
            .updatedAt(post.getUpdatedAt())
            .deletedAt(post.getDeletedAt())
            .build();
    }
}
