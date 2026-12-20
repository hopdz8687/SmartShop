package com.smartshop.modules.review.dto;

import com.smartshop.modules.review.entity.ReviewModerationAction;
import com.smartshop.modules.review.entity.ReviewType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReviewModerationLogResponse {

    private Long id;
    private ReviewType reviewType;
    private Long reviewId;
    private Long targetAuthorUserId;
    private String targetAuthorName;
    private Long reportId;
    private Long actorUserId;
    private String actorName;
    private ReviewModerationAction action;
    private String reviewStatusBefore;
    private String reviewStatusAfter;
    private String reportStatusBefore;
    private String reportStatusAfter;
    private String reason;
    private LocalDateTime createdAt;
}
