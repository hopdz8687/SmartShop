package com.smartshop.modules.media.job;

import com.smartshop.modules.media.config.MediaR2Properties;
import com.smartshop.modules.media.service.MediaBucketReconciliationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.media.cleanup.enabled", havingValue = "true", matchIfMissing = true)
public class MediaReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(MediaReconciliationJob.class);

    private final MediaBucketReconciliationService reconciliationService;
    private final MediaR2Properties r2Properties;

    public MediaReconciliationJob(
        MediaBucketReconciliationService reconciliationService,
        MediaR2Properties r2Properties
    ) {
        this.reconciliationService = reconciliationService;
        this.r2Properties = r2Properties;
    }

    @Scheduled(fixedDelayString = "${app.media.cleanup.reconcile-fixed-delay-ms:3600000}")
    public void runReconciliation() {
        if (!r2Properties.isEnabled()) {
            return;
        }
        try {
            reconciliationService.reconcileAllBuckets();
        } catch (RuntimeException ex) {
            log.error("MediaReconciliationJob execution failed", ex);
        }
    }
}
