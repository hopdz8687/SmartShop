package com.smartshop.modules.user.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.auth.email-verification")
@Getter
@Setter
public class EmailVerificationProperties {

    private boolean enabled = false;
    private String from = "no-reply@smartshop.local";
    private String frontendBaseUrl = "http://localhost:5173";
    private long expireMinutes = 30;
    private long cooldownSeconds = 60;
    private int maxRequestsPerHour = 5;
}
