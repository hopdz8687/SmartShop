package com.smartshop.modules.store.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StoreFollowerCountResponse {

    private Long storeId;
    private long followerCount;
}
