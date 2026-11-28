package com.smartshop.modules.ai.dto;

import com.smartshop.modules.catalog.dto.ProductSummaryResponse;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiAssistantResponse {

    private String reply;
    private List<ProductSummaryResponse> products;
    private AiAppliedFiltersResponse appliedFilters;
    private boolean fallbackUsed;
    private String fallbackReason;
    private boolean outOfScope;
}
