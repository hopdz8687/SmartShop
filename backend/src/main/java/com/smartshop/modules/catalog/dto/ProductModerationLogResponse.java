package com.smartshop.modules.catalog.dto;

import com.smartshop.modules.catalog.entity.ProductModerationAction;
import com.smartshop.modules.catalog.entity.ProductModerationLog;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
@Builder
public class ProductModerationLogResponse {

    private final Long id;
    private final Long productId;
    private final Long storeId;
    private final String productNameSnapshot;
    private final Long actorUserId;
    private final String actorName;
    private final ProductModerationAction action;
    private final String beforeState;
    private final String afterState;
    private final String reason;
    private final LocalDateTime createdAt;

    public static ProductModerationLogResponse from(ProductModerationLog log, String actorName) {
        return ProductModerationLogResponse.builder()
            .id(log.getId())
            .productId(log.getProductId())
            .storeId(log.getStoreId())
            .productNameSnapshot(log.getProductNameSnapshot())
            .actorUserId(log.getActorUser().getId())
            .actorName(actorName)
            .action(log.getAction())
            .beforeState(log.getBeforeState())
            .afterState(log.getAfterState())
            .reason(log.getReason())
            .createdAt(log.getCreatedAt())
            .build();
    }
}
