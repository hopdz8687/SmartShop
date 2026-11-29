package com.smartshop.modules.ai.client;

import com.smartshop.modules.ai.dto.AiAdviceResult;
import com.smartshop.modules.ai.dto.AiCatalogProductContext;
import com.smartshop.modules.ai.dto.AiSearchCriteria;

import java.util.List;

public interface GeminiClient {

    String generateGeneralConversationReply(String userMessage);

    AiSearchCriteria extractSearchCriteria(String userMessage, List<String> availableCategories);

    AiAdviceResult generateShoppingAdvice(
        String userMessage,
        List<AiCatalogProductContext> products,
        boolean comparisonRequested
    );
}
