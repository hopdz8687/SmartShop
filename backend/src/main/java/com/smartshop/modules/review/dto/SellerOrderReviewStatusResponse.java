package com.smartshop.modules.review.dto;

import com.smartshop.modules.order.entity.SellerOrderStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SellerOrderReviewStatusResponse {

    private Long sellerOrderId;
    private Long storeId;
    private String storeName;
    private SellerOrderStatus sellerOrderStatus;
    private ReviewEligibilityResponse storeReview;
    private List<OrderItemReviewStatusResponse> items;
}
