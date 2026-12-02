package com.smartshop.modules.review.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderItemReviewStatusResponse {

    private Long orderItemId;
    private Long productId;
    private String productName;
    private String variantDescription;
    private ReviewEligibilityResponse productReview;
}
