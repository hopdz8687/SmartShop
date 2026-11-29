package com.smartshop.modules.ai;

import com.smartshop.modules.ai.client.GeminiRestClient;
import com.smartshop.modules.ai.config.GeminiProperties;
import com.smartshop.modules.ai.dto.AiAdviceResult;
import com.smartshop.modules.ai.dto.AiCatalogProductContext;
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

    private static final String GEMINI_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent";

    private GeminiProperties properties;
    private MockRestServiceServer mockServer;
    private GeminiRestClient client;
    private List<Long> recordedSleeps;

    @BeforeEach
    void setUp() {
        properties = new GeminiProperties();
        properties.setApiKey("test-secret-key-not-logged");
        properties.setModel("gemini-3.8-flash");
        properties.setBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        properties.setTimeoutMs(5000);
        properties.setMaxContextProducts(8);

        recordedSleeps = new ArrayList<>();
        RestClient.Builder builder = RestClient.builder()
            .baseUrl(properties.getBaseUrl());
        mockServer = MockRestServiceServer.bindTo(builder).build();
        client = new GeminiRestClient(properties, builder.build(), recordedSleeps::add);
    }

    @Test
    void extractSearchCriteria_throwsWhenApiKeyMissing() {
        properties.setApiKey("");

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of("Thời trang")))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_API_KEY_MISSING");
    }

    @Test
    void extractSearchCriteria_sendsLowThinkingLevelAndParsesStructuredJson() {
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

        mockServer.expect(requestTo(GEMINI_URL))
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

        mockServer.expect(requestTo(GEMINI_URL))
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
    void generateGeneralConversationReply_sendsPlainTextRequestAndPreservesMarkdown() {
        String geminiEnvelope = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "OOP gồm 4 tính chất chính:\\n```java\\nclass Dog {}\\n```"
                  }]
                }
              }]
            }
            """;

        mockServer.expect(requestTo(GEMINI_URL))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("x-goog-api-key", "test-secret-key-not-logged"))
            .andExpect(jsonPath("$.generationConfig.thinkingConfig.thinkingLevel").value("LOW"))
            .andExpect(jsonPath("$.generationConfig.responseMimeType").doesNotExist())
            .andRespond(withSuccess(geminiEnvelope, MediaType.APPLICATION_JSON));

        String reply = client.generateGeneralConversationReply("Mình đang học Java, giải thích OOP giúp mình.");

        assertThat(reply).contains("OOP gồm 4 tính chất chính:");
        assertThat(reply).contains("```java");
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_retries503WithBackoffAndSucceeds() {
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

        mockServer.expect(requestTo(GEMINI_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(GEMINI_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(GEMINI_URL)).andRespond(withSuccess(successEnvelope, MediaType.APPLICATION_JSON));

        AiSearchCriteria criteria = client.extractSearchCriteria("tai nghe", List.of());

        assertThat(criteria.getKeyword()).isEqualTo("tai nghe");
        assertThat(recordedSleeps).hasSize(2);
        assertThat(recordedSleeps.get(0)).isBetween(600L, 900L);
        assertThat(recordedSleeps.get(1)).isBetween(1200L, 1500L);
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_mapsExhausted503ToAiOverloaded() {
        mockServer.expect(requestTo(GEMINI_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(GEMINI_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        mockServer.expect(requestTo(GEMINI_URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_OVERLOADED");

        assertThat(recordedSleeps).hasSize(2);
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_retries502And504ThenMapsToProviderError() {
        mockServer.expect(requestTo(GEMINI_URL)).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        mockServer.expect(requestTo(GEMINI_URL)).andRespond(withStatus(HttpStatus.GATEWAY_TIMEOUT));
        mockServer.expect(requestTo(GEMINI_URL)).andRespond(withStatus(HttpStatus.GATEWAY_TIMEOUT));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_PROVIDER_ERROR");

        assertThat(recordedSleeps).hasSize(2);
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_retriesTransientNetworkErrorAndSucceeds() {
        String successEnvelope = """
            {
              "candidates": [{
                "content": {
                  "parts": [{
                    "text": "{\\"keyword\\": \\"balo\\", \\"sort\\": \\"newest\\", \\"outOfScope\\": false}"
                  }]
                }
              }]
            }
            """;

        mockServer.expect(requestTo(GEMINI_URL)).andRespond(request -> {
            throw new ResourceAccessException("Connection reset", new IOException("Connection reset"));
        });
        mockServer.expect(requestTo(GEMINI_URL)).andRespond(withSuccess(successEnvelope, MediaType.APPLICATION_JSON));

        AiSearchCriteria criteria = client.extractSearchCriteria("balo", List.of());

        assertThat(criteria.getKeyword()).isEqualTo("balo");
        assertThat(recordedSleeps).hasSize(1);
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_maps429WithoutRetryAfterToQuotaExceededImmediately() {
        mockServer.expect(requestTo(GEMINI_URL))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_QUOTA_EXCEEDED");

        assertThat(recordedSleeps).isEmpty();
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

        mockServer.expect(requestTo(GEMINI_URL))
            .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(headers));
        mockServer.expect(requestTo(GEMINI_URL))
            .andRespond(withSuccess(successEnvelope, MediaType.APPLICATION_JSON));

        AiSearchCriteria criteria = client.extractSearchCriteria("giày", List.of());

        assertThat(criteria.getKeyword()).isEqualTo("giày");
        assertThat(recordedSleeps).containsExactly(1000L);
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_doesNotRetry429ContinuouslyWhenRetryStillFailsOrHeaderTooLarge() {
        HttpHeaders shortHeaders = new HttpHeaders();
        shortHeaders.add(HttpHeaders.RETRY_AFTER, "2");

        mockServer.expect(requestTo(GEMINI_URL))
            .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(shortHeaders));
        mockServer.expect(requestTo(GEMINI_URL))
            .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(shortHeaders));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_QUOTA_EXCEEDED");

        assertThat(recordedSleeps).containsExactly(2000L);
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_maps500ToProviderErrorWithoutRetry() {
        mockServer.expect(requestTo(GEMINI_URL))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_PROVIDER_ERROR");

        assertThat(recordedSleeps).isEmpty();
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_mapsTimeoutAndLateRequestCancelledToAiTimeoutWithoutRetry() {
        mockServer.expect(requestTo(GEMINI_URL))
            .andExpect(method(HttpMethod.POST))
            .andRespond(request -> {
                throw new ResourceAccessException("Timeout", new HttpTimeoutException("request timed out"));
            });

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_TIMEOUT");

        assertThat(recordedSleeps).isEmpty();

        // Simulate "Request cancelled" occurring near timeoutMs (4800ms >= 90% of 5000ms) -> HTTP_TIMEOUT, no retry
        RestClient.Builder lateBuilder = RestClient.builder().baseUrl(properties.getBaseUrl());
        MockRestServiceServer lateServer = MockRestServiceServer.bindTo(lateBuilder).build();
        long[] clockSequence = {0L, 0L, 4_800_000_000L};
        int[] idx = {0};
        GeminiRestClient lateClient = new GeminiRestClient(
            properties,
            lateBuilder.build(),
            recordedSleeps::add,
            () -> clockSequence[Math.min(idx[0]++, clockSequence.length - 1)]
        );

        lateServer.expect(requestTo(GEMINI_URL))
            .andRespond(request -> {
                throw new ResourceAccessException("I/O error: Request cancelled", new IOException("Request cancelled"));
            });

        assertThatThrownBy(() -> lateClient.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_TIMEOUT");

        assertThat(recordedSleeps).isEmpty();
        lateServer.verify();
    }

    @Test
    void extractSearchCriteria_earlyRequestCancelledRetriesOnceAndSucceedsOrThrowsProviderError() {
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

        // Fast clock (< 100ms elapsed) -> EARLY_REQUEST_CANCELLED -> retries once and succeeds
        mockServer.expect(requestTo(GEMINI_URL))
            .andRespond(request -> {
                throw new ResourceAccessException("I/O error: Request cancelled", new IOException("Request cancelled"));
            });
        mockServer.expect(requestTo(GEMINI_URL))
            .andRespond(withSuccess(successEnvelope, MediaType.APPLICATION_JSON));

        AiSearchCriteria criteria = client.extractSearchCriteria("tai nghe", List.of());

        assertThat(criteria.getKeyword()).isEqualTo("tai nghe");
        assertThat(recordedSleeps).hasSize(1);
        mockServer.verify();

        // If retry also gets cancelled early, stop after 1 retry and throw AI_PROVIDER_ERROR (not AI_TIMEOUT)
        recordedSleeps.clear();
        mockServer.reset();
        mockServer.expect(requestTo(GEMINI_URL))
            .andRespond(request -> {
                throw new ResourceAccessException("I/O error: Request cancelled", new IOException("Request cancelled"));
            });
        mockServer.expect(requestTo(GEMINI_URL))
            .andRespond(request -> {
                throw new ResourceAccessException("I/O error: Request cancelled", new IOException("Request cancelled"));
            });

        assertThatThrownBy(() -> client.extractSearchCriteria("tai nghe", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_PROVIDER_ERROR");

        assertThat(recordedSleeps).hasSize(1);
        mockServer.verify();
    }

    @Test
    void extractSearchCriteria_throwsOnMalformedJson() {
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

        mockServer.expect(requestTo(GEMINI_URL))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withSuccess(invalidEnvelope, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_INVALID_RESPONSE");
    }
}
