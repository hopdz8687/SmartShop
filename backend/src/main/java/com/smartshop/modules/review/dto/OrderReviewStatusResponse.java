package com.smartshop.modules.review.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderReviewStatusResponse {

    private Long orderId;
    private List<SellerOrderReviewStatusResponse> sellerOrders;
}
