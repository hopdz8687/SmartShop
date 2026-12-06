package com.smartshop.modules.auth.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@ConfigurationProperties(prefix = "app.auth.password-reset")
@Getter
@Setter
public class PasswordResetProperties {

    private boolean enabled = false;
    private String from = "no-reply@smartshop.local";
    private String frontendBaseUrl = "http://localhost:5173";
    private long expireMinutes = 15;
    private long cooldownSeconds = 60;
    private int maxRequestsPerHour = 5;
    private int ipMaxRequestsPerHour = 20;
    private int ipMaxTrackedEntries = 10_000;
    private List<String> trustedProxies = new ArrayList<>();
}
