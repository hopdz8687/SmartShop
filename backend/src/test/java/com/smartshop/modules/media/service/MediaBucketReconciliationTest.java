package com.smartshop.modules.media.service;

import com.smartshop.modules.media.config.MediaCleanupProperties;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.storage.MediaStorageException;
import com.smartshop.modules.media.storage.StorageListPage;
import com.smartshop.modules.media.storage.StorageObjectSummary;
import com.smartshop.modules.media.storage.StorageProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaBucketReconciliationTest {

    private static final List<MediaStatus> EXPECTED_PROTECTED_STATUSES = List.of(
        MediaStatus.ATTACHED,
        MediaStatus.RETAINED,
        MediaStatus.PENDING_ATTACH
    );

    @Mock
    private StorageProvider storageProvider;

    @Mock
    private MediaFileRepository mediaFileRepository;

    @Mock
    private MediaReferenceSafetyService referenceSafetyService;

    private MediaBucketReconciliationService reconciliationService;
    private MediaCleanupProperties props;
    private Clock fixedClock;

    @BeforeEach
    void setUp() {
        props = new MediaCleanupProperties();
        props.setReconcileMinAgeHours(24);
        props.setReconcileMaxKeysPerPage(2);
        props.setReconcileDryRun(false);

        fixedClock = Clock.fixed(Instant.parse("2026-12-01T12:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        reconciliationService = new MediaBucketReconciliationService(
            storageProvider,
            mediaFileRepository,
            props,
            referenceSafetyService,
            fixedClock
        );
    }

    @Test
    void preservesValidAndRecentObjectsAndDeletesOnlyConfirmedOldOrphansAcrossPages() {
        Instant oldTime = Instant.parse("2026-11-30T10:00:00Z"); // > 24h old
        Instant recentTime = Instant.parse("2026-12-01T10:00:00Z"); // < 24h old

        when(storageProvider.listObjects(eq(MediaVisibility.PUBLIC), isNull(), eq(2)))
            .thenReturn(new StorageListPage(
                List.of(
                    new StorageObjectSummary("public/attached.jpg", oldTime, 100L),
                    new StorageObjectSummary("public/recent-orphan.jpg", recentTime, 100L)
                ),
                "page-2",
                true
            ));
        when(storageProvider.listObjects(eq(MediaVisibility.PUBLIC), eq("page-2"), eq(2)))
            .thenReturn(new StorageListPage(
                List.of(
                    new StorageObjectSummary("public/retained.jpg", oldTime, 100L),
                    new StorageObjectSummary("public/confirmed-orphan.jpg", oldTime, 100L)
                ),
                null,
                false
            ));
        when(storageProvider.listObjects(eq(MediaVisibility.PRIVATE), isNull(), eq(2)))
            .thenReturn(new StorageListPage(
                List.of(new StorageObjectSummary("private/pending-attach.mp4", oldTime, 200L)),
                null,
                false
            ));

        when(mediaFileRepository.findStorageKeysByStorageKeyInAndStatusIn(
            List.of("public/attached.jpg"),
            EXPECTED_PROTECTED_STATUSES
        )).thenReturn(List.of("public/attached.jpg"));
        when(mediaFileRepository.findStorageKeysByStorageKeyInAndStatusIn(
            List.of("public/retained.jpg", "public/confirmed-orphan.jpg"),
            EXPECTED_PROTECTED_STATUSES
        )).thenReturn(List.of("public/retained.jpg"));
        when(mediaFileRepository.findStorageKeysByStorageKeyInAndStatusIn(
            List.of("private/pending-attach.mp4"),
            EXPECTED_PROTECTED_STATUSES
        )).thenReturn(List.of("private/pending-attach.mp4"));

        int deleted = reconciliationService.reconcileAllBuckets(fixedClock);
        assertThat(deleted).isEqualTo(1);

        verify(storageProvider).deleteObject(MediaVisibility.PUBLIC, "public/confirmed-orphan.jpg");
        verify(storageProvider, never()).deleteObject(MediaVisibility.PUBLIC, "public/attached.jpg");
        verify(storageProvider, never()).deleteObject(MediaVisibility.PUBLIC, "public/recent-orphan.jpg");
        verify(storageProvider, never()).deleteObject(MediaVisibility.PUBLIC, "public/retained.jpg");
        verify(storageProvider, never()).deleteObject(MediaVisibility.PRIVATE, "private/pending-attach.mp4");
    }

    @Test
    void abortsSafelyOnPartialListingFailureOrDatabaseFailureWithoutDeleting() {
        Instant oldTime = Instant.parse("2026-11-30T10:00:00Z");

        when(storageProvider.listObjects(eq(MediaVisibility.PUBLIC), isNull(), anyInt()))
            .thenReturn(new StorageListPage(
                List.of(new StorageObjectSummary("public/db-fail-check.jpg", oldTime, 100L)),
                "page-2",
                true
            ));
        when(mediaFileRepository.findStorageKeysByStorageKeyInAndStatusIn(any(), any()))
            .thenThrow(new DataAccessResourceFailureException("DB lookup failed"));

        when(storageProvider.listObjects(eq(MediaVisibility.PRIVATE), isNull(), anyInt()))
            .thenThrow(new MediaStorageException(HttpStatus.BAD_GATEWAY, "MEDIA_STORAGE_LIST_FAILED", "R2 list error"));

        int deleted = reconciliationService.reconcileAllBuckets(fixedClock);
        assertThat(deleted).isZero();
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void stopsPaginationOnPartialR2ListingFailureAfterFirstPage() {
        Instant oldTime = Instant.parse("2026-11-30T10:00:00Z");

        when(storageProvider.listObjects(eq(MediaVisibility.PUBLIC), isNull(), eq(2)))
            .thenReturn(new StorageListPage(
                List.of(new StorageObjectSummary("public/attached-page1.jpg", oldTime, 100L)),
                "page-2",
                true
            ));
        when(mediaFileRepository.findStorageKeysByStorageKeyInAndStatusIn(
            List.of("public/attached-page1.jpg"),
            EXPECTED_PROTECTED_STATUSES
        )).thenReturn(List.of("public/attached-page1.jpg"));
        when(storageProvider.listObjects(eq(MediaVisibility.PUBLIC), eq("page-2"), eq(2)))
            .thenThrow(new MediaStorageException(HttpStatus.BAD_GATEWAY, "MEDIA_STORAGE_LIST_FAILED", "Partial R2 failure"));

        when(storageProvider.listObjects(eq(MediaVisibility.PRIVATE), isNull(), eq(2)))
            .thenReturn(new StorageListPage(List.of(), null, false));

        int deleted = reconciliationService.reconcileAllBuckets(fixedClock);
        assertThat(deleted).isZero();
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void dryRunDefaultsToTrueAndNeverCallsDeleteObject() {
        MediaCleanupProperties defaultProps = new MediaCleanupProperties();
        assertThat(defaultProps.isReconcileDryRun()).isTrue();

        MediaBucketReconciliationService dryRunService = new MediaBucketReconciliationService(
            storageProvider,
            mediaFileRepository,
            defaultProps,
            referenceSafetyService,
            fixedClock
        );

        Instant oldTime = Instant.parse("2026-11-30T10:00:00Z");
        when(storageProvider.listObjects(eq(MediaVisibility.PUBLIC), isNull(), anyInt()))
            .thenReturn(new StorageListPage(
                List.of(new StorageObjectSummary("public/confirmed-orphan.jpg", oldTime, 100L)),
                null,
                false
            ));
        when(storageProvider.listObjects(eq(MediaVisibility.PRIVATE), isNull(), anyInt()))
            .thenReturn(new StorageListPage(List.of(), null, false));

        int deleted = dryRunService.reconcileAllBuckets(fixedClock);
        assertThat(deleted).isZero();
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void protectsActiveUploadingAndLegacyReferencedObjectsWhenNotInProtectedStatuses() {
        Instant oldTime = Instant.parse("2026-11-30T10:00:00Z");
        when(storageProvider.listObjects(eq(MediaVisibility.PUBLIC), isNull(), eq(2)))
            .thenReturn(new StorageListPage(
                List.of(
                    new StorageObjectSummary("public/active-uploading.jpg", oldTime, 100L),
                    new StorageObjectSummary("public/legacy-product.jpg", oldTime, 100L)
                ),
                null,
                false
            ));
        when(storageProvider.listObjects(eq(MediaVisibility.PRIVATE), isNull(), eq(2)))
            .thenReturn(new StorageListPage(List.of(), null, false));

        when(mediaFileRepository.findActiveUploadingStorageKeys(any(), any()))
            .thenReturn(List.of("public/active-uploading.jpg"));
        when(referenceSafetyService.findReferencedStorageKeysInLegacyTables(eq(MediaVisibility.PUBLIC), any()))
            .thenReturn(java.util.Set.of("public/legacy-product.jpg"));

        int deleted = reconciliationService.reconcileAllBuckets(fixedClock);
        assertThat(deleted).isZero();
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }
}
