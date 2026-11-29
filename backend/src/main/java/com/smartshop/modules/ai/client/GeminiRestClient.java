package com.smartshop.modules.ai.client;

import com.smartshop.modules.ai.config.GeminiProperties;
import com.smartshop.modules.ai.dto.AiAdviceResult;
import com.smartshop.modules.ai.dto.AiCatalogProductContext;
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

@Component
public class GeminiRestClient implements GeminiClient {

    private static final Logger log = LoggerFactory.getLogger(GeminiRestClient.class);

    private static final int MAX_RETRIES = 2;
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
    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final LongConsumer sleeper;

    @Autowired
    public GeminiRestClient(GeminiProperties properties) {
        this(properties, buildDefaultRestClient(properties), GeminiRestClient::defaultSleep);
    }

    public GeminiRestClient(GeminiProperties properties, RestClient restClient) {
        this(properties, restClient, GeminiRestClient::defaultSleep);
    }

    public GeminiRestClient(GeminiProperties properties, RestClient restClient, LongConsumer sleeper) {
        this.properties = properties;
        this.restClient = restClient;
        this.sleeper = sleeper != null ? sleeper : GeminiRestClient::defaultSleep;
        this.objectMapper = JsonMapper.builder()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .configure(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES, false)
            .build();
    }

    private static RestClient buildDefaultRestClient(GeminiProperties properties) {
        int timeoutMs = Math.max(1000, properties.getTimeoutMs());
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(timeoutMs))
            .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofMillis(timeoutMs));

        return RestClient.builder()
            .baseUrl(properties.getBaseUrl())
            .requestFactory(requestFactory)
            .build();
    }

    @Override
    public String generateGeneralConversationReply(String userMessage) {
        String reply = generateTextContent(HOP_AI_PERSONA_SYSTEM_PROMPT, userMessage, THINKING_LEVEL_LOW, false);
        return reply.trim();
    }

    @Override
    public AiSearchCriteria extractSearchCriteria(String userMessage, List<String> availableCategories) {
        String categoriesJson = toJsonSafe(availableCategories);
        String userPrompt = "Danh mục hiện có trên SmartShop: " + categoriesJson + "\n"
            + "Câu hỏi khách hàng: " + userMessage;

        String rawJson = generateTextContent(CRITERIA_SYSTEM_PROMPT, userPrompt, THINKING_LEVEL_LOW, true);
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
        String productsJson = toJsonSafe(products);
        String modeHint = comparisonRequested
            ? "Khách hàng đang muốn SO SÁNH các sản phẩm phù hợp nhất trong danh sách."
            : "Khách hàng đang muốn được TƯ VẤN sản phẩm phù hợp với nhu cầu.";

        String userPrompt = modeHint + "\n"
            + "Câu hỏi khách hàng: " + userMessage + "\n"
            + "Danh sách sản phẩm thực tế trong catalog SmartShop:\n" + productsJson;

        String rawJson = generateTextContent(ADVICE_SYSTEM_PROMPT, userPrompt, THINKING_LEVEL_LOW, true);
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
        boolean jsonResponse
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

        Map<String, Object> body = Map.of(
            "systemInstruction", Map.of(
                "parts", List.of(Map.of("text", systemInstruction))
            ),
            "contents", List.of(
                Map.of(
                    "role", "user",
                    "parts", List.of(Map.of("text", userPrompt))
                )
            ),
            "generationConfig", generationConfig
        );

        String path = "/models/" + properties.getModel() + ":generateContent";
        String trimmedKey = apiKey.trim();
        boolean retried429 = false;

        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            try {
                String responseBody = restClient.post()
                    .uri(path)
                    .header("x-goog-api-key", trimmedKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(String.class);

                return extractCandidateText(responseBody, jsonResponse);
            } catch (HttpClientErrorException ex) {
                HttpStatusCode status = ex.getStatusCode();
                if (status.value() == 429) {
                    Long retryAfterMs = parseRetryAfterMs(ex.getResponseHeaders());
                    if (!retried429 && retryAfterMs != null && retryAfterMs > 0 && retryAfterMs <= MAX_RETRY_AFTER_WAIT_MS) {
                        retried429 = true;
                        log.warn("Gemini API quota exceeded (429), honoring Retry-After ({} ms) once", retryAfterMs);
                        sleeper.accept(retryAfterMs);
                        continue;
                    }
                    log.warn("Gemini API quota exceeded (429)");
                    throw new AiProviderException("AI_QUOTA_EXCEEDED", "AI service quota exceeded");
                }
                if (status.value() == 401 || status.value() == 403) {
                    log.warn("Gemini API authentication/authorization error ({})", status.value());
                    throw new AiProviderException("AI_AUTH_ERROR", "AI service authentication failed");
                }
                log.warn("Gemini API client error ({}): {}", status.value(), ex.getResponseBodyAsString());
                throw new AiProviderException("AI_PROVIDER_ERROR", "AI service returned error status " + status.value());
            } catch (HttpServerErrorException ex) {
                int statusCode = ex.getStatusCode().value();
                boolean retryableServerError = statusCode == 502 || statusCode == 503 || statusCode == 504;
                if (retryableServerError && attempt < MAX_RETRIES) {
                    long backoffMs = computeBackoffWithJitterMs(attempt);
                    log.warn("Gemini API transient server error ({}), retrying in {} ms (attempt {}/{})",
                        statusCode, backoffMs, attempt + 1, MAX_RETRIES);
                    sleeper.accept(backoffMs);
                    continue;
                }
                log.warn("Gemini API server error ({}): {}", statusCode, ex.getResponseBodyAsString());
                if (statusCode == 503) {
                    throw new AiProviderException("AI_OVERLOADED", "AI service is currently overloaded");
                }
                throw new AiProviderException("AI_PROVIDER_ERROR", "AI service is temporarily unavailable");
            } catch (ResourceAccessException ex) {
                if (isTimeoutCause(ex)) {
                    log.warn("Gemini API request timed out: {}", ex.getMessage());
                    throw new AiProviderException("AI_TIMEOUT", "AI request timed out", ex);
                }
                if (attempt < MAX_RETRIES) {
                    long backoffMs = computeBackoffWithJitterMs(attempt);
                    log.warn("Gemini API transient network error, retrying in {} ms (attempt {}/{}): {}",
                        backoffMs, attempt + 1, MAX_RETRIES, ex.getMessage());
                    sleeper.accept(backoffMs);
                    continue;
                }
                log.warn("Gemini API network access error: {}", ex.getMessage());
                throw new AiProviderException("AI_PROVIDER_ERROR", "Unable to reach AI service", ex);
            }
        }

        throw new AiProviderException("AI_PROVIDER_ERROR", "AI service is temporarily unavailable");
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

    private static boolean isTimeoutCause(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof HttpTimeoutException || current instanceof SocketTimeoutException) {
                return true;
            }
            String msg = current.getMessage();
            if (msg != null) {
                String lower = msg.toLowerCase(Locale.ROOT);
                if (lower.contains("timed out") || lower.contains("request cancelled")) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    private String toJsonSafe(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new AiProviderException("AI_SERIALIZATION_ERROR", "Failed to serialize AI context", ex);
        }
    }
}
