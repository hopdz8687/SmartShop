package com.smartshop.modules.ai.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiCatalogProductContext {

    private Long id;
    private String name;
    private String brand;
    private String categoryName;
    private String storeName;
    private BigDecimal minPrice;
    private BigDecimal maxPrice;
    private int totalStock;
    private List<String> variants;
    private String descriptionSnippet;
}
