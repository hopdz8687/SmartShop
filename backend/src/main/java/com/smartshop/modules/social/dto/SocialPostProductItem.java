package com.smartshop.modules.social.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@AllArgsConstructor
@Builder
public class SocialPostProductItem {

    private final Long id;
    private final String name;
    private final String slug;
    private final BigDecimal minPrice;
    private final String primaryImageUrl;
    private final boolean available;
}
