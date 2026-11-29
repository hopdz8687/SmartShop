package com.smartshop.modules.ai;

import com.smartshop.modules.ai.client.GeminiRestClient;
import com.smartshop.modules.ai.config.GeminiProperties;
import com.smartshop.modules.ai.dto.AiAdviceResult;
import com.smartshop.modules.ai.dto.AiCatalogProductContext;
import com.smartshop.modules.ai.dto.AiSearchCriteria;
import com.smartshop.modules.ai.exception.AiProviderException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.net.http.HttpTimeoutException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiRestClientTest {

    private GeminiProperties properties;
    private MockRestServiceServer mockServer;
    private GeminiRestClient client;

    @BeforeEach
    void setUp() {
        properties = new GeminiProperties();
        properties.setApiKey("test-secret-key-not-logged");
        properties.setModel("gemini-3.8-flash");
        properties.setBaseUrl("https://generativelanguage.googleapis.com/v1beta");
        properties.setTimeoutMs(5000);
        properties.setMaxContextProducts(8);

        RestClient.Builder builder = RestClient.builder()
            .baseUrl(properties.getBaseUrl());
        mockServer = MockRestServiceServer.bindTo(builder).build();
        client = new GeminiRestClient(properties, builder.build());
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
    void extractSearchCriteria_parsesStructuredJsonResponse() {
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

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("x-goog-api-key", "test-secret-key-not-logged"))
            .andRespond(withSuccess(geminiEnvelope, MediaType.APPLICATION_JSON));

        AiSearchCriteria criteria = client.extractSearchCriteria("Tìm áo thun dưới 300k", List.of("Thời trang"));

        assertThat(criteria.getKeyword()).isEqualTo("áo thun");
        assertThat(criteria.getCategoryName()).isEqualTo("Thời trang");
        assertThat(criteria.getMinPrice()).isEqualByComparingTo("100000");
        assertThat(criteria.getMaxPrice()).isEqualByComparingTo("300000");
        assertThat(criteria.getSort()).isEqualTo("price_asc");
        assertThat(criteria.isOutOfScope()).isFalse();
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

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
            .andExpect(method(HttpMethod.POST))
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
    void extractSearchCriteria_maps429ToQuotaExceeded() {
        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_QUOTA_EXCEEDED");
    }

    @Test
    void extractSearchCriteria_maps500ToProviderError() {
        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_PROVIDER_ERROR");
    }

    @Test
    void extractSearchCriteria_mapsTimeoutExceptionToAiTimeout() {
        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
            .andExpect(method(HttpMethod.POST))
            .andRespond(request -> {
                throw new ResourceAccessException("Timeout", new HttpTimeoutException("request timed out"));
            });

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_TIMEOUT");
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

        mockServer.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent"))
            .andExpect(method(HttpMethod.POST))
            .andRespond(withSuccess(invalidEnvelope, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.extractSearchCriteria("áo thun", List.of()))
            .isInstanceOf(AiProviderException.class)
            .extracting("errorCode")
            .isEqualTo("AI_INVALID_RESPONSE");
    }
}
