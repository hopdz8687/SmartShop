package com.smartshop.modules.catalog.dto;

import com.smartshop.modules.catalog.entity.ProductStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@AllArgsConstructor
@Builder
public class AdminProductDetailResponse {

    private final Long id;
    private final Long storeId;
    private final String storeName;
    private final Long sellerUserId;
    private final String sellerName;
    private final Long categoryId;
    private final String categoryName;
    private final String name;
    private final String slug;
    private final String description;
    private final String brand;
    private final ProductStatus status;
    private final LocalDateTime createdAt;
    private final LocalDateTime updatedAt;
    private final LocalDateTime deletedAt;
    private final List<ProductVariantResponse> variants;
    private final List<ProductImageResponse> images;
    private final List<ProductMediaResponse> mediaImages;
    private final Double averageRating;
    private final Long reviewCount;
    private final Long soldCount;
    private final Long orderItemCount;
    private final boolean pinned;
    private final int priorityLevel;
    private final LocalDateTime priorityUntil;
    private final boolean priorityActive;
    private final LocalDateTime priorityUpdatedAt;
    private final Long priorityUpdatedById;
    private final String priorityUpdatedByName;
}
