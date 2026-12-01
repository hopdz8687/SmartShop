package com.smartshop.modules.media.job;

import com.smartshop.modules.media.service.MediaCleanupService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.media.cleanup.enabled", havingValue = "true", matchIfMissing = true)
public class MediaCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(MediaCleanupJob.class);

    private final MediaCleanupService cleanupService;

    public MediaCleanupJob(MediaCleanupService cleanupService) {
        this.cleanupService = cleanupService;
    }

    @Scheduled(fixedDelayString = "${app.media.cleanup.cleanup-fixed-delay-ms:300000}")
    public void runCleanup() {
        try {
            cleanupService.cleanupExpiredMedia();
        } catch (RuntimeException ex) {
            log.error("MediaCleanupJob execution failed", ex);
        }
    }
}
