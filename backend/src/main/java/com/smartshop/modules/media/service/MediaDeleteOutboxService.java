package com.smartshop.modules.media.service;

import com.smartshop.modules.media.config.MediaCleanupProperties;
import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.InetAddress;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class MediaDeleteOutboxService {

    private static final Logger log = LoggerFactory.getLogger(MediaDeleteOutboxService.class);
    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final MediaDeleteOutboxRepository outboxRepository;
    private final MediaFileRepository mediaFileRepository;
    private final StorageProvider storageProvider;
    private final MediaCleanupProperties cleanupProperties;
    private final MediaReferenceSafetyService referenceSafetyService;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final String workerId;

    @Autowired
    public MediaDeleteOutboxService(
        MediaDeleteOutboxRepository outboxRepository,
        MediaFileRepository mediaFileRepository,
        StorageProvider storageProvider,
        MediaCleanupProperties cleanupProperties,
        MediaReferenceSafetyService referenceSafetyService,
        TransactionTemplate transactionTemplate
    ) {
        this(
            outboxRepository,
            mediaFileRepository,
            storageProvider,
            cleanupProperties,
            referenceSafetyService,
            transactionTemplate,
            Clock.system(APP_ZONE),
            resolveDefaultWorkerId()
        );
    }

    public MediaDeleteOutboxService(
        MediaDeleteOutboxRepository outboxRepository,
        MediaFileRepository mediaFileRepository,
        StorageProvider storageProvider,
        MediaCleanupProperties cleanupProperties,
        MediaReferenceSafetyService referenceSafetyService,
        TransactionTemplate transactionTemplate,
        Clock clock,
        String workerId
    ) {
        this.outboxRepository = outboxRepository;
        this.mediaFileRepository = mediaFileRepository;
        this.storageProvider = storageProvider;
        this.cleanupProperties = cleanupProperties;
        this.referenceSafetyService = referenceSafetyService;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
        this.workerId = truncate(workerId, 100, "smartshop-worker");
    }

    public int processOutboxBatch() {
        return processOutboxBatch(clock, this.workerId);
    }

    public int processOutboxBatch(Clock targetClock, String customWorkerId) {
        LocalDateTime now = LocalDateTime.now(targetClock);
        int batchSize = Math.max(1, cleanupProperties.getBatchSize());

        List<Long> pendingIds = outboxRepository.findReadyIdsByStatus(
            MediaDeleteOutboxStatus.PENDING,
            now,
            PageRequest.of(0, batchSize)
        );
        List<Long> expiredProcessingIds = outboxRepository.findExpiredProcessingIds(
            now,
            PageRequest.of(0, batchSize)
        );

        Set<Long> candidateIds = new LinkedHashSet<>(pendingIds);
        for (Long id : expiredProcessingIds) {
            if (candidateIds.size() >= batchSize) {
                break;
            }
            candidateIds.add(id);
        }

        int processed = 0;
        for (Long outboxId : candidateIds) {
            ClaimedOutboxTask task = claimTaskFailClosed(outboxId, targetClock, customWorkerId);
            if (task == null) {
                continue;
            }

            processed++;
            try {
                storageProvider.deleteObject(task.visibility(), task.storageKey());
                finalizeSuccessWithFencing(task, targetClock);
            } catch (RuntimeException ex) {
                log.warn(
                    "R2 delete failed for outboxId={}, mediaId={}, retryCount={}",
                    task.outboxId(),
                    task.mediaId(),
                    task.retryCount(),
                    ex
                );
                finalizeFailureWithFencing(task, ex.getMessage(), targetClock);
            }
        }
        return processed;
    }

    private ClaimedOutboxTask claimTaskFailClosed(Long outboxId, Clock targetClock, String actorWorkerId) {
        String claimToken = UUID.randomUUID().toString();
        String effectiveWorkerId = truncate(actorWorkerId, 100, this.workerId);
        int leaseMinutes = Math.max(1, cleanupProperties.getOutboxLeaseMinutes());

        try {
            return transactionTemplate.execute(status -> {
                LocalDateTime now = LocalDateTime.now(targetClock);
                LocalDateTime lockedUntil = now.plusMinutes(leaseMinutes);
                int claimed = outboxRepository.claimForProcessing(
                    outboxId,
                    claimToken,
                    lockedUntil,
                    effectiveWorkerId,
                    now
                );
                if (claimed == 0) {
                    return null;
                }

                MediaDeleteOutbox outbox = outboxRepository.findById(outboxId).orElse(null);
                if (outbox == null) {
                    return null;
                }

                Long mediaId = outbox.getMedia().getId();
                List<MediaFile> lockedMedia = mediaFileRepository.findAllByIdInForUpdateOrderByIdAsc(List.of(mediaId));
                MediaFile media = lockedMedia.isEmpty() ? null : lockedMedia.get(0);
                if (media == null) {
                    outboxRepository.markFailedIfClaimed(
                        outboxId,
                        claimToken,
                        outbox.getRetryCount(),
                        "MediaFile record not found",
                        now
                    );
                    return null;
                }

                if (media.getStatus() == MediaStatus.DELETED) {
                    outboxRepository.markDoneIfClaimed(outboxId, claimToken, now);
                    log.info(
                        "Idempotent outbox recovery: mediaId={} already DELETED; finalized outboxId={}",
                        mediaId,
                        outboxId
                    );
                    return null;
                }

                if (media.getStatus() == MediaStatus.ATTACHED || media.getStatus() == MediaStatus.RETAINED) {
                    outboxRepository.markDoneIfClaimed(outboxId, claimToken, now);
                    log.info(
                        "Cancelled outboxId={} because mediaId={} is already in protected status={}",
                        outboxId,
                        mediaId,
                        media.getStatus()
                    );
                    return null;
                }

                if (referenceSafetyService == null) {
                    throw new IllegalStateException("MediaReferenceSafetyService is required for pre-delete verification");
                }

                MediaReferenceSafetyService.PreDeleteVerificationResult verification =
                    referenceSafetyService.verifyBeforePhysicalDelete(media);
                switch (verification.outcome()) {
                    case REATTACHED_ACTIVE -> {
                        media.setStatus(MediaStatus.ATTACHED);
                        media.setExpiresAt(null);
                        media.setUploadToken(null);
                        mediaFileRepository.saveAndFlush(media);
                        outboxRepository.markDoneIfClaimed(outboxId, claimToken, now);
                        log.info(
                            "Cancelled outboxId={} because mediaId={} was re-attached ({})",
                            outboxId,
                            mediaId,
                            verification.reason()
                        );
                        return null;
                    }
                    case RETAIN_SNAPSHOT -> {
                        media.setSnapshotProtected(true);
                        media.setStatus(MediaStatus.RETAINED);
                        media.setExpiresAt(null);
                        media.setUploadToken(null);
                        mediaFileRepository.saveAndFlush(media);
                        outboxRepository.markDoneIfClaimed(outboxId, claimToken, now);
                        log.info(
                            "Cancelled outboxId={} and retained snapshot-protected mediaId={} ({})",
                            outboxId,
                            mediaId,
                            verification.reason()
                        );
                        return null;
                    }
                    case ABORT_REFERENCED -> {
                        outboxRepository.markFailedIfClaimed(
                            outboxId,
                            claimToken,
                            outbox.getRetryCount(),
                            sanitizeError("Refused physical delete: " + verification.reason()),
                            now
                        );
                        log.warn(
                            "Refused outboxId={} for mediaId={}: {}",
                            outboxId,
                            mediaId,
                            verification.reason()
                        );
                        return null;
                    }
                    case SAFE_TO_DELETE -> {
                        // Proceed to physical delete
                    }
                }

                return new ClaimedOutboxTask(
                    outboxId,
                    mediaId,
                    outbox.getVisibility(),
                    outbox.getStorageKey(),
                    claimToken,
                    outbox.getRetryCount()
                );
            });
        } catch (RuntimeException dbEx) {
            log.error(
                "Fail-closed: DB error while claiming outboxId={}; skipping R2 delete",
                outboxId,
                dbEx
            );
            return null;
        }
    }

    private void finalizeSuccessWithFencing(ClaimedOutboxTask task, Clock targetClock) {
        try {
            transactionTemplate.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now(targetClock);
                int finalized = outboxRepository.markDoneIfClaimed(task.outboxId(), task.claimToken(), now);
                if (finalized == 0) {
                    log.warn(
                        "Stale claim_token during success finalization for outboxId={}, mediaId={}; skipping MediaFile update",
                        task.outboxId(),
                        task.mediaId()
                    );
                    return;
                }
                mediaFileRepository.markDeletedIfPendingDelete(task.mediaId(), now);
            });
        } catch (RuntimeException dbEx) {
            log.error(
                "DB finalization failed after R2 delete for outboxId={}, mediaId={}; lease expiry will allow idempotent recovery",
                task.outboxId(),
                task.mediaId(),
                dbEx
            );
        }
    }

    private void finalizeFailureWithFencing(ClaimedOutboxTask task, String rawError, Clock targetClock) {
        int nextRetryCount = task.retryCount() + 1;
        int maxRetries = Math.max(1, cleanupProperties.getOutboxMaxRetries());
        String sanitizedError = sanitizeError(rawError);

        try {
            transactionTemplate.executeWithoutResult(status -> {
                LocalDateTime now = LocalDateTime.now(targetClock);
                if (nextRetryCount >= maxRetries) {
                    int markedFailed = outboxRepository.markFailedIfClaimed(
                        task.outboxId(),
                        task.claimToken(),
                        nextRetryCount,
                        sanitizedError,
                        now
                    );
                    if (markedFailed == 0) {
                        log.warn("Stale claim_token when marking FAILED for outboxId={}", task.outboxId());
                    } else {
                        log.error(
                            "OutboxId={} reached max retries ({}) for mediaId={}, key={}; manual recovery required",
                            task.outboxId(),
                            maxRetries,
                            task.mediaId(),
                            task.storageKey()
                        );
                    }
                } else {
                    long backoffSeconds = computeBackoffSeconds(nextRetryCount);
                    LocalDateTime nextRetryAt = now.plusSeconds(backoffSeconds);
                    int released = outboxRepository.releaseForRetryIfClaimed(
                        task.outboxId(),
                        task.claimToken(),
                        nextRetryCount,
                        nextRetryAt,
                        sanitizedError,
                        now
                    );
                    if (released == 0) {
                        log.warn("Stale claim_token when releasing for retry outboxId={}", task.outboxId());
                    }
                }
            });
        } catch (RuntimeException dbEx) {
            log.error("DB error updating retry state for outboxId={}", task.outboxId(), dbEx);
        }
    }

    private static long computeBackoffSeconds(int retryCount) {
        int shift = Math.min(10, Math.max(0, retryCount - 1));
        return Math.min(3600L, 30L * (1L << shift));
    }

    private static String sanitizeError(String rawError) {
        if (rawError == null || rawError.isBlank()) {
            return "Storage deletion failed";
        }
        String cleaned = rawError.replaceAll("[\\p{Cntrl}&&[^\\t]]", " ").trim();
        return cleaned.length() > 500 ? cleaned.substring(0, 500) : cleaned;
    }

    private static String truncate(String value, int maxLen, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String trimmed = value.trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    private static String resolveDefaultWorkerId() {
        try {
            String host = InetAddress.getLocalHost().getHostName();
            long pid = ProcessHandle.current().pid();
            return truncate(host + "-" + pid, 100, "smartshop-worker");
        } catch (Exception ex) {
            return "smartshop-worker-" + UUID.randomUUID().toString().substring(0, 8);
        }
    }

    private record ClaimedOutboxTask(
        Long outboxId,
        Long mediaId,
        MediaVisibility visibility,
        String storageKey,
        String claimToken,
        int retryCount
    ) {
    }
}
