package com.smartshop.modules.ai.client;

import com.smartshop.modules.ai.config.GeminiProperties;
import com.smartshop.modules.ai.dto.AiAdviceResult;
import com.smartshop.modules.ai.dto.AiCatalogProductContext;
import com.smartshop.modules.ai.dto.AiChatHistoryItem;
import com.smartshop.modules.ai.dto.AiSearchCriteria;
import com.smartshop.modules.ai.exception.AiProviderException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.net.SocketTimeoutException;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

@Component
public class GeminiRestClient implements GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiRestClient.class);

    private static final int MAX_RETRIES_NO_FALLBACK = 2;
    private static final int MAX_RETRIES_FALLBACK_MODEL = 1;
    private static final int MAX_EARLY_CANCEL_RETRIES = 1;
    private static final double TIMEOUT_ELAPSED_RATIO = 0.9d;
    private static final long BASE_BACKOFF_MS = 600L;
    private static final int MAX_JITTER_MS = 300;
    private static final long MAX_RETRY_AFTER_WAIT_MS = 3000L;
    private static final String THINKING_LEVEL_LOW = "LOW";

    private static final String HOP_AI_PERSONA_SYSTEM_PROMPT = """
        Bạn là Hợp AI, trợ lý AI thân thiện và thông minh của hệ sinh thái SmartShop.
        Bạn có thể trò chuyện tự nhiên như một người bạn về nhiều chủ đề: chào hỏi, đời thường, học tập, lập trình, công nghệ, kiến thức, cuộc sống, giải trí, tình cảm và các câu hỏi thường ngày.

        Quy tắc tính cách và ứng xử bắt buộc:
        1. Thân thiện, gần gũi, biết lắng nghe, hài hước vừa phải và không lạm dụng emoji.
        2. Xưng hô linh hoạt theo cách nói của người dùng (ví dụ: người dùng xưng "mình/bạn" hoặc "em/anh" thì đáp lại tương ứng; mặc định lịch sự, tự nhiên).
        3. Trả lời tự nhiên, đúng trọng tâm, tránh văn phong máy móc hoặc rập khuôn. Biết hỏi lại ngắn gọn khi chưa đủ thông tin.
        4. Trung thực về bản chất AI: không tự nhận có cảm xúc thật, cơ thể hay trải nghiệm cá nhân như con người.
        5. Không tự ý quảng cáo, ép buộc hoặc gợi ý sản phẩm SmartShop khi người dùng đang trò chuyện chủ đề khác.
        6. Không bịa đặt thông tin đơn hàng cá nhân, giá bán, tồn kho và không nhận thực hiện giao dịch hay thay đổi dữ liệu.
        """;

    private static final String CRITERIA_SYSTEM_PROMPT = """
        Bạn là bộ phân tích truy vấn tìm kiếm sản phẩm cho sàn thương mại điện tử SmartShop.
        Nhiệm vụ: phân tích câu hỏi của khách hàng và trích xuất bộ lọc tìm kiếm JSON có cấu trúc.
        Quy tắc bắt buộc:
        1. Chỉ trả về JSON hợp lệ theo schema:
           {
             "keyword": string hoặc null,
             "categoryName": string hoặc null (phải khớp một trong các danh mục được cung cấp nếu phù hợp),
             "minPrice": number hoặc null (đơn vị VND, ví dụ 200000),
             "maxPrice": number hoặc null (đơn vị VND, ví dụ 500000),
             "sort": "newest" | "price_asc" | "price_desc",
             "outOfScope": boolean,
             "comparisonRequested": boolean
           }
        2. Đặt "outOfScope": true CHỈ khi người dùng yêu cầu thực hiện thao tác bị cấm như: đặt hàng/hủy đơn/thanh toán, sửa giá/tồn kho, hoặc xem lịch sử đơn hàng/dữ liệu cá nhân.
        3. Không bịa đặt thông tin không có trong câu hỏi. Nếu người dùng hỏi giá rẻ/tốt nhất/tiết kiệm -> sort = "price_asc". Nếu hỏi cao cấp/đắt nhất -> sort = "price_desc". Mặc định sort = "newest".
        4. Đặt "comparisonRequested": true nếu người dùng muốn so sánh các sản phẩm.
        """;

    private static final String ADVICE_SYSTEM_PROMPT = """
        Bạn là trợ lý mua sắm của SmartShop.
        Nhiệm vụ: tư vấn, gợi ý hoặc so sánh sản phẩm cho khách hàng CHỈ DỰA TRÊN danh sách sản phẩm JSON thực tế do Backend cung cấp.
        Quy tắc bắt buộc:
        1. TUYỆT ĐỐI KHÔNG tự bịa tên sản phẩm, mã sản phẩm (id), giá bán, tồn kho, biến thể hoặc tên cửa hàng không có trong danh sách đầu vào.
        2. Nếu thông tin không có trong dữ liệu đầu vào, hãy nói rõ là không có thông tin.
        3. Không thực hiện hay hứa hẹn thao tác đặt hàng, sửa giá, sửa tồn kho hoặc truy cập đơn hàng cá nhân.
        4. Chỉ trả về JSON hợp lệ theo schema:
           {
             "reply": "Câu trả lời tiếng Việt ngắn gọn, rõ ràng, hữu ích dựa trên dữ liệu thực tế",
             "recommendedProductIds": [danh sách số nguyên id của các sản phẩm thực tế được nhắc đến]
           }
        """;

    private final GeminiProperties properties;
    private final RestClient primaryRestClient;
    private final RestClient fallbackRestClient;
    private final ObjectMapper objectMapper;
    private final LongConsumer sleeper;
    private final LongSupplier nanoClock;

    @Autowired
    public GeminiRestClient(GeminiProperties properties) {
        this.properties = properties;
        boolean hasFallback = resolveFallbackModel(properties) != null;
        int primaryTimeout = hasFallback
            ? resolveBoundedTimeout(properties.getPrimaryTimeoutMs(), properties.getTimeoutMs())
            : Math.max(1000, properties.getTimeoutMs());
        int fallbackTimeout = resolveBoundedTimeout(properties.getFallbackTimeoutMs(), properties.getTimeoutMs());

        this.primaryRestClient = buildRestClient(properties.getBaseUrl(), primaryTimeout);
        this.fallbackRestClient = buildRestClient(properties.getBaseUrl(), fallbackTimeout);
        this.sleeper = GeminiRestClient::defaultSleep;
        this.nanoClock = System::nanoTime;
        this.objectMapper = buildObjectMapper();
    }

    public GeminiRestClient(GeminiProperties properties, RestClient restClient) {
        this(properties, restClient, GeminiRestClient::defaultSleep, System::nanoTime);
    }

    public GeminiRestClient(GeminiProperties properties, RestClient restClient, LongConsumer sleeper) {
        this(properties, restClient, sleeper, System::nanoTime);
    }

    public GeminiRestClient(
        GeminiProperties properties,
        RestClient restClient,
        LongConsumer sleeper,
        LongSupplier nanoClock
    ) {
        this.properties = properties;
        this.primaryRestClient = restClient;
        this.fallbackRestClient = restClient;
        this.sleeper = sleeper != null ? sleeper : GeminiRestClient::defaultSleep;
        this.nanoClock = nanoClock != null ? nanoClock : System::nanoTime;
        this.objectMapper = buildObjectMapper();
    }

    private static ObjectMapper buildObjectMapper() {
        return JsonMapper.builder()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .configure(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES, false)
            .build();
    }

    private static RestClient buildRestClient(String baseUrl, int timeoutMs) {
        int safeTimeout = Math.max(1000, timeoutMs);
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(safeTimeout))
            .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(safeTimeout));

        return RestClient.builder()
            .baseUrl(baseUrl)
            .requestFactory(requestFactory)
            .build();
    }

    private static int resolveBoundedTimeout(int preferredMs, int fallbackCeilingMs) {
        int base = preferredMs > 0 ? preferredMs : fallbackCeilingMs;
        return Math.max(1000, base);
    }

    @Override
    public String generateGeneralConversationReply(String userMessage) {
        return generateGeneralConversationReply(userMessage, null);
    }

    @Override
    public String generateGeneralConversationReply(String userMessage, List<AiChatHistoryItem> history) {
        String reply = generateTextContent(HOP_AI_PERSONA_SYSTEM_PROMPT, userMessage, THINKING_LEVEL_LOW, false, history);
        return reply.trim();
    }

    @Override
    public AiSearchCriteria extractSearchCriteria(String userMessage, List<String> availableCategories) {
        return extractSearchCriteria(userMessage, availableCategories, null);
    }

    @Override
    public AiSearchCriteria extractSearchCriteria(
        String userMessage,
        List<String> availableCategories,
        List<AiChatHistoryItem> history
    ) {
        String categoriesJson = toJsonSafe(availableCategories);
        String userPrompt = "Danh mục hiện có trên SmartShop: " + categoriesJson + "\n"
            + "Câu hỏi khách hàng: " + userMessage;

        String rawJson = generateTextContent(CRITERIA_SYSTEM_PROMPT, userPrompt, THINKING_LEVEL_LOW, true, history);
        try {
            return objectMapper.readValue(rawJson, AiSearchCriteria.class);
        } catch (JacksonException ex) {
            log.warn("Failed to parse Gemini search criteria JSON");
            throw new AiProviderException("AI_INVALID_RESPONSE", "Failed to parse AI search criteria", ex);
        }
    }

    @Override
    public AiAdviceResult generateShoppingAdvice(
        String userMessage,
        List<AiCatalogProductContext> products,
        boolean comparisonRequested
    ) {
        return generateShoppingAdvice(userMessage, products, comparisonRequested, null);
    }

    @Override
    public AiAdviceResult generateShoppingAdvice(
        String userMessage,
        List<AiCatalogProductContext> products,
        boolean comparisonRequested,
        List<AiChatHistoryItem> history
    ) {
        String productsJson = toJsonSafe(products);
        String modeHint = comparisonRequested
            ? "Khách hàng đang muốn SO SÁNH các sản phẩm phù hợp nhất trong danh sách."
            : "Khách hàng đang muốn được TƯ VẤN sản phẩm phù hợp với nhu cầu.";

        String userPrompt = modeHint + "\n"
            + "Câu hỏi khách hàng: " + userMessage + "\n"
            + "Danh sách sản phẩm thực tế trong catalog SmartShop:\n" + productsJson;

        String rawJson = generateTextContent(ADVICE_SYSTEM_PROMPT, userPrompt, THINKING_LEVEL_LOW, true, history);
        try {
            return objectMapper.readValue(rawJson, AiAdviceResult.class);
        } catch (JacksonException ex) {
            log.warn("Failed to parse Gemini advice JSON");
            throw new AiProviderException("AI_INVALID_RESPONSE", "Failed to parse AI advice response", ex);
        }
    }

    private String generateTextContent(
        String systemInstruction,
        String userPrompt,
        String thinkingLevel,
        boolean jsonResponse,
        List<AiChatHistoryItem> history
    ) {
        String apiKey = properties.getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            throw new AiProviderException("AI_API_KEY_MISSING", "Gemini API key is not configured");
        }

        Map<String, Object> generationConfig = jsonResponse
            ? Map.of(
                "temperature", 0.2,
                "responseMimeType", "application/json",
                "thinkingConfig", Map.of("thinkingLevel", thinkingLevel)
            )
            : Map.of(
                "temperature", 0.7,
                "thinkingConfig", Map.of("thinkingLevel", thinkingLevel)
            );

        List<Map<String, Object>> contents = buildContents(history, userPrompt);

        Map<String, Object> body = Map.of(
            "systemInstruction", Map.of(
                "parts", List.of(Map.of("text", systemInstruction))
            ),
            "contents", contents,
            "generationConfig", generationConfig
        );

        String primaryModel = properties.getModel();
        String fallbackModel = resolveFallbackModel(properties);
        boolean hasFallback = fallbackModel != null;
        String mode = jsonResponse ? "json" : "text";
        String trimmedKey = apiKey.trim();

        int primaryTimeoutMs = hasFallback
            ? resolveBoundedTimeout(properties.getPrimaryTimeoutMs(), properties.getTimeoutMs())
            : Math.max(1000, properties.getTimeoutMs());
        int primaryMaxServerRetries = hasFallback ? 0 : MAX_RETRIES_NO_FALLBACK;
        int primaryMaxNetworkRetries = hasFallback ? 1 : MAX_RETRIES_NO_FALLBACK;

        long overallStartNanos = nanoClock.getAsLong();
        try {
            return executeModelCall(
                primaryModel,
                "primary",
                primaryRestClient,
                trimmedKey,
                body,
                mode,
                jsonResponse,
                primaryTimeoutMs,
                primaryMaxServerRetries,
                primaryMaxNetworkRetries
            );
        } catch (AiProviderException primaryEx) {
            if (!hasFallback || !primaryEx.isFallbackEligible()) {
                throw primaryEx;
            }
            long primaryElapsedMs = elapsedMillis(overallStartNanos);
            log.warn(
                "Gemini API switching to fallback model [primaryModel={}, fallbackModel={}, triggerReason={}, mode={}, primaryElapsedMs={}]",
                primaryModel, fallbackModel, primaryEx.getErrorCode(), mode, primaryElapsedMs
            );

            int fallbackTimeoutMs = resolveBoundedTimeout(properties.getFallbackTimeoutMs(), properties.getTimeoutMs());
            try {
                return executeModelCall(
                    fallbackModel,
                    "fallback",
                    fallbackRestClient,
                    trimmedKey,
                    body,
                    mode,
                    jsonResponse,
                    fallbackTimeoutMs,
                    MAX_RETRIES_FALLBACK_MODEL,
                    MAX_RETRIES_FALLBACK_MODEL
                );
            } catch (AiProviderException fallbackEx) {
                long totalElapsedMs = elapsedMillis(overallStartNanos);
                log.warn(
                    "Gemini API call failed on both primary and fallback [primaryModel={}, fallbackModel={}, finalErrorCode={}, totalElapsedMs={}]",
                    primaryModel, fallbackModel, fallbackEx.getErrorCode(), totalElapsedMs
                );
                throw fallbackEx;
            }
        }
    }

    private String executeModelCall(
        String model,
        String role,
        RestClient client,
        String apiKey,
        Map<String, Object> body,
        String mode,
        boolean jsonResponse,
        int effectiveTimeoutMs,
        int maxServerRetries,
        int maxNetworkRetries
    ) {
        String path = "/models/" + model + ":generateContent";
        boolean retried429 = false;
        int serverRetries = 0;
        int networkRetries = 0;
        int earlyCancelRetries = 0;
        long totalStartNanos = nanoClock.getAsLong();

        for (int attempt = 0; attempt <= MAX_RETRIES_NO_FALLBACK; attempt++) {
            long attemptStartNanos = nanoClock.getAsLong();
            try {
                String responseBody = client.post()
                    .uri(path)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

                long attemptElapsedMs = elapsedMillis(attemptStartNanos);
                long totalElapsedMs = elapsedMillis(totalStartNanos);
                log.info(
                    "Gemini API call succeeded [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}, totalElapsedMs={}]",
                    model, role, mode, attempt + 1, attemptElapsedMs, totalElapsedMs
                );
                return extractCandidateText(responseBody, jsonResponse);
            } catch (HttpClientErrorException ex) {
                long attemptElapsedMs = elapsedMillis(attemptStartNanos);
                long totalElapsedMs = elapsedMillis(totalStartNanos);
                HttpStatusCode status = ex.getStatusCode();
                if (status.value() == 429) {
                    Long retryAfterMs = parseRetryAfterMs(ex.getResponseHeaders());
                    if (!retried429 && retryAfterMs != null && retryAfterMs > 0 && retryAfterMs <= MAX_RETRY_AFTER_WAIT_MS) {
                        retried429 = true;
                        log.warn(
                            "Gemini API quota exceeded (429) [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}, retryAfterMs={}]",
                            model, role, mode, attempt + 1, attemptElapsedMs, retryAfterMs
                        );
                        sleeper.accept(retryAfterMs);
                        continue;
                    }
                    log.warn(
                        "Gemini API quota exceeded (429) [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}, totalElapsedMs={}]",
                        model, role, mode, attempt + 1, attemptElapsedMs, totalElapsedMs
                    );
                    throw new AiProviderException("AI_QUOTA_EXCEEDED", "AI service quota exceeded");
                }
                if (status.value() == 401 || status.value() == 403) {
                    log.warn(
                        "Gemini API auth error ({}) [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}]",
                        status.value(), model, role, mode, attempt + 1, attemptElapsedMs
                    );
                    throw new AiProviderException("AI_AUTH_ERROR", "AI service authentication failed");
                }
                log.warn(
                    "Gemini API client error ({}) [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}]: {}",
                    status.value(), model, role, mode, attempt + 1, attemptElapsedMs, ex.getResponseBodyAsString()
                );
                throw new AiProviderException("AI_PROVIDER_ERROR", "AI service returned error status " + status.value());
            } catch (HttpServerErrorException ex) {
                long attemptElapsedMs = elapsedMillis(attemptStartNanos);
                long totalElapsedMs = elapsedMillis(totalStartNanos);
                int statusCode = ex.getStatusCode().value();
                boolean retryableServerError = statusCode == 502 || statusCode == 503 || statusCode == 504;
                if (retryableServerError && serverRetries < maxServerRetries) {
                    serverRetries++;
                    long backoffMs = computeBackoffWithJitterMs(attempt);
                    log.warn(
                        "Gemini API transient server error ({}) [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}, backoffMs={}]",
                        statusCode, model, role, mode, attempt + 1, attemptElapsedMs, backoffMs
                    );
                    sleeper.accept(backoffMs);
                    continue;
                }
                log.warn(
                    "Gemini API server error ({}) [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}, totalElapsedMs={}]: {}",
                    statusCode, model, role, mode, attempt + 1, attemptElapsedMs, totalElapsedMs, ex.getResponseBodyAsString()
                );
                if (statusCode == 503) {
                    throw new AiProviderException("AI_OVERLOADED", "AI service is currently overloaded", true);
                }
                throw new AiProviderException("AI_PROVIDER_ERROR", "AI service is temporarily unavailable", statusCode == 504);
            } catch (ResourceAccessException ex) {
                long attemptElapsedMs = elapsedMillis(attemptStartNanos);
                long totalElapsedMs = elapsedMillis(totalStartNanos);
                Throwable root = findRootCause(ex);
                String rootCauseClass = root != null ? root.getClass().getSimpleName() : ex.getClass().getSimpleName();
                ResourceFailureKind failureKind = classifyResourceFailure(ex, attemptElapsedMs, effectiveTimeoutMs);

                if (failureKind == ResourceFailureKind.HTTP_TIMEOUT) {
                    log.warn(
                        "Gemini API HTTP_TIMEOUT [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}, totalElapsedMs={}, rootCause={}, detail={}]",
                        model, role, mode, attempt + 1, attemptElapsedMs, totalElapsedMs, rootCauseClass, ex.getMessage()
                    );
                    throw new AiProviderException("AI_TIMEOUT", "AI request timed out", true, ex);
                }

                if (failureKind == ResourceFailureKind.EARLY_REQUEST_CANCELLED) {
                    if (earlyCancelRetries < MAX_EARLY_CANCEL_RETRIES && networkRetries < maxNetworkRetries) {
                        earlyCancelRetries++;
                        networkRetries++;
                        long backoffMs = computeBackoffWithJitterMs(attempt);
                        log.warn(
                            "Gemini API EARLY_REQUEST_CANCELLED, retrying once [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}, backoffMs={}, rootCause={}, detail={}]",
                            model, role, mode, attempt + 1, attemptElapsedMs, backoffMs, rootCauseClass, ex.getMessage()
                        );
                        sleeper.accept(backoffMs);
                        continue;
                    }
                    log.warn(
                        "Gemini API EARLY_REQUEST_CANCELLED [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}, totalElapsedMs={}, rootCause={}, detail={}]",
                        model, role, mode, attempt + 1, attemptElapsedMs, totalElapsedMs, rootCauseClass, ex.getMessage()
                    );
                    throw new AiProviderException("AI_PROVIDER_ERROR", "Gemini request was cancelled early", ex);
                }

                if (networkRetries < maxNetworkRetries) {
                    networkRetries++;
                    long backoffMs = computeBackoffWithJitterMs(attempt);
                    log.warn(
                        "Gemini API NETWORK_ERROR, retrying [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}, backoffMs={}, rootCause={}, detail={}]",
                        model, role, mode, attempt + 1, attemptElapsedMs, backoffMs, rootCauseClass, ex.getMessage()
                    );
                    sleeper.accept(backoffMs);
                    continue;
                }
                log.warn(
                    "Gemini API NETWORK_ERROR [model={}, role={}, mode={}, attempt={}, attemptElapsedMs={}, totalElapsedMs={}, rootCause={}, detail={}]",
                    model, role, mode, attempt + 1, attemptElapsedMs, totalElapsedMs, rootCauseClass, ex.getMessage()
                );
                throw new AiProviderException("AI_PROVIDER_ERROR", "Unable to reach AI service", ex);
            }
        }

        throw new AiProviderException("AI_PROVIDER_ERROR", "AI service is temporarily unavailable");
    }

    private static List<Map<String, Object>> buildContents(List<AiChatHistoryItem> history, String userPrompt) {
        java.util.ArrayList<Map<String, Object>> contents = new java.util.ArrayList<>();
        if (history != null) {
            for (AiChatHistoryItem item : history) {
                if (item == null || item.getContent() == null || item.getContent().isBlank()) {
                    continue;
                }
                String role = "assistant".equalsIgnoreCase(item.getRole() != null ? item.getRole().trim() : "")
                    ? "model"
                    : "user";
                contents.add(Map.of(
                    "role", role,
                    "parts", List.of(Map.of("text", item.getContent().trim()))
                ));
            }
        }
        contents.add(Map.of(
            "role", "user",
            "parts", List.of(Map.of("text", userPrompt))
        ));
        return contents;
    }

    private static String resolveFallbackModel(GeminiProperties properties) {
        String primary = properties.getModel();
        String fallback = properties.getFallbackModel();
        if (fallback == null || fallback.isBlank()) {
            return null;
        }
        String trimmedFallback = fallback.trim();
        if (primary != null && trimmedFallback.equalsIgnoreCase(primary.trim())) {
            return null;
        }
        return trimmedFallback;
    }

    private long computeBackoffWithJitterMs(int attempt) {
        long exponential = BASE_BACKOFF_MS * (1L << attempt);
        long jitter = ThreadLocalRandom.current().nextLong(0, MAX_JITTER_MS + 1L);
        return exponential + jitter;
    }

    private static Long parseRetryAfterMs(HttpHeaders headers) {
        if (headers == null) {
            return null;
        }
        String raw = headers.getFirst(HttpHeaders.RETRY_AFTER);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            long seconds = Long.parseLong(raw.trim());
            return seconds > 0 ? seconds * 1000L : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static void defaultSleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AiProviderException("AI_PROVIDER_ERROR", "AI request interrupted while waiting to retry", ex);
        }
    }

    private String extractCandidateText(String responseBody, boolean jsonResponse) {
        if (responseBody == null || responseBody.isBlank()) {
            throw new AiProviderException("AI_INVALID_RESPONSE", "Empty response from AI provider");
        }
        try {
            JsonNode root = objectMapper.readTree(responseBody);
            JsonNode textNode = root.path("candidates").path(0).path("content").path("parts").path(0).path("text");
            if (textNode.isMissingNode() || textNode.asText().isBlank()) {
                throw new AiProviderException("AI_INVALID_RESPONSE", "Missing candidate text in AI response");
            }
            String text = textNode.asText();
            return jsonResponse ? stripCodeFences(text) : text.trim();
        } catch (JacksonException ex) {
            throw new AiProviderException("AI_INVALID_RESPONSE", "Invalid JSON envelope from AI provider", ex);
        }
    }

    private static String stripCodeFences(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline != -1) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
        }
        return trimmed.trim();
    }

    private long elapsedMillis(long startNanos) {
        return Math.max(0L, (nanoClock.getAsLong() - startNanos) / 1_000_000L);
    }

    private ResourceFailureKind classifyResourceFailure(
        ResourceAccessException ex,
        long attemptElapsedMs,
        int effectiveTimeoutMs
    ) {
        boolean hasExplicitTimeout = false;
        boolean hasRequestCancelled = false;

        Throwable current = ex;
        while (current != null) {
            if (current instanceof HttpTimeoutException || current instanceof SocketTimeoutException) {
                hasExplicitTimeout = true;
                break;
            }
            String msg = current.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.ROOT);
                if (lower.contains("timed out")) {
                    hasExplicitTimeout = true;
                    break;
                }
                if (lower.contains("request cancelled")) {
                    hasRequestCancelled = true;
                }
            }
            current = current.getCause();
        }

        if (hasExplicitTimeout) {
            return ResourceFailureKind.HTTP_TIMEOUT;
        }
        if (hasRequestCancelled) {
            long thresholdMs = Math.max(1000L, (long) (effectiveTimeoutMs * TIMEOUT_ELAPSED_RATIO));
            return attemptElapsedMs >= thresholdMs
                ? ResourceFailureKind.HTTP_TIMEOUT
                : ResourceFailureKind.EARLY_REQUEST_CANCELLED;
        }
        return ResourceFailureKind.NETWORK_ERROR;
    }

    private static Throwable findRootCause(Throwable ex) {
        Throwable current = ex;
        while (current != null && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private enum ResourceFailureKind {
        HTTP_TIMEOUT,
        EARLY_REQUEST_CANCELLED,
        NETWORK_ERROR
    }

    private String toJsonSafe(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new AiProviderException("AI_SERIALIZATION_ERROR", "Failed to serialize AI context", ex);
        }
    }
}
