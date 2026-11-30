package com.smartshop.modules.ai.client;

import com.smartshop.modules.ai.dto.AiAdviceResult;
import com.smartshop.modules.ai.dto.AiCatalogProductContext;
import com.smartshop.modules.ai.dto.AiChatHistoryItem;
import com.smartshop.modules.ai.dto.AiSearchCriteria;

import java.util.List;

public interface GeminiClient {

    String generateGeneralConversationReply(String userMessage);

    default String generateGeneralConversationReply(String userMessage, List<AiChatHistoryItem> history) {
        return generateGeneralConversationReply(userMessage);
    }

    AiSearchCriteria extractSearchCriteria(String userMessage, List<String> availableCategories);

    default AiSearchCriteria extractSearchCriteria(
        String userMessage,
        List<String> availableCategories,
        List<AiChatHistoryItem> history
    ) {
        return extractSearchCriteria(userMessage, availableCategories);
    }

    AiAdviceResult generateShoppingAdvice(
        String userMessage,
        List<AiCatalogProductContext> products,
        boolean comparisonRequested
    );

    default AiAdviceResult generateShoppingAdvice(
        String userMessage,
        List<AiCatalogProductContext> products,
        boolean comparisonRequested,
        List<AiChatHistoryItem> history
    ) {
        return generateShoppingAdvice(userMessage, products, comparisonRequested);
    }
}
