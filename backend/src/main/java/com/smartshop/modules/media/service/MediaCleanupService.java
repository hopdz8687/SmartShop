package com.smartshop.modules.media.service;

import com.smartshop.modules.media.config.MediaCleanupProperties;
import com.smartshop.modules.media.config.MediaUploadProperties;
import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

@Service
public class MediaCleanupService {

    private static final Logger log = LoggerFactory.getLogger(MediaCleanupService.class);
    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final MediaFileRepository mediaFileRepository;
    private final MediaDeleteOutboxRepository outboxRepository;
    private final MediaUploadProperties uploadProperties;
    private final MediaCleanupProperties cleanupProperties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    @Autowired
    public MediaCleanupService(
        MediaFileRepository mediaFileRepository,
        MediaDeleteOutboxRepository outboxRepository,
        MediaUploadProperties uploadProperties,
        MediaCleanupProperties cleanupProperties,
        TransactionTemplate transactionTemplate
    ) {
        this(
            mediaFileRepository,
            outboxRepository,
            uploadProperties,
            cleanupProperties,
            transactionTemplate,
            Clock.system(APP_ZONE)
        );
    }

    public MediaCleanupService(
        MediaFileRepository mediaFileRepository,
        MediaDeleteOutboxRepository outboxRepository,
        MediaUploadProperties uploadProperties,
        MediaCleanupProperties cleanupProperties,
        TransactionTemplate transactionTemplate,
        Clock clock
    ) {
        this.mediaFileRepository = mediaFileRepository;
        this.outboxRepository = outboxRepository;
        this.uploadProperties = uploadProperties;
        this.cleanupProperties = cleanupProperties;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    public int cleanupExpiredMedia() {
        return cleanupExpiredMedia(clock);
    }

    public int cleanupExpiredMedia(Clock targetClock) {
        LocalDateTime now = LocalDateTime.now(targetClock);
        int batchSize = Math.max(1, cleanupProperties.getBatchSize());

        LocalDateTime uploadingCutoff = now.minusMinutes(Math.max(0, uploadProperties.getUploadingGraceMinutes()));
        int cleanedUploading = cleanupStatusBatch(MediaStatus.UPLOADING, uploadingCutoff, now, batchSize);
        int cleanedPendingAttach = cleanupStatusBatch(MediaStatus.PENDING_ATTACH, now, now, batchSize);

        int total = cleanedUploading + cleanedPendingAttach;
        if (total > 0) {
            log.info(
                "MediaCleanupService queued {} expired media record(s) (uploading={}, pendingAttach={}) at {}",
                total,
                cleanedUploading,
                cleanedPendingAttach,
                now
            );
        }
        return total;
    }

    private int cleanupStatusBatch(
        MediaStatus expectedStatus,
        LocalDateTime cutoff,
        LocalDateTime now,
        int batchSize
    ) {
        List<Long> candidateIds = mediaFileRepository.findExpiredIdsByStatus(
            expectedStatus,
            cutoff,
            PageRequest.of(0, batchSize)
        );
        int count = 0;
        for (Long mediaId : candidateIds) {
            try {
                Boolean queued = transactionTemplate.execute(status -> {
                    int updated = mediaFileRepository.markPendingDeleteIfExpired(
                        mediaId,
                        expectedStatus.name(),
                        cutoff,
                        now
                    );
                    if (updated == 0) {
                        return false;
                    }
                    if (!outboxRepository.existsByMediaId(mediaId)) {
                        MediaFile media = mediaFileRepository.findById(mediaId).orElse(null);
                        if (media != null && media.getStatus() == MediaStatus.PENDING_DELETE) {
                            outboxRepository.save(MediaDeleteOutbox.builder()
                                .media(media)
                                .visibility(media.getVisibility())
                                .storageKey(media.getStorageKey())
                                .status(MediaDeleteOutboxStatus.PENDING)
                                .retryCount(0)
                                .nextRetryAt(now)
                                .lastError("Expired in status " + expectedStatus)
                                .build());
                        }
                    }
                    return true;
                });
                if (Boolean.TRUE.equals(queued)) {
                    count++;
                }
            } catch (RuntimeException ex) {
                log.error("Failed to cleanup expired mediaId={} in status={}", mediaId, expectedStatus, ex);
            }
        }
        return count;
    }
}
