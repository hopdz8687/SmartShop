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
    private String model = "gemini-2.5-flash";
    private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
    private int timeoutMs = 10000;
    private int maxContextProducts = 8;

    @Override
    public String toString() {
        return "GeminiProperties{model='" + model + "', baseUrl='" + baseUrl
            + "', timeoutMs=" + timeoutMs + ", maxContextProducts=" + maxContextProducts + "}";
    }
}
