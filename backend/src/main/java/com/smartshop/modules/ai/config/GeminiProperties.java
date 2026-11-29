package com.smartshop.modules.ai.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.ai.gemini")
@Getter
@Setter
public class GeminiProperties {

    private String apiKey = "";
    private String model = "gemini-3.8-flash";
    private String fallbackModel = "gemini-3.5-flash-lite";
    private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
    private int timeoutMs = 30000;
    private int primaryTimeoutMs = 12000;
    private int fallbackTimeoutMs = 15000;
    private int maxContextProducts = 8;

    @Override
    public String toString() {
        return "GeminiProperties{model='" + model + "', fallbackModel='" + fallbackModel
            + "', baseUrl='" + baseUrl + "', timeoutMs=" + timeoutMs
            + ", primaryTimeoutMs=" + primaryTimeoutMs + ", fallbackTimeoutMs=" + fallbackTimeoutMs
            + ", maxContextProducts=" + maxContextProducts + "}";
    }
}
