package com.smartshop.modules.media;

import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaCleanupService;
import com.smartshop.modules.media.service.MediaDeleteOutboxService;
import com.smartshop.modules.media.storage.MediaStorageException;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
class MediaCleanupAndOutboxIntegrationTest {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired
    private MediaCleanupService cleanupService;

    @Autowired
    private MediaDeleteOutboxService outboxService;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @MockitoSpyBean
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageProvider storageProvider;

    private User owner;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM media_delete_outbox");
        jdbcTemplate.execute("DELETE FROM media_links");
        jdbcTemplate.execute("DELETE FROM media_files");

        owner = userRepository.save(User.builder()
            .email("cleanup-" + UUID.randomUUID() + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Cleanup Tester")
            .status(UserStatus.ACTIVE)
            .build());
    }

    @Test
    void cleansExpiredUploadingPastGraceAndExpiredPendingAttachWhileProtectingGraceAttachedAndRetained() {
        Instant baseInstant = Instant.parse("2026-12-01T12:00:00Z");
        Clock clock = Clock.fixed(baseInstant, APP_ZONE);
        LocalDateTime now = LocalDateTime.now(clock);

        MediaFile expiredUploading = saveMedia(MediaStatus.UPLOADING, now.minusMinutes(3), false);
        MediaFile withinGraceUploading = saveMedia(MediaStatus.UPLOADING, now.minusMinutes(1), false);
        MediaFile expiredPendingAttach = saveMedia(MediaStatus.PENDING_ATTACH, now.minusSeconds(5), false);
        MediaFile attachedMedia = saveMedia(MediaStatus.ATTACHED, null, false);
        MediaFile retainedMedia = saveMedia(MediaStatus.RETAINED, null, true);

        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(attachedMedia)
            .entityType(MediaEntityType.USER)
            .entityId(owner.getId())
            .displayOrder(0)
            .build());

        int queued = cleanupService.cleanupExpiredMedia(clock);
        assertThat(queued).isEqualTo(2);

        assertThat(mediaFileRepository.findById(expiredUploading.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findByMediaId(expiredUploading.getId()))
            .isPresent()
            .get()
            .satisfies(o -> assertThat(o.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING));

        assertThat(mediaFileRepository.findById(withinGraceUploading.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.UPLOADING);
        assertThat(outboxRepository.existsByMediaId(withinGraceUploading.getId())).isFalse();

        assertThat(mediaFileRepository.findById(expiredPendingAttach.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findByMediaId(expiredPendingAttach.getId())).isPresent();

        assertThat(mediaFileRepository.findById(attachedMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(mediaFileRepository.findById(retainedMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.RETAINED);
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void processesOutboxSuccessRetryBackoffAndMaxRetryLimit() {
        Instant baseInstant = Instant.parse("2026-12-01T12:00:00Z");
        Clock clock = Clock.fixed(baseInstant, APP_ZONE);
        LocalDateTime now = LocalDateTime.now(clock);

        MediaFile successMedia = saveMedia(MediaStatus.PENDING_DELETE, null, false);
        MediaDeleteOutbox successOutbox = saveOutbox(successMedia, MediaDeleteOutboxStatus.PENDING, 0, now.minusSeconds(1), null, null);

        MediaFile retryMedia = saveMedia(MediaStatus.PENDING_DELETE, null, false);
        MediaDeleteOutbox retryOutbox = saveOutbox(retryMedia, MediaDeleteOutboxStatus.PENDING, 0, now.minusSeconds(1), null, null);

        MediaFile maxRetryMedia = saveMedia(MediaStatus.PENDING_DELETE, null, false);
        MediaDeleteOutbox maxRetryOutbox = saveOutbox(maxRetryMedia, MediaDeleteOutboxStatus.PENDING, 9, now.minusSeconds(1), null, null);

        doThrow(new MediaStorageException(HttpStatus.BAD_GATEWAY, "MEDIA_STORAGE_DELETE_FAILED", "R2\n502\t" + "x".repeat(600)))
            .when(storageProvider).deleteObject(eq(MediaVisibility.PUBLIC), eq(retryMedia.getStorageKey()));
        doThrow(new MediaStorageException(HttpStatus.BAD_GATEWAY, "MEDIA_STORAGE_DELETE_FAILED", "Final R2 error"))
            .when(storageProvider).deleteObject(eq(MediaVisibility.PUBLIC), eq(maxRetryMedia.getStorageKey()));

        int processed = outboxService.processOutboxBatch(clock, "worker-1");
        assertThat(processed).isEqualTo(3);

        verify(storageProvider).deleteObject(MediaVisibility.PUBLIC, successMedia.getStorageKey());
        assertThat(mediaFileRepository.findById(successMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.DELETED);
        assertThat(outboxRepository.findById(successOutbox.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.DONE);

        MediaDeleteOutbox updatedRetry = outboxRepository.findById(retryOutbox.getId()).orElseThrow();
        assertThat(updatedRetry.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
        assertThat(updatedRetry.getRetryCount()).isEqualTo(1);
        assertThat(updatedRetry.getNextRetryAt()).isEqualTo(now.plusSeconds(30));
        assertThat(updatedRetry.getClaimToken()).isNull();
        assertThat(updatedRetry.getLockedUntil()).isNull();
        assertThat(updatedRetry.getLastError()).hasSize(500);

        MediaDeleteOutbox updatedMax = outboxRepository.findById(maxRetryOutbox.getId()).orElseThrow();
        assertThat(updatedMax.getStatus()).isEqualTo(MediaDeleteOutboxStatus.FAILED);
        assertThat(updatedMax.getRetryCount()).isEqualTo(10);
        assertThat(updatedMax.getLastError()).isEqualTo("Final R2 error");

        // Subsequent pass at +2h retries ONLY retryOutbox (now succeeds), never FAILED maxRetryOutbox
        org.mockito.Mockito.reset(storageProvider);
        int secondPass = outboxService.processOutboxBatch(Clock.fixed(baseInstant.plusSeconds(7200), APP_ZONE), "worker-1");
        assertThat(secondPass).isEqualTo(1);
        verify(storageProvider, times(1)).deleteObject(MediaVisibility.PUBLIC, retryMedia.getStorageKey());
        verify(storageProvider, never()).deleteObject(MediaVisibility.PUBLIC, maxRetryMedia.getStorageKey());
        assertThat(outboxRepository.findById(retryOutbox.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.DONE);
        assertThat(outboxRepository.findById(maxRetryOutbox.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.FAILED);
    }

    @Test
    void reclaimsExpiredLeaseAndPreventsStaleClaimTokenFromFinalizing() {
        Instant baseInstant = Instant.parse("2026-12-01T12:00:00Z");
        Clock clock = Clock.fixed(baseInstant, APP_ZONE);
        LocalDateTime now = LocalDateTime.now(clock);

        MediaFile media = saveMedia(MediaStatus.PENDING_DELETE, null, false);
        MediaDeleteOutbox outbox = saveOutbox(
            media,
            MediaDeleteOutboxStatus.PROCESSING,
            1,
            now.minusMinutes(10),
            "stale-token-0",
            now.minusSeconds(1)
        );

        AtomicInteger deleteCalls = new AtomicInteger(0);
        doAnswer(inv -> {
            int call = deleteCalls.incrementAndGet();
            if (call == 1) {
                // Simulate Worker 1 stalling past lease so Worker 2 reclaims with a newer claim_token
                jdbcTemplate.update(
                    "UPDATE media_delete_outbox SET claim_token = ?, locked_until = ? WHERE id = ?",
                    "worker-2-token",
                    now.plusMinutes(5),
                    outbox.getId()
                );
            }
            return null;
        }).when(storageProvider).deleteObject(MediaVisibility.PUBLIC, media.getStorageKey());

        outboxService.processOutboxBatch(clock, "worker-1");

        // Worker 1's stale claim_token must NOT finalize outbox DONE or MediaFile DELETED
        MediaDeleteOutbox afterStale = outboxRepository.findById(outbox.getId()).orElseThrow();
        assertThat(afterStale.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PROCESSING);
        assertThat(afterStale.getClaimToken()).isEqualTo("worker-2-token");
        assertThat(mediaFileRepository.findById(media.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
    }

    @Test
    void recoversIdempotentlyWhenMediaFileAlreadyDeletedAndOutboxStillPending() {
        Instant baseInstant = Instant.parse("2026-12-01T12:00:00Z");
        Clock clock = Clock.fixed(baseInstant, APP_ZONE);
        LocalDateTime now = LocalDateTime.now(clock);

        MediaFile alreadyDeleted = saveMedia(MediaStatus.DELETED, null, false);
        MediaDeleteOutbox outbox = saveOutbox(alreadyDeleted, MediaDeleteOutboxStatus.PENDING, 0, now.minusSeconds(1), null, null);

        int processed = outboxService.processOutboxBatch(clock, "worker-1");
        assertThat(processed).isZero();
        verify(storageProvider, never()).deleteObject(any(), anyString());

        MediaDeleteOutbox finalized = outboxRepository.findById(outbox.getId()).orElseThrow();
        assertThat(finalized.getStatus()).isEqualTo(MediaDeleteOutboxStatus.DONE);
        assertThat(finalized.getClaimToken()).isNull();
    }

    @Test
    void failsClosedWhenDatabaseClaimFailsAndPreventsDuplicateConcurrentClaims() throws Exception {
        Instant baseInstant = Instant.parse("2026-12-01T12:00:00Z");
        Clock clock = Clock.fixed(baseInstant, APP_ZONE);
        LocalDateTime now = LocalDateTime.now(clock);

        MediaFile failDbMedia = saveMedia(MediaStatus.PENDING_DELETE, null, false);
        saveOutbox(failDbMedia, MediaDeleteOutboxStatus.PENDING, 0, now.minusSeconds(1), null, null);

        doThrow(new DataAccessResourceFailureException("Simulated claim DB error"))
            .when(outboxRepository).claimForProcessing(any(), any(), any(), any(), any());

        outboxService.processOutboxBatch(clock, "worker-fail");
        verify(storageProvider, never()).deleteObject(any(), anyString());

        // Reset spy and verify concurrent workers claim at most once
        org.mockito.Mockito.reset(outboxRepository);
        jdbcTemplate.execute("DELETE FROM media_delete_outbox");
        jdbcTemplate.execute("DELETE FROM media_files");

        MediaFile concurrentMedia = saveMedia(MediaStatus.PENDING_DELETE, null, false);
        saveOutbox(concurrentMedia, MediaDeleteOutboxStatus.PENDING, 0, now.minusSeconds(1), null, null);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> f1 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return outboxService.processOutboxBatch(clock, "worker-A");
            });
            Future<Integer> f2 = pool.submit(() -> {
                ready.countDown();
                start.await();
                return outboxService.processOutboxBatch(clock, "worker-B");
            });
            ready.await();
            start.countDown();

            int total = f1.get() + f2.get();
            assertThat(total).isEqualTo(1);
            verify(storageProvider, times(1)).deleteObject(MediaVisibility.PUBLIC, concurrentMedia.getStorageKey());
        } finally {
            pool.shutdownNow();
        }
    }

    private MediaFile saveMedia(MediaStatus status, LocalDateTime expiresAt, boolean snapshotProtected) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(MediaPurpose.PRODUCT_IMAGE)
            .mediaType(MediaType.IMAGE)
            .storageKey("public/test/" + UUID.randomUUID() + ".jpg")
            .originalFilename("img.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .snapshotProtected(snapshotProtected)
            .status(status)
            .expiresAt(expiresAt)
            .deletedAt(status == MediaStatus.DELETED ? LocalDateTime.now() : null)
            .uploadToken(status == MediaStatus.UPLOADING ? "tok-" + UUID.randomUUID() : null)
            .build());
    }

    private MediaDeleteOutbox saveOutbox(
        MediaFile media,
        MediaDeleteOutboxStatus status,
        int retryCount,
        LocalDateTime nextRetryAt,
        String claimToken,
        LocalDateTime lockedUntil
    ) {
        return outboxRepository.saveAndFlush(MediaDeleteOutbox.builder()
            .media(media)
            .visibility(media.getVisibility())
            .storageKey(media.getStorageKey())
            .status(status)
            .retryCount(retryCount)
            .nextRetryAt(nextRetryAt)
            .claimToken(claimToken)
            .lockedUntil(lockedUntil)
            .lockedBy(claimToken != null ? "prev-worker" : null)
            .build());
    }
}
