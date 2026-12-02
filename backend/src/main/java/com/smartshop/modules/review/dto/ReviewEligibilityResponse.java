package com.smartshop.modules.review.dto;

import com.smartshop.modules.review.entity.ReviewStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReviewEligibilityResponse {

    private boolean canCreate;
    private boolean canEdit;
    private boolean canDelete;
    private String lockReason;
    private Long reviewId;
    private ReviewStatus reviewStatus;
}
