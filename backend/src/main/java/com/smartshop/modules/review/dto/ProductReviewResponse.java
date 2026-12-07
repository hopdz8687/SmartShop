package com.smartshop.modules.review.dto;

import com.smartshop.modules.review.entity.ReviewStatus;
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
public class ProductReviewResponse {

    private Long id;
    private Long productId;
    private Long orderItemId;
    private Long authorUserId;
    private String authorName;
    private String authorAvatarUrl;
    private String variantDescription;
    private Integer rating;
    private String comment;
    private ReviewStatus status;
    private Boolean edited;
    private LocalDateTime editedAt;
    private LocalDateTime createdAt;

    @Builder.Default
    private List<ReviewMediaResponse> media = List.of();

    private ReviewReplyResponse sellerReply;
}
