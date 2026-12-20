package com.smartshop.modules.catalog.dto;

import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.time.ZoneId;

@Getter
@AllArgsConstructor
@Builder
public class AdminProductPriorityResponse {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final Long productId;
    private final ProductStatus status;
    private final LocalDateTime deletedAt;
    private final boolean pinned;
    private final int priorityLevel;
    private final LocalDateTime priorityUntil;
    private final boolean priorityActive;
    private final LocalDateTime priorityUpdatedAt;
    private final Long priorityUpdatedById;
    private final String priorityUpdatedByName;

    public static AdminProductPriorityResponse from(Product product) {
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        boolean active = product.getDeletedAt() == null
            && product.getStatus() == ProductStatus.ACTIVE
            && (product.isPinned() || product.getPriorityLevel() > 0)
            && (product.getPriorityUntil() == null || product.getPriorityUntil().isAfter(now));

        return AdminProductPriorityResponse.builder()
            .productId(product.getId())
            .status(product.getStatus())
            .deletedAt(product.getDeletedAt())
            .pinned(product.isPinned())
            .priorityLevel(product.getPriorityLevel())
            .priorityUntil(product.getPriorityUntil())
            .priorityActive(active)
            .priorityUpdatedAt(product.getPriorityUpdatedAt())
            .priorityUpdatedById(product.getPriorityUpdatedBy() != null ? product.getPriorityUpdatedBy().getId() : null)
            .priorityUpdatedByName(product.getPriorityUpdatedBy() != null ? product.getPriorityUpdatedBy().getFullName() : null)
            .build();
    }
}
