package com.smartshop.modules.media.job;

import com.smartshop.modules.media.service.MediaDeleteOutboxService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.media.cleanup.enabled", havingValue = "true", matchIfMissing = true)
public class MediaDeleteOutboxJob {

    private static final Logger log = LoggerFactory.getLogger(MediaDeleteOutboxJob.class);

    private final MediaDeleteOutboxService outboxService;

    public MediaDeleteOutboxJob(MediaDeleteOutboxService outboxService) {
        this.outboxService = outboxService;
    }

    @Scheduled(fixedDelayString = "${app.media.cleanup.outbox-fixed-delay-ms:30000}")
    public void runOutboxWorker() {
        try {
            outboxService.processOutboxBatch();
        } catch (RuntimeException ex) {
            log.error("MediaDeleteOutboxJob execution failed", ex);
        }
    }
}
