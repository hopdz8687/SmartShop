package com.smartshop.modules.media.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.media.cleanup")
@Getter
@Setter
public class MediaCleanupProperties {

    private boolean enabled = true;
    private long cleanupFixedDelayMs = 300_000L;
    private long outboxFixedDelayMs = 30_000L;
    private long reconcileFixedDelayMs = 3_600_000L;
    private int batchSize = 100;
    private int outboxLeaseMinutes = 5;
    private int outboxMaxRetries = 10;
    private int deleteGraceMinutes = 60;
    private int reconcileMinAgeHours = 24;
    private int reconcileMaxKeysPerPage = 500;
    private boolean reconcileDryRun = true;
}
