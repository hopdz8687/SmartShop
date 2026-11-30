package com.smartshop.modules.ai.service;

import com.smartshop.modules.ai.client.GeminiClient;
import com.smartshop.modules.ai.config.GeminiProperties;
import com.smartshop.modules.ai.dto.AiAdviceResult;
import com.smartshop.modules.ai.dto.AiAppliedFiltersResponse;
import com.smartshop.modules.ai.dto.AiAssistantResponse;
import com.smartshop.modules.ai.dto.AiCatalogProductContext;
import com.smartshop.modules.ai.dto.AiChatHistoryItem;
import com.smartshop.modules.ai.dto.AiSearchCriteria;
import com.smartshop.modules.ai.exception.AiProviderException;
import com.smartshop.modules.catalog.dto.ProductSummaryResponse;
import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.catalog.service.ProductService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AiAssistantService {

    private static final Logger log = LoggerFactory.getLogger(AiAssistantService.class);

    private static final int CANDIDATE_FETCH_SIZE = 20;
    private static final int MAX_KEYWORD_LENGTH = 100;
    private static final int MAX_DESCRIPTION_SNIPPET = 200;
    private static final int MAX_HISTORY_ITEMS = 10;
    private static final int MAX_HISTORY_TOTAL_CHARS = 4000;

    private static final String OUT_OF_SCOPE_REPLY =
        "Xin lỗi, trợ lý AI SmartShop chỉ hỗ trợ tìm kiếm, tư vấn và so sánh sản phẩm công khai trong catalog. "
            + "Tôi không thể thực hiện đặt hàng, hủy đơn, thay đổi giá/tồn kho hoặc truy cập dữ liệu cá nhân.";

    private static final String NO_PRODUCTS_REPLY =
        "Hiện chưa tìm thấy sản phẩm đang bán và còn hàng phù hợp với yêu cầu của bạn trên SmartShop. "
            + "Bạn có thể thử từ khóa, danh mục hoặc khoảng giá khác.";

    private static final String FALLBACK_WITH_PRODUCTS_REPLY =
        "Trợ lý AI hiện tạm thời gián đoạn hoặc quá tải. Hệ thống đã chuyển sang tìm kiếm trực tiếp và hiển thị các sản phẩm phù hợp từ catalog SmartShop.";

    private static final List<String> OUT_OF_SCOPE_PATTERNS = List.of(
        "đặt hàng", "tạo đơn", "mua giúp", "mua hộ", "hủy đơn", "huỷ đơn",
        "sửa giá", "đổi giá", "cập nhật giá", "cập nhật tồn kho", "sửa tồn kho", "xóa sản phẩm",
        "lịch sử mua hàng", "đơn hàng của tôi", "đơn hàng tôi", "tài khoản của tôi", "mật khẩu",
        "place order", "cancel order", "update price", "update stock", "delete product",
        "order history", "my orders", "password"
    );

    private static final Set<String> SEARCH_STOP_WORDS = Set.copyOf(List.of(
        "tôi", "mình", "bạn", "tao", "tớ", "em", "anh", "chị", "cậu", "ad", "shop", "smartshop",
        "cần", "muốn", "tìm", "kiếm", "mua", "giúp", "hộ", "cho", "với", "về", "của", "trong",
        "giá", "dưới", "trên", "từ", "đến", "khoảng", "tầm", "loại", "nào", "tốt", "nhất",
        "đánh", "nhận", "xét", "review", "tư", "vấn", "gợi", "ý", "giới", "thiệu", "chọn", "nên",
        "so", "sánh", "đối", "chiếu", "giữa", "và", "hay", "hoặc", "các", "những", "hai", "này",
        "kia", "đó", "đây", "chiếc", "cái", "mẫu", "con", "có", "không", "được", "nhé",
        "nha", "ạ", "ơi", "thử", "xem", "bán", "hàng", "sản", "phẩm", "đang", "còn", "mở",
        "find", "search", "for", "with", "under", "below", "above", "compare", "best", "cheap"
    ));

    private static final Pattern PRICE_UPPER_BOUND_PATTERN = Pattern.compile(
        "(?iu)(?:dưới|tối đa|không quá|tầm|khoảng)\\s*(\\d+(?:[.,]\\d+)?)\\s*(triệu|tr|k|nghìn|ngàn|đ|vnđ|vnd)?"
    );
    private static final Pattern PRICE_LOWER_BOUND_PATTERN = Pattern.compile(
        "(?iu)(?:trên|từ|tối thiểu)\\s*(\\d+(?:[.,]\\d+)?)\\s*(triệu|tr|k|nghìn|ngàn|đ|vnđ|vnd)?"
    );
    private static final Pattern STANDALONE_PRICE_TOKEN_PATTERN = Pattern.compile(
        "(?iu)\\b\\d+(?:[.,]\\d+)*\\s*(?:triệu|tr|k|nghìn|ngàn|đ|vnđ|vnd)\\b"
    );

    private final GeminiClient geminiClient;
    private final GeminiProperties geminiProperties;
    private final ConversationIntentClassifier intentClassifier;
    private final ProductService productService;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final CategoryRepository categoryRepository;

    public AiAssistantService(
        GeminiClient geminiClient,
        GeminiProperties geminiProperties,
        ConversationIntentClassifier intentClassifier,
        ProductService productService,
        ProductRepository productRepository,
        ProductVariantRepository variantRepository,
        CategoryRepository categoryRepository
    ) {
        this.geminiClient = geminiClient;
        this.geminiProperties = geminiProperties;
        this.intentClassifier = intentClassifier;
        this.productService = productService;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public AiAssistantResponse chat(String message) {
        return chat(message, null);
    }

    @Transactional(readOnly = true)
    public AiAssistantResponse chat(String message, List<AiChatHistoryItem> rawHistory) {
        String cleanInput = message != null ? message.trim() : "";

        if (isExplicitlyOutOfScope(cleanInput)) {
            return AiAssistantResponse.builder()
                .reply(OUT_OF_SCOPE_REPLY)
                .products(List.of())
                .fallbackUsed(false)
                .outOfScope(true)
                .build();
        }

        List<AiChatHistoryItem> history = sanitizeHistory(rawHistory);

        if (intentClassifier.classify(cleanInput, history) == ConversationIntentClassifier.Intent.GENERAL) {
            return handleGeneralConversation(cleanInput, history);
        }

        return handleShoppingQuery(cleanInput, history, true);
    }

    @Transactional(readOnly = true)
    public AiAssistantResponse search(String query) {
        String cleanInput = query != null ? query.trim() : "";

        if (isExplicitlyOutOfScope(cleanInput)) {
            return AiAssistantResponse.builder()
                .reply(OUT_OF_SCOPE_REPLY)
                .products(List.of())
                .fallbackUsed(false)
                .outOfScope(true)
                .build();
        }

        return handleShoppingQuery(cleanInput, List.of(), false);
    }

    private AiAssistantResponse handleGeneralConversation(String cleanInput, List<AiChatHistoryItem> history) {
        try {
            String reply = history.isEmpty()
                ? geminiClient.generateGeneralConversationReply(cleanInput)
                : geminiClient.generateGeneralConversationReply(cleanInput, history);
            if (reply == null || reply.isBlank()) {
                return AiAssistantResponse.builder()
                    .reply(buildGeneralUnavailableReply("AI_INVALID_RESPONSE"))
                    .products(List.of())
                    .fallbackUsed(true)
                    .fallbackReason("AI_INVALID_RESPONSE")
                    .outOfScope(false)
                    .build();
            }
            return AiAssistantResponse.builder()
                .reply(reply.trim())
                .products(List.of())
                .fallbackUsed(false)
                .outOfScope(false)
                .build();
        } catch (AiProviderException ex) {
            return AiAssistantResponse.builder()
                .reply(buildGeneralUnavailableReply(ex.getErrorCode()))
                .products(List.of())
                .fallbackUsed(true)
                .fallbackReason(ex.getErrorCode())
                .outOfScope(false)
                .build();
        }
    }

    private AiAssistantResponse handleShoppingQuery(
        String cleanInput,
        List<AiChatHistoryItem> history,
        boolean generateAdvice
    ) {
        List<Category> activeCategories = categoryRepository.findByStatusOrderByNameAsc(CategoryStatus.ACTIVE);
        List<String> categoryNames = activeCategories.stream().map(Category::getName).toList();

        boolean fallbackUsed = false;
        String fallbackReason = null;
        AiSearchCriteria criteria;

        try {
            criteria = history.isEmpty()
                ? geminiClient.extractSearchCriteria(cleanInput, categoryNames)
                : geminiClient.extractSearchCriteria(cleanInput, categoryNames, history);
            if (criteria == null) {
                criteria = buildFallbackCriteria(cleanInput, history);
                fallbackUsed = true;
                fallbackReason = "AI_INVALID_RESPONSE";
            }
        } catch (AiProviderException ex) {
            fallbackUsed = true;
            fallbackReason = ex.getErrorCode();
            criteria = buildFallbackCriteria(cleanInput, history);
        }

        if (criteria.isOutOfScope()) {
            return AiAssistantResponse.builder()
                .reply(OUT_OF_SCOPE_REPLY)
                .products(List.of())
                .fallbackUsed(false)
                .outOfScope(true)
                .build();
        }

        boolean comparisonRequested = criteria.isComparisonRequested()
            || (generateAdvice && intentClassifier.isComparisonRequest(cleanInput));

        if (fallbackUsed) {
            log.warn("AiAssistantService falling back to direct catalog search [reason={}, comparison={}]",
                fallbackReason, comparisonRequested);
        }

        NormalizedCriteria normalized = normalizeCriteria(criteria, activeCategories);
        AiAppliedFiltersResponse appliedFilters = AiAppliedFiltersResponse.builder()
            .keyword(normalized.keyword())
            .categoryId(normalized.categoryId())
            .categoryName(normalized.categoryName())
            .minPrice(normalized.minPrice())
            .maxPrice(normalized.maxPrice())
            .sort(normalized.sort())
            .build();

        int maxContextProducts = Math.max(1, Math.min(10, geminiProperties.getMaxContextProducts()));
        CatalogLookupResult lookup = queryInStockProducts(normalized, cleanInput, comparisonRequested, maxContextProducts);

        if (lookup.products().isEmpty()) {
            String emptyReply = fallbackUsed
                ? buildFallbackNoProductsReply(fallbackReason)
                : NO_PRODUCTS_REPLY;
            return AiAssistantResponse.builder()
                .reply(emptyReply)
                .products(List.of())
                .appliedFilters(appliedFilters)
                .fallbackUsed(fallbackUsed)
                .fallbackReason(fallbackReason)
                .outOfScope(false)
                .build();
        }

        if (!generateAdvice) {
            String searchReply = fallbackUsed
                ? buildFallbackReply(fallbackReason, false)
                : "Tìm thấy " + lookup.products().size() + " sản phẩm phù hợp trong catalog SmartShop.";
            return AiAssistantResponse.builder()
                .reply(searchReply)
                .products(lookup.products())
                .appliedFilters(appliedFilters)
                .fallbackUsed(fallbackUsed)
                .fallbackReason(fallbackReason)
                .outOfScope(false)
                .build();
        }

        if (fallbackUsed) {
            return AiAssistantResponse.builder()
                .reply(buildFallbackReply(fallbackReason, comparisonRequested))
                .products(lookup.products())
                .appliedFilters(appliedFilters)
                .fallbackUsed(true)
                .fallbackReason(fallbackReason)
                .outOfScope(false)
                .build();
        }

        try {
            AiAdviceResult advice = history.isEmpty()
                ? geminiClient.generateShoppingAdvice(cleanInput, lookup.contexts(), comparisonRequested)
                : geminiClient.generateShoppingAdvice(cleanInput, lookup.contexts(), comparisonRequested, history);
            List<ProductSummaryResponse> verifiedProducts = verifyRecommendedProducts(
                advice != null ? advice.getRecommendedProductIds() : null,
                lookup.products()
            );
            String reply = advice != null && advice.getReply() != null && !advice.getReply().isBlank()
                ? advice.getReply().trim()
                : "Dưới đây là các sản phẩm phù hợp từ catalog SmartShop.";

            return AiAssistantResponse.builder()
                .reply(reply)
                .products(verifiedProducts)
                .appliedFilters(appliedFilters)
                .fallbackUsed(false)
                .outOfScope(false)
                .build();
        } catch (AiProviderException ex) {
            log.warn("AiAssistantService falling back to direct catalog search after advice failure [reason={}, comparison={}]",
                ex.getErrorCode(), comparisonRequested);
            return AiAssistantResponse.builder()
                .reply(buildFallbackReply(ex.getErrorCode(), comparisonRequested))
                .products(lookup.products())
                .appliedFilters(appliedFilters)
                .fallbackUsed(true)
                .fallbackReason(ex.getErrorCode())
                .outOfScope(false)
                .build();
        }
    }

    private CatalogLookupResult queryInStockProducts(
        NormalizedCriteria criteria,
        String rawInput,
        boolean comparisonRequested,
        int limit
    ) {
        Map<Long, ProductSummaryResponse> candidatesById = new LinkedHashMap<>();
        List<List<Long>> comparisonIdBuckets = new ArrayList<>();

        if (comparisonRequested) {
            for (String phrase : extractComparisonProductPhrases(rawInput)) {
                Page<ProductSummaryResponse> phrasePage = productService.searchPublicProducts(
                    phrase,
                    criteria.categoryId(),
                    null,
                    criteria.minPrice(),
                    criteria.maxPrice(),
                    criteria.sort(),
                    PageRequest.of(0, CANDIDATE_FETCH_SIZE)
                );
                if (phrasePage.isEmpty() && criteria.categoryId() != null) {
                    phrasePage = productService.searchPublicProducts(
                        phrase,
                        null,
                        null,
                        criteria.minPrice(),
                        criteria.maxPrice(),
                        criteria.sort(),
                        PageRequest.of(0, CANDIDATE_FETCH_SIZE)
                    );
                }
                List<Long> bucketIds = new ArrayList<>();
                for (ProductSummaryResponse item : phrasePage.getContent()) {
                    if (item != null) {
                        candidatesById.putIfAbsent(item.getId(), item);
                        bucketIds.add(item.getId());
                    }
                }
                if (!bucketIds.isEmpty()) {
                    comparisonIdBuckets.add(bucketIds);
                }
            }
        }

        if (candidatesById.isEmpty()) {
            Page<ProductSummaryResponse> firstPass = productService.searchPublicProducts(
                criteria.keyword(),
                criteria.categoryId(),
                null,
                criteria.minPrice(),
                criteria.maxPrice(),
                criteria.sort(),
                PageRequest.of(0, CANDIDATE_FETCH_SIZE)
            );
            for (ProductSummaryResponse item : firstPass.getContent()) {
                if (item != null) {
                    candidatesById.putIfAbsent(item.getId(), item);
                }
            }
        }

        // Relax category filter if strict category + keyword yielded nothing
        if (candidatesById.isEmpty() && criteria.categoryId() != null) {
            Page<ProductSummaryResponse> relaxedCategory = productService.searchPublicProducts(
                criteria.keyword(),
                null,
                null,
                criteria.minPrice(),
                criteria.maxPrice(),
                criteria.sort(),
                PageRequest.of(0, CANDIDATE_FETCH_SIZE)
            );
            for (ProductSummaryResponse item : relaxedCategory.getContent()) {
                if (item != null) {
                    candidatesById.putIfAbsent(item.getId(), item);
                }
            }
        }

        // Relax multi-word keyword into meaningful tokens if still empty
        if (candidatesById.isEmpty() && criteria.keyword() != null && criteria.keyword().contains(" ")) {
            for (String token : criteria.keyword().split("\\s+")) {
                String cleanToken = token.trim();
                if (cleanToken.length() < 2 || SEARCH_STOP_WORDS.contains(cleanToken.toLowerCase(Locale.ROOT))) {
                    continue;
                }
                Page<ProductSummaryResponse> tokenPage = productService.searchPublicProducts(
                    cleanToken,
                    criteria.categoryId(),
                    null,
                    criteria.minPrice(),
                    criteria.maxPrice(),
                    criteria.sort(),
                    PageRequest.of(0, CANDIDATE_FETCH_SIZE)
                );
                for (ProductSummaryResponse item : tokenPage.getContent()) {
                    if (item != null) {
                        candidatesById.putIfAbsent(item.getId(), item);
                    }
                }
                if (candidatesById.size() >= CANDIDATE_FETCH_SIZE) {
                    break;
                }
            }
        }

        if (candidatesById.isEmpty()) {
            return new CatalogLookupResult(List.of(), List.of());
        }

        List<Long> candidateIds = new ArrayList<>(candidatesById.keySet());
        Map<Long, List<ProductVariant>> activeVariantsByProduct = new HashMap<>();
        for (ProductVariant variant : variantRepository.findByProductIdInAndStatus(candidateIds, VariantStatus.ACTIVE)) {
            activeVariantsByProduct
                .computeIfAbsent(variant.getProduct().getId(), k -> new ArrayList<>())
                .add(variant);
        }

        Map<Long, Product> productEntitiesById = new HashMap<>();
        for (Product p : productRepository.findWithDetailsByIdIn(candidateIds)) {
            productEntitiesById.put(p.getId(), p);
        }

        Map<Long, Integer> stockByProductId = new HashMap<>();
        for (Long productId : candidateIds) {
            List<ProductVariant> variants = activeVariantsByProduct.getOrDefault(productId, List.of());
            int totalStock = variants.stream()
                .mapToInt(v -> v.getStockQuantity() != null ? Math.max(0, v.getStockQuantity()) : 0)
                .sum();
            if (totalStock > 0) {
                stockByProductId.put(productId, totalStock);
            }
        }

        List<Long> selectedIds = comparisonIdBuckets.size() >= 2
            ? selectBalancedComparisonIds(comparisonIdBuckets, stockByProductId, limit)
            : selectSequentialInStockIds(candidateIds, stockByProductId, limit);

        List<ProductSummaryResponse> inStockProducts = new ArrayList<>();
        List<AiCatalogProductContext> contexts = new ArrayList<>();

        for (Long productId : selectedIds) {
            List<ProductVariant> variants = activeVariantsByProduct.getOrDefault(productId, List.of());
            int totalStock = stockByProductId.getOrDefault(productId, 0);

            ProductSummaryResponse summary = candidatesById.get(productId);
            inStockProducts.add(summary);

            Product entity = productEntitiesById.get(productId);
            String snippet = entity != null ? truncateSnippet(entity.getDescription()) : null;

            List<String> variantLabels = variants.stream()
                .filter(v -> v.getStockQuantity() != null && v.getStockQuantity() > 0)
                .limit(5)
                .map(v -> v.getVariantName() + " - " + v.getPrice().toPlainString() + " VND (còn " + v.getStockQuantity() + ")")
                .toList();

            contexts.add(AiCatalogProductContext.builder()
                .id(summary.getId())
                .name(summary.getName())
                .brand(summary.getBrand())
                .categoryName(summary.getCategoryName())
                .storeName(summary.getStoreName())
                .minPrice(summary.getMinPrice())
                .maxPrice(summary.getMaxPrice())
                .totalStock(totalStock)
                .variants(variantLabels)
                .descriptionSnippet(snippet)
                .build());
        }

        return new CatalogLookupResult(inStockProducts, contexts);
    }

    private List<Long> selectBalancedComparisonIds(
        List<List<Long>> buckets,
        Map<Long, Integer> stockByProductId,
        int limit
    ) {
        Set<Long> selected = new LinkedHashSet<>();
        int maxBucketSize = 0;
        for (List<Long> bucket : buckets) {
            maxBucketSize = Math.max(maxBucketSize, bucket.size());
        }

        // Round-robin across comparison sides: guarantees at least 1 in-stock item from each side first,
        // then fills remaining slots up to limit with additional relevant products.
        for (int index = 0; index < maxBucketSize && selected.size() < limit; index++) {
            for (List<Long> bucket : buckets) {
                if (selected.size() >= limit) {
                    break;
                }
                if (index < bucket.size()) {
                    Long candidateId = bucket.get(index);
                    if (stockByProductId.containsKey(candidateId)) {
                        selected.add(candidateId);
                    }
                }
            }
        }

        return new ArrayList<>(selected);
    }

    private List<Long> selectSequentialInStockIds(
        List<Long> candidateIds,
        Map<Long, Integer> stockByProductId,
        int limit
    ) {
        List<Long> selected = new ArrayList<>();
        for (Long id : candidateIds) {
            if (selected.size() >= limit) {
                break;
            }
            if (stockByProductId.containsKey(id)) {
                selected.add(id);
            }
        }
        return selected;
    }

    private List<ProductSummaryResponse> verifyRecommendedProducts(
        List<Long> recommendedProductIds,
        List<ProductSummaryResponse> dbProducts
    ) {
        if (recommendedProductIds == null || recommendedProductIds.isEmpty()) {
            return dbProducts;
        }

        Map<Long, ProductSummaryResponse> dbById = new LinkedHashMap<>();
        for (ProductSummaryResponse product : dbProducts) {
            dbById.put(product.getId(), product);
        }

        Set<Long> verifiedIds = new LinkedHashSet<>();
        for (Long id : recommendedProductIds) {
            if (id != null && dbById.containsKey(id)) {
                verifiedIds.add(id);
            }
        }

        if (verifiedIds.isEmpty()) {
            return dbProducts;
        }

        List<ProductSummaryResponse> verified = new ArrayList<>();
        for (Long id : verifiedIds) {
            verified.add(dbById.get(id));
        }
        return verified;
    }

    private NormalizedCriteria normalizeCriteria(AiSearchCriteria raw, List<Category> activeCategories) {
        String keyword = trimToNull(raw.getKeyword());
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            keyword = keyword.substring(0, MAX_KEYWORD_LENGTH).trim();
        }

        Long categoryId = null;
        String resolvedCategoryName = null;
        String rawCat = trimToNull(raw.getCategoryName());
        if (rawCat != null) {
            for (Category cat : activeCategories) {
                if (cat.getName().equalsIgnoreCase(rawCat)) {
                    categoryId = cat.getId();
                    resolvedCategoryName = cat.getName();
                    break;
                }
            }
        }

        BigDecimal minPrice = raw.getMinPrice();
        if (minPrice != null && minPrice.compareTo(BigDecimal.ZERO) < 0) {
            minPrice = null;
        }
        BigDecimal maxPrice = raw.getMaxPrice();
        if (maxPrice != null && maxPrice.compareTo(BigDecimal.ZERO) < 0) {
            maxPrice = null;
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            BigDecimal temp = minPrice;
            minPrice = maxPrice;
            maxPrice = temp;
        }

        String sort = raw.getSort() != null ? raw.getSort().trim().toLowerCase(Locale.ROOT) : "newest";
        if (!sort.equals("price_asc") && !sort.equals("price_desc") && !sort.equals("newest")) {
            sort = "newest";
        }

        return new NormalizedCriteria(keyword, categoryId, resolvedCategoryName, minPrice, maxPrice, sort);
    }

    private AiSearchCriteria buildFallbackCriteria(String input, List<AiChatHistoryItem> history) {
        String keyword = extractFallbackKeyword(input);
        BigDecimal minPrice = extractPriceBound(input, PRICE_LOWER_BOUND_PATTERN);
        BigDecimal maxPrice = extractPriceBound(input, PRICE_UPPER_BOUND_PATTERN);

        if ((keyword == null || intentClassifier.isFollowUpShoppingReference(input)) && history != null) {
            for (int i = history.size() - 1; i >= 0; i--) {
                AiChatHistoryItem item = history.get(i);
                if (item != null && "user".equalsIgnoreCase(item.getRole())) {
                    String histKeyword = extractFallbackKeyword(item.getContent());
                    if (histKeyword != null && !intentClassifier.isFollowUpShoppingReference(item.getContent())) {
                        keyword = histKeyword;
                        if (minPrice == null) {
                            minPrice = extractPriceBound(item.getContent(), PRICE_LOWER_BOUND_PATTERN);
                        }
                        if (maxPrice == null) {
                            maxPrice = extractPriceBound(item.getContent(), PRICE_UPPER_BOUND_PATTERN);
                        }
                        break;
                    }
                }
            }
        }

        return AiSearchCriteria.builder()
            .keyword(keyword)
            .minPrice(minPrice)
            .maxPrice(maxPrice)
            .sort("newest")
            .outOfScope(false)
            .comparisonRequested(intentClassifier.isComparisonRequest(input))
            .build();
    }

    private List<AiChatHistoryItem> sanitizeHistory(List<AiChatHistoryItem> rawHistory) {
        if (rawHistory == null || rawHistory.isEmpty()) {
            return List.of();
        }
        int startIdx = Math.max(0, rawHistory.size() - MAX_HISTORY_ITEMS);
        List<AiChatHistoryItem> selectedReversed = new ArrayList<>();
        int totalChars = 0;

        for (int i = rawHistory.size() - 1; i >= startIdx; i--) {
            AiChatHistoryItem item = rawHistory.get(i);
            if (item == null || item.getRole() == null || item.getContent() == null) {
                continue;
            }
            String cleanContent = item.getContent().trim();
            if (cleanContent.isEmpty()) {
                continue;
            }
            String cleanRole = "assistant".equalsIgnoreCase(item.getRole().trim()) ? "assistant" : "user";
            if (totalChars + cleanContent.length() > MAX_HISTORY_TOTAL_CHARS) {
                break;
            }
            totalChars += cleanContent.length();
            selectedReversed.add(new AiChatHistoryItem(cleanRole, cleanContent));
        }

        java.util.Collections.reverse(selectedReversed);
        return selectedReversed;
    }

    String extractFallbackKeyword(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String withoutPrices = STANDALONE_PRICE_TOKEN_PATTERN.matcher(input).replaceAll(" ");
        List<String> tokens = new ArrayList<>();
        for (String token : withoutPrices.trim().split("\\s+")) {
            String cleaned = token.replaceAll("^[?!.,;:\"'()\\[\\]]+|[?!.,;:\"'()\\[\\]]+$", "").trim();
            if (cleaned.length() >= 2 && !SEARCH_STOP_WORDS.contains(cleaned.toLowerCase(Locale.ROOT))) {
                tokens.add(cleaned);
            }
        }
        String joined = String.join(" ", tokens).trim();
        if (joined.length() > MAX_KEYWORD_LENGTH) {
            joined = joined.substring(0, MAX_KEYWORD_LENGTH).trim();
        }
        return joined.isBlank() ? null : joined;
    }

    List<String> extractComparisonProductPhrases(String input) {
        if (input == null || input.isBlank()) {
            return List.of();
        }
        String[] parts = input.split("(?iu)\\s+(?:và|với|vs)\\s+|\\s*,\\s*");
        if (parts.length < 2) {
            return List.of();
        }
        List<String> phrases = new ArrayList<>();
        for (String part : parts) {
            String cleaned = extractFallbackKeyword(part);
            if (cleaned != null && !cleaned.isBlank()) {
                phrases.add(cleaned);
            }
        }
        return phrases;
    }

    private BigDecimal extractPriceBound(String input, Pattern pattern) {
        if (input == null || input.isBlank()) {
            return null;
        }
        Matcher matcher = pattern.matcher(input);
        if (!matcher.find()) {
            return null;
        }
        String numStr = matcher.group(1).replace(",", ".");
        String unit = matcher.group(2) != null ? matcher.group(2).toLowerCase(Locale.ROOT) : "";
        try {
            BigDecimal base = new BigDecimal(numStr);
            if (unit.equals("triệu") || unit.equals("tr")) {
                return base.multiply(new BigDecimal("1000000"));
            }
            if (unit.equals("k") || unit.equals("nghìn") || unit.equals("ngàn")) {
                return base.multiply(new BigDecimal("1000"));
            }
            if (base.compareTo(new BigDecimal("1000")) >= 0) {
                return base;
            }
            return null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private boolean isExplicitlyOutOfScope(String input) {
        if (input == null || input.isBlank()) {
            return false;
        }
        String lower = input.toLowerCase(Locale.ROOT);
        for (String pattern : OUT_OF_SCOPE_PATTERNS) {
            if (lower.contains(pattern)) {
                return true;
            }
        }
        return false;
    }

    private String truncateSnippet(String description) {
        if (description == null || description.isBlank()) {
            return null;
        }
        String clean = description.replaceAll("\\s+", " ").trim();
        if (clean.length() <= MAX_DESCRIPTION_SNIPPET) {
            return clean;
        }
        return clean.substring(0, MAX_DESCRIPTION_SNIPPET) + "...";
    }

    private String buildGeneralUnavailableReply(String reason) {
        if ("AI_OVERLOADED".equals(reason)) {
            return "Hiện tại Hợp AI đang có nhiều người trò chuyện cùng lúc nên tạm thời chưa phản hồi được. Bạn thử nhắn lại sau ít giây nhé.";
        }
        if ("AI_TIMEOUT".equals(reason)) {
            return "Hợp AI phản hồi chậm hơn dự kiến một chút nên chưa thể trả lời lúc này. Bạn thử gửi lại giúp mình nhé.";
        }
        if ("AI_QUOTA_EXCEEDED".equals(reason)) {
            return "Hợp AI tạm thời chạm giới hạn lượt trả lời trong ít phút. Bạn vui lòng thử lại sau nhé.";
        }
        return "Hợp AI hiện tạm thời không khả dụng. Bạn vui lòng thử lại sau ít phút nhé.";
    }

    private String buildFallbackNoProductsReply(String reason) {
        if ("AI_OVERLOADED".equals(reason)) {
            return "Hệ thống AI đang quá tải tạm thời và tìm kiếm trực tiếp cũng chưa thấy sản phẩm phù hợp đang còn hàng trên SmartShop.";
        }
        if ("AI_TIMEOUT".equals(reason)) {
            return "Trợ lý AI phản hồi chậm hơn dự kiến và tìm kiếm trực tiếp cũng chưa thấy sản phẩm phù hợp đang còn hàng trên SmartShop.";
        }
        return "Trợ lý AI hiện tạm thời gián đoạn và tìm kiếm trực tiếp cũng chưa thấy sản phẩm phù hợp đang còn hàng trên SmartShop.";
    }

    private String buildFallbackReply(String reason, boolean comparisonRequested) {
        String actionNotice = comparisonRequested
            ? " chưa thể thực hiện so sánh chi tiết bằng AI lúc này. Hệ thống đã chuyển sang tìm kiếm trực tiếp và hiển thị các sản phẩm liên quan từ catalog SmartShop."
            : " đã chuyển sang tìm kiếm trực tiếp và hiển thị các sản phẩm phù hợp từ catalog SmartShop.";

        if ("AI_OVERLOADED".equals(reason)) {
            return "Hệ thống AI đang quá tải tạm thời nên" + actionNotice;
        }
        if ("AI_TIMEOUT".equals(reason)) {
            return "Trợ lý AI phản hồi chậm hơn dự kiến nên" + actionNotice;
        }
        if (comparisonRequested) {
            return "Trợ lý AI hiện tạm thời gián đoạn nên" + actionNotice;
        }
        return FALLBACK_WITH_PRODUCTS_REPLY;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record NormalizedCriteria(
        String keyword,
        Long categoryId,
        String categoryName,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        String sort
    ) {}

    private record CatalogLookupResult(
        List<ProductSummaryResponse> products,
        List<AiCatalogProductContext> contexts
    ) {}
}
