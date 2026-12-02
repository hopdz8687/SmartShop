package com.smartshop.modules.video.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VideoProductSummary {

    private Long id;
    private String name;
    private String slug;
    private BigDecimal minPrice;
    private String primaryImageUrl;
}
