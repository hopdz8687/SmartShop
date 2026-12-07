package com.smartshop.modules.review.dto;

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
public class ReviewReplyResponse {

    private Long id;
    private ReviewType reviewType;
    private Long reviewId;
    private Long storeId;
    private String storeName;
    private String storeLogoUrl;
    private String replyText;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
