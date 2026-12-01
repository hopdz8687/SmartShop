package com.smartshop.modules.media.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.media.r2")
@Getter
@Setter
public class MediaR2Properties {

    private boolean enabled = false;
    private String accountId = "";
    private String accessKeyId = "";
    private String secretAccessKey = "";
    private String publicBucket = "";
    private String privateBucket = "";
    private String publicBaseUrl = "";
    private String endpoint = "";
    private String region = "auto";
    private int uploadTimeoutSeconds = 300;
    private int signedUrlTtlSeconds = 300;

    @Override
    public String toString() {
        return "MediaR2Properties{enabled=" + enabled
            + ", accountIdPresent=" + (accountId != null && !accountId.isBlank())
            + ", publicBucket='" + publicBucket + "'"
            + ", privateBucket='" + privateBucket + "'"
            + ", publicBaseUrl='" + publicBaseUrl + "'"
            + ", endpoint='" + endpoint + "'"
            + ", region='" + region + "'"
            + ", uploadTimeoutSeconds=" + uploadTimeoutSeconds
            + ", signedUrlTtlSeconds=" + signedUrlTtlSeconds + "}";
    }
}
