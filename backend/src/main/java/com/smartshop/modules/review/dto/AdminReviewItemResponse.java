package com.smartshop.modules.review.dto;

import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdminReviewItemResponse {

    private ReviewType reviewType;
    private Long id;
    private Long targetId;
    private String targetName;
    private Long storeId;
    private String storeName;
    private Long authorUserId;
    private String authorName;
    private String authorAvatarUrl;
    private Integer rating;
    private String comment;
    private ReviewStatus status;
    private LocalDateTime editedAt;
    private LocalDateTime createdAt;
    @Builder.Default
    private List<ReviewMediaResponse> media = List.of();
    private ReviewReplyResponse sellerReply;
    private long pendingReportCount;
}
