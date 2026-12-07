package com.smartshop.modules.profile.dto;

import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Public store summary embedded in {@link PublicUserProfileResponse}.
 * Never exposes private seller contact info such as {@code contactEmail} or {@code contactPhone}.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PublicUserStoreSummary {

    private Long storeId;
    private String storeName;
    private String slug;
    private String description;
    private String logoUrl;
    private StoreStatus status;

    public static PublicUserStoreSummary from(Store store) {
        if (store == null) {
            return null;
        }
        return PublicUserStoreSummary.builder()
            .storeId(store.getId())
            .storeName(store.getStoreName())
            .slug(store.getSlug())
            .description(store.getDescription())
            .logoUrl(store.getLogoUrl())
            .status(store.getStatus())
            .build();
    }
}
