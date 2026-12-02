package com.smartshop.modules.review.dto;

import com.smartshop.modules.review.entity.ReviewReportReason;
import com.smartshop.modules.review.entity.ReviewReportStatus;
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
public class ReviewReportResponse {

    private Long id;
    private ReviewType reviewType;
    private Long reviewId;
    private Long reporterUserId;
    private String reporterName;
    private ReviewReportReason reasonCode;
    private String reasonDetail;
    private ReviewReportStatus status;
    private Long handledByUserId;
    private String resolutionNote;
    private LocalDateTime handledAt;
    private LocalDateTime createdAt;
}
