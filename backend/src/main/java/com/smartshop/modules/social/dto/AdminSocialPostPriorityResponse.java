package com.smartshop.modules.social.dto;

import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Getter
@AllArgsConstructor
@Builder
public class AdminSocialPostPriorityResponse {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final Long postId;
    private final SocialPostStatus status;
    private final boolean pinned;
    private final int priorityLevel;
    private final LocalDateTime priorityUntil;
    private final boolean priorityActive;
    private final LocalDateTime priorityUpdatedAt;
    private final Long priorityUpdatedById;
    private final String priorityUpdatedByName;

    public static AdminSocialPostPriorityResponse from(SocialPost post) {
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        boolean active = post.getStatus() == SocialPostStatus.PUBLISHED
            && post.getDeletedAt() == null
            && (post.isPinned() || post.getPriorityLevel() > 0)
            && (post.getPriorityUntil() == null || post.getPriorityUntil().isAfter(now));

        return AdminSocialPostPriorityResponse.builder()
            .postId(post.getId())
            .status(post.getStatus())
            .pinned(post.isPinned())
            .priorityLevel(post.getPriorityLevel())
            .priorityUntil(post.getPriorityUntil())
            .priorityActive(active)
            .priorityUpdatedAt(post.getPriorityUpdatedAt())
            .priorityUpdatedById(post.getPriorityUpdatedBy() != null ? post.getPriorityUpdatedBy().getId() : null)
            .priorityUpdatedByName(post.getPriorityUpdatedBy() != null ? post.getPriorityUpdatedBy().getFullName() : null)
            .build();
    }
}
