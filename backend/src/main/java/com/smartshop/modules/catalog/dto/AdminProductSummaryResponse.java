package com.smartshop.modules.catalog.dto;

import com.smartshop.modules.catalog.entity.ProductStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
@Builder
public class AdminProductSummaryResponse {

    private final Long id;
    private final Long storeId;
    private final String storeName;
    private final Long sellerUserId;
    private final String sellerName;
    private final Long categoryId;
    private final String categoryName;
    private final String name;
    private final String slug;
    private final String brand;
    private final ProductStatus status;
    private final BigDecimal minPrice;
    private final BigDecimal maxPrice;
    private final int variantCount;
    private final int totalStock;
    private final String primaryImageUrl;
    private final Double averageRating;
    private final Long reviewCount;
    private final Long soldCount;
    private final boolean pinned;
    private final int priorityLevel;
    private final LocalDateTime priorityUntil;
    private final boolean priorityActive;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
    private final LocalDateTime deletedAt;
}
