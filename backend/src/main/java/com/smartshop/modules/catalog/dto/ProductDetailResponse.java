package com.smartshop.modules.catalog.dto;

import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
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
public class ProductDetailResponse {

    private Long id;
    private Long storeId;
    private String storeName;
    private Long categoryId;
    private String categoryName;
    private String name;
    private String slug;
    private String description;
    private String brand;
    private ProductStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<ProductVariantResponse> variants;
    private List<ProductImageResponse> images;
    @Builder.Default
    private List<ProductMediaResponse> mediaImages = List.of();
    @Builder.Default
    private Double averageRating = 0.0;
    @Builder.Default
    private Long reviewCount = 0L;
    @Builder.Default
    private Long soldCount = 0L;

    public static ProductDetailResponse of(
        Product product,
        List<ProductVariantResponse> variants,
        List<ProductImageResponse> images
    ) {
        return of(product, variants, images, List.of(), 0.0, 0L, 0L);
    }

    public static ProductDetailResponse of(
        Product product,
        List<ProductVariantResponse> variants,
        List<ProductImageResponse> images,
        List<ProductMediaResponse> mediaImages
    ) {
        return of(product, variants, images, mediaImages, 0.0, 0L, 0L);
    }

    public static ProductDetailResponse of(
        Product product,
        List<ProductVariantResponse> variants,
        List<ProductImageResponse> images,
        List<ProductMediaResponse> mediaImages,
        Double averageRating,
        Long reviewCount,
        Long soldCount
    ) {
        return ProductDetailResponse.builder()
            .id(product.getId())
            .storeId(product.getStore().getId())
            .storeName(product.getStore().getStoreName())
            .categoryId(product.getCategory().getId())
            .categoryName(product.getCategory().getName())
            .name(product.getName())
            .slug(product.getSlug())
            .description(product.getDescription())
            .brand(product.getBrand())
            .status(product.getStatus())
            .createdAt(product.getCreatedAt())
            .updatedAt(product.getUpdatedAt())
            .variants(variants)
            .images(images)
            .mediaImages(mediaImages == null ? List.of() : mediaImages)
            .averageRating(averageRating != null ? averageRating : 0.0)
            .reviewCount(reviewCount != null ? reviewCount : 0L)
            .soldCount(soldCount != null ? soldCount : 0L)
            .build();
    }
}
