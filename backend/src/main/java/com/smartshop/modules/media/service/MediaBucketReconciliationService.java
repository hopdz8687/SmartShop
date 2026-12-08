package com.smartshop.modules.media.service;

import com.smartshop.modules.media.config.MediaCleanupProperties;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.storage.StorageListPage;
import com.smartshop.modules.media.storage.StorageObjectSummary;
import com.smartshop.modules.media.storage.StorageProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class MediaBucketReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(MediaBucketReconciliationService.class);
    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final List<MediaStatus> PROTECTED_STATUSES = List.of(
        MediaStatus.ATTACHED,
        MediaStatus.RETAINED,
        MediaStatus.PENDING_ATTACH
    );

    private final StorageProvider storageProvider;
    private final MediaFileRepository mediaFileRepository;
    private final MediaCleanupProperties cleanupProperties;
    private final MediaReferenceSafetyService referenceSafetyService;
    private final Clock clock;

    @Autowired
    public MediaBucketReconciliationService(
        StorageProvider storageProvider,
        MediaFileRepository mediaFileRepository,
        MediaCleanupProperties cleanupProperties,
        MediaReferenceSafetyService referenceSafetyService
    ) {
        this(storageProvider, mediaFileRepository, cleanupProperties, referenceSafetyService, Clock.system(APP_ZONE));
    }

    public MediaBucketReconciliationService(
        StorageProvider storageProvider,
        MediaFileRepository mediaFileRepository,
        MediaCleanupProperties cleanupProperties,
        MediaReferenceSafetyService referenceSafetyService,
        Clock clock
    ) {
        this.storageProvider = storageProvider;
        this.mediaFileRepository = mediaFileRepository;
        this.cleanupProperties = cleanupProperties;
        this.referenceSafetyService = referenceSafetyService;
        this.clock = clock;
    }

    public int reconcileAllBuckets() {
        return reconcileAllBuckets(clock);
    }

    public int reconcileAllBuckets(Clock targetClock) {
        int deletedPublic = reconcileBucket(MediaVisibility.PUBLIC, targetClock);
        int deletedPrivate = reconcileBucket(MediaVisibility.PRIVATE, targetClock);
        return deletedPublic + deletedPrivate;
    }

    public int reconcileBucket(MediaVisibility visibility, Clock targetClock) {
        if (referenceSafetyService == null) {
            log.error("Fail-closed: reconciliation aborted for visibility={} because MediaReferenceSafetyService is unavailable", visibility);
            return 0;
        }

        int minAgeHours = Math.max(1, cleanupProperties.getReconcileMinAgeHours());
        int pageSize = Math.max(1, Math.min(1000, cleanupProperties.getReconcileMaxKeysPerPage()));
        boolean dryRun = cleanupProperties.isReconcileDryRun();
        Instant cutoff = targetClock.instant().minus(Duration.ofHours(minAgeHours));
        LocalDateTime now = LocalDateTime.now(targetClock);

        String continuationToken = null;
        Set<String> seenTokens = new HashSet<>();
        int deletedCount = 0;
        int dryRunCandidateCount = 0;

        while (true) {
            StorageListPage page;
            try {
                page = storageProvider.listObjects(visibility, continuationToken, pageSize);
            } catch (RuntimeException ex) {
                log.error(
                    "Reconciliation aborted for visibility={} due to R2 listing failure; no further pages inspected",
                    visibility,
                    ex
                );
                break;
            }

            if (page == null || page.objects() == null) {
                break;
            }

            List<String> oldKeys = page.objects().stream()
                .filter(obj -> obj.storageKey() != null && !obj.storageKey().isBlank())
                .filter(obj -> obj.lastModified() != null && obj.lastModified().isBefore(cutoff))
                .map(StorageObjectSummary::storageKey)
                .toList();

            if (!oldKeys.isEmpty()) {
                Set<String> protectedKeys;
                try {
                    protectedKeys = new HashSet<>(
                        mediaFileRepository.findStorageKeysByStorageKeyInAndStatusIn(oldKeys, PROTECTED_STATUSES)
                    );
                    protectedKeys.addAll(
                        mediaFileRepository.findActiveUploadingStorageKeys(oldKeys, now)
                    );
                    protectedKeys.addAll(
                        mediaFileRepository.findSnapshotProtectedStorageKeys(oldKeys)
                    );
                    protectedKeys.addAll(
                        referenceSafetyService.findReferencedStorageKeysInLegacyTables(visibility, oldKeys)
                    );
                } catch (RuntimeException dbEx) {
                    log.error(
                        "Fail-closed: reconciliation aborted for visibility={} due to DB lookup failure",
                        visibility,
                        dbEx
                    );
                    break;
                }

                for (String key : oldKeys) {
                    if (protectedKeys.contains(key)) {
                        continue;
                    }
                    if (dryRun) {
                        dryRunCandidateCount++;
                        log.info("[DRY-RUN] Reconciliation would delete orphan object visibility={}, key={}", visibility, key);
                        continue;
                    }
                    try {
                        storageProvider.deleteObject(visibility, key);
                        deletedCount++;
                        log.info("Reconciliation deleted confirmed orphan object visibility={}, key={}", visibility, key);
                    } catch (RuntimeException deleteEx) {
                        log.warn("Reconciliation failed to delete orphan visibility={}, key={}", visibility, key, deleteEx);
                    }
                }
            }

            if (!page.truncated() || page.nextContinuationToken() == null || page.nextContinuationToken().isBlank()) {
                break;
            }
            if (!seenTokens.add(page.nextContinuationToken())) {
                log.warn("Reconciliation stopped due to repeated continuation token for visibility={}", visibility);
                break;
            }
            continuationToken = page.nextContinuationToken();
        }

        if (dryRun && dryRunCandidateCount > 0) {
            log.info(
                "[DRY-RUN] Reconciliation summary for visibility={}: {} candidate orphan object(s) logged, 0 deleted",
                visibility,
                dryRunCandidateCount
            );
        }

        return deletedCount;
    }
}
