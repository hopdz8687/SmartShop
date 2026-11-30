package com.smartshop.modules.ai;

import com.smartshop.modules.ai.client.GeminiRestClient;
import com.smartshop.modules.ai.config.GeminiProperties;
import com.smartshop.modules.ai.dto.AiAdviceResult;
import com.smartshop.modules.ai.dto.AiCatalogProductContext;
import com.smartshop.modules.ai.dto.AiChatHistoryItem;
import com.smartshop.modules.ai.dto.AiSearchCriteria;
import com.smartshop.modules.ai.exception.AiProviderException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.HttpTimeoutException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiRestClientTest {

    private static final String PRIMARY_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent";
    private static final String FALLBACK_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";

    private GeminiProperties properties;
    private MockRestServiceServer mockServer;
    private GeminiRestClient client;
    private List<Long> recordedSleeps;

    @BeforeEach
    void setUp() {
        properties = new GeminiProperties();
        properties.setApiKey("test-secret-key-not-logged");
        properties.setModel("gemini-3.5-flash-lite");
        properties.setFallbackModel("gemini-3.8-flash");
        properties.setBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        properties.setTimeoutMs(5000);
        properties.setPrimaryTimeoutMs(5000);
        properties.setFallbackTimeoutMs(5000);
        properties.setMaxContextProducts(8);

        recordedSleeps = new ArrayList<>();
        RestClient.Builder builder = RestClient.builder()
            .baseUrl(properties.getBaseUrl());
        mockServer = MockRestServiceServer.bindTo(builder).build();
        client = new GeminiRestClient(properties, builder.build(), recordedSleeps::add);
    }

    @Test
    void extractSearchCriteria_throwsWhenApiKeyMissingWithoutFallback() {
        properties.setApiKey("");

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of("Thời trang")))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_API_KEY_MISSING");
    }

    @Test
    void extractSearchCriteria_primarySuccess_doesNotCallFallback() {
        String geminiEnvelope = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "{\\"keyword\\": \\"áo thun\\", \\"categoryName\\": \\"Thời trang\\", \\"minPrice\\": 100000, \\"maxPrice\\": 300000, \\"sort\\": \\"price_asc\\", \\"outOfScope\\": false, \\"comparisonRequested\\": false}"
                  }]
                }
              }]
            }
            """;

        mockServer.expect(requestTo(PRIMARY_URL))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("x-goog-api-key", "test-secret-key-not-logged"))
            .andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
            .andExpect(jsonPath("$.generationConfig.thinkingConfig.thinkingLevel").value("LOW"))
            .andRespond(withSuccess(geminiEnvelope, MediaType.APPLICATION_JSON));

        AiSearchCriteria criteria = client.extractSearchCriteria("Tìm áo thun dưới 300k", List.of("Thời trang"));

        assertThat(criteria.getKeyword()).isEqualTo("áo thun");
        assertThat(criteria.getCategoryName()).isEqualTo("Thời trang");
        assertThat(criteria.getMinPrice()).isEqualByComparingTo("100000");
        assertThat(criteria.getMaxPrice()).isEqualByComparingTo("300000");
        assertThat(criteria.getSort()).isEqualTo("price_asc");
        assertThat(criteria.isOutOfScope()).isFalse();
        assertThat(recordedSleeps).isEmpty();
        mockServer.verify();
    }

    @Test
    void generateShoppingAdvice_parsesAdviceAndRecommendedIds() {
        String geminiEnvelope = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "```json\\n{\\"reply\\": \\"Áo thun A giá tốt hơn.\\", \\"recommendedProductIds\\": [10, 20]}\\n```"
                  }]
                }
              }]
            }
            """;

        mockServer.expect(requestTo(PRIMARY_URL))
            .andExpect(method(HttpMethod.POST))
            .andExpect(jsonPath("$.generationConfig.thinkingConfig.thinkingLevel").value("LOW"))
            .andRespond(withSuccess(geminiEnvelope, MediaType.APPLICATION_JSON));

        AiCatalogProductContext ctx = AiCatalogProductContext.builder()
            .id(10L)
            .name("Áo thun A")
            .minPrice(new BigDecimal("150000"))
            .maxPrice(new BigDecimal("150000"))
            .totalStock(5)
            .build();

        AiAdviceResult result = client.generateShoppingAdvice("So sánh áo thun", List.of(ctx), true);

        assertThat(result.getReply()).isEqualTo("Áo thun A giá tốt hơn.");
        assertThat(result.getRecommendedProductIds()).containsExactly(10L, 20L);
        mockServer.verify();
    }

    @Test
    void generateGeneralConversationReply_sendsPlainTextAndSupportsFallbackOn503() {
        String fallbackEnvelope = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "Chào bạn! Mình là Hợp AI, luôn sẵn sàng trò chuyện cùng bạn."
                  }]
                }
              }]
            }
            """;

        mockServer.expect(requestTo(PRIMARY_URL))
            .andExpect(jsonPath("$.generationConfig.responseMimeType").doesNotExist())
            .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(FALLBACK_URL))
            .andExpect(jsonPath("$.generationConfig.responseMimeType").doesNotExist())
            .andExpect(jsonPath("$.generationConfig.thinkingConfig.thinkingLevel").value("LOW"))
            .andRespond(withSuccess(fallbackEnvelope, MediaType.APPLICATION_JSON));

        String reply = client.generateGeneralConversationReply("Xin chào Hợp AI");

        assertThat(reply).isEqualTo("Chào bạn! Mình là Hợp AI, luôn sẵn sàng trò chuyện cùng bạn.");
        assertThat(recordedSleeps).isEmpty();
        mockServer.verify();
    }

    @Test
    void generateWithHistory_buildsMultiTurnContentsForGeneralAndShopping() {
        List<AiChatHistoryItem> history = List.of(
            new AiChatHistoryItem("user", "Mình đang tìm tai nghe"),
            new AiChatHistoryItem("assistant", "Bạn có ngân sách bao nhiêu?")
        );

        String textEnvelope = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "Chắc chắn rồi, mình sẽ giải thích ngắn gọn hơn nhé."
                  }]
                }
              }]
            }
            """;

        mockServer.expect(requestTo(PRIMARY_URL))
            .andExpect(jsonPath("$.contents[0].role").value("user"))
            .andExpect(jsonPath("$.contents[0].parts[0].text").value("Mình đang tìm tai nghe"))
            .andExpect(jsonPath("$.contents[1].role").value("model"))
            .andExpect(jsonPath("$.contents[1].parts[0].text").value("Bạn có ngân sách bao nhiêu?"))
            .andExpect(jsonPath("$.contents[2].role").value("user"))
            .andRespond(withSuccess(textEnvelope, MediaType.APPLICATION_JSON));

        String reply = client.generateGeneralConversationReply("Giải thích ngắn hơn nhé", history);
        assertThat(reply).contains("giải thích ngắn gọn hơn");
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_switchesToFallbackOn503_504_andHttpTimeout() {
        String fallbackJson = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "{\\"keyword\\": \\"tai nghe\\", \\"sort\\": \\"newest\\", \\"outOfScope\\": false}"
                  }]
                }
              }]
            }
            """;

        // 1. Primary 503 -> switches immediately to Fallback
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(FALLBACK_URL)).andRespond(withSuccess(fallbackJson, MediaType.APPLICATION_JSON));

        AiSearchCriteria from503 = client.extractSearchCriteria("tai nghe", List.of());
        assertThat(from503.getKeyword()).isEqualTo("tai nghe");
        assertThat(recordedSleeps).isEmpty();
        mockServer.verify();

        // 2. Primary 504 -> switches immediately to Fallback
        mockServer.reset();
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.GATEWAY_TIMEOUT));
        mockServer.expect(requestTo(FALLBACK_URL)).andRespond(withSuccess(fallbackJson, MediaType.APPLICATION_JSON));

        AiSearchCriteria from504 = client.extractSearchCriteria("tai nghe", List.of());
        assertThat(from504.getKeyword()).isEqualTo("tai nghe");
        assertThat(recordedSleeps).isEmpty();
        mockServer.verify();

        // 3. Primary HTTP_TIMEOUT -> switches immediately to Fallback
        mockServer.reset();
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(request -> {
            throw new ResourceAccessException("Timeout", new HttpTimeoutException("request timed out"));
        });
        mockServer.expect(requestTo(FALLBACK_URL)).andRespond(withSuccess(fallbackJson, MediaType.APPLICATION_JSON));

        AiSearchCriteria fromTimeout = client.extractSearchCriteria("tai nghe", List.of());
        assertThat(fromTimeout.getKeyword()).isEqualTo("tai nghe");
        assertThat(recordedSleeps).isEmpty();
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_doesNotFallbackOn400_401_403_429_orInvalidResponse() {
        // 400 Bad Request
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_PROVIDER_ERROR");
        mockServer.verify();

        // 401 Unauthorized
        mockServer.reset();
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));
        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_AUTH_ERROR");
        mockServer.verify();

        // 403 Forbidden
        mockServer.reset();
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_AUTH_ERROR");
        mockServer.verify();

        // 429 Quota Exceeded
        mockServer.reset();
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_QUOTA_EXCEEDED");
        mockServer.verify();

        // Invalid JSON response
        mockServer.reset();
        String invalidEnvelope = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "not valid json"
                  }]
                }
              }]
            }
            """;
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withSuccess(invalidEnvelope, MediaType.APPLICATION_JSON));
        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_INVALID_RESPONSE");
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_whenBothPrimaryAndFallbackFail_throwsFinalError() {
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(FALLBACK_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(FALLBACK_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_OVERLOADED");

        assertThat(recordedSleeps).hasSize(1);
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_whenFallbackBlankOrSameAsPrimary_skipsFallbackAndRetriesPrimary() {
        properties.setFallbackModel("");
        String successEnvelope = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "{\\"keyword\\": \\"tai nghe\\", \\"sort\\": \\"newest\\", \\"outOfScope\\": false}"
                  }]
                }
              }]
            }
            """;

        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withSuccess(successEnvelope, MediaType.APPLICATION_JSON));

        AiSearchCriteria criteria = client.extractSearchCriteria("tai nghe", List.of());

        assertThat(criteria.getKeyword()).isEqualTo("tai nghe");
        assertThat(recordedSleeps).hasSize(2);
        mockServer.verify();

        // Same model as primary -> also skips fallback
        recordedSleeps.clear();
        mockServer.reset();
        properties.setFallbackModel("gemini-3.5-flash-lite");
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(PRIMARY_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_OVERLOADED");

        assertThat(recordedSleeps).hasSize(2);
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_honorsShortRetryAfterOn429Once() {
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.RETRY_AFTER, "1");

        String successEnvelope = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "{\\"keyword\\": \\"giày\\", \\"sort\\": \\"newest\\", \\"outOfScope\\": false}"
                  }]
                }
              }]
            }
            """;

        mockServer.expect(requestTo(PRIMARY_URL))
            .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(headers));
        mockServer.expect(requestTo(PRIMARY_URL))
            .andRespond(withSuccess(successEnvelope, MediaType.APPLICATION_JSON));

        AiSearchCriteria criteria = client.extractSearchCriteria("giày", List.of());

        assertThat(criteria.getKeyword()).isEqualTo("giày");
        assertThat(recordedSleeps).containsExactly(1000L);
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_earlyRequestCancelledRetriesOnceAndLateRequestCancelledMapsToTimeout() {
        String successEnvelope = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "{\\"keyword\\": \\"tai nghe\\", \\"sort\\": \\"newest\\", \\"outOfScope\\": false}"
                  }]
                }
              }]
            }
            """;

        // Fast clock -> EARLY_REQUEST_CANCELLED -> retries once on primary and succeeds
        mockServer.expect(requestTo(PRIMARY_URL))
            .andRespond(request -> {
                throw new ResourceAccessException("I/O error: Request cancelled", new IOException("Request cancelled"));
            });
        mockServer.expect(requestTo(PRIMARY_URL))
            .andRespond(withSuccess(successEnvelope, MediaType.APPLICATION_JSON));

        AiSearchCriteria criteria = client.extractSearchCriteria("tai nghe", List.of());

        assertThat(criteria.getKeyword()).isEqualTo("tai nghe");
        assertThat(recordedSleeps).hasSize(1);
        mockServer.verify();

        // Late Request cancelled (>= 90% timeoutMs) -> HTTP_TIMEOUT -> switches to fallback
        recordedSleeps.clear();
        RestClient.Builder lateBuilder = RestClient.builder().baseUrl(properties.getBaseUrl());
        MockRestServiceServer lateServer = MockRestServiceServer.bindTo(lateBuilder).build();
        long[] clockSequence = {0L, 0L, 0L, 4_800_000_000L, 4_800_000_000L, 4_900_000_000L};
        int[] idx = {0};
        GeminiRestClient lateClient = new GeminiRestClient(
            properties,
            lateBuilder.build(),
            recordedSleeps::add,
            () -> clockSequence[Math.min(idx[0]++, clockSequence.length - 1)]
        );

        lateServer.expect(requestTo(PRIMARY_URL))
            .andRespond(request -> {
                throw new ResourceAccessException("I/O error: Request cancelled", new IOException("Request cancelled"));
            });
        lateServer.expect(requestTo(FALLBACK_URL))
            .andRespond(withSuccess(successEnvelope, MediaType.APPLICATION_JSON));

        AiSearchCriteria fallbackCriteria = lateClient.extractSearchCriteria("tai nghe", List.of());
        assertThat(fallbackCriteria.getKeyword()).isEqualTo("tai nghe");
        assertThat(recordedSleeps).isEmpty();
        lateServer.verify();
    }
}
