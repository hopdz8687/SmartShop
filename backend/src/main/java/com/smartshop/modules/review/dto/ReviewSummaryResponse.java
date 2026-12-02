package com.smartshop.modules.review.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.Map;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReviewSummaryResponse {

    private Double averageRating;
    private Long totalVisibleReviews;
    private Map<Integer, Long> ratingCounts;
    private Long withImageCount;
    private Long withVideoCount;
    private Long withImageAndVideoCount;
}
