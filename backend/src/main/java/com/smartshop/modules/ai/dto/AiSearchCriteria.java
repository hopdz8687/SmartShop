package com.smartshop.modules.ai.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public class AiSearchCriteria {

    private String keyword;
    private String categoryName;
    private Long categoryId;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    @Builder.Default
    private String sort = "newest";
    private boolean outOfScope;
    private boolean comparisonRequested;
}
