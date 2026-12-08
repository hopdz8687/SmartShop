package com.smartshop.modules.media;

import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.service.MediaBucketReconciliationService;
import com.smartshop.modules.media.storage.StorageListPage;
import com.smartshop.modules.media.storage.StorageObjectSummary;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "app.media.cleanup.reconcile-dry-run=false")
class MediaBucketReconciliationIntegrationTest {

    @Autowired
    private MediaBucketReconciliationService reconciliationService;

    @Autowired
    private MediaFileRepository mediaFileRepository;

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
            .email("reconcile-" + UUID.randomUUID() + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Reconcile Tester")
            .status(UserStatus.ACTIVE)
            .build());
    }

    @Test
    void protectsOnlyAttachedRetainedAndPendingAttachAndDeletesDeletedPendingDeleteAndUploadingOrphans() {
        Instant nowInstant = Instant.parse("2026-12-01T12:00:00Z");
        Clock fixedClock = Clock.fixed(nowInstant, ZoneId.of("Asia/Ho_Chi_Minh"));
        Instant oldObjectTime = Instant.parse("2026-11-30T10:00:00Z"); // > 24h old

        String attachedKey = saveMediaWithKey(MediaVisibility.PUBLIC, MediaStatus.ATTACHED);
        String retainedKey = saveMediaWithKey(MediaVisibility.PUBLIC, MediaStatus.RETAINED);
        String pendingAttachKey = saveMediaWithKey(MediaVisibility.PRIVATE, MediaStatus.PENDING_ATTACH);
        String deletedKey = saveMediaWithKey(MediaVisibility.PUBLIC, MediaStatus.DELETED);
        String pendingDeleteKey = saveMediaWithKey(MediaVisibility.PUBLIC, MediaStatus.PENDING_DELETE);
        String uploadingKey = saveMediaWithKey(MediaVisibility.PRIVATE, MediaStatus.UPLOADING);

        when(storageProvider.listObjects(eq(MediaVisibility.PUBLIC), isNull(), anyInt()))
            .thenReturn(new StorageListPage(
                List.of(
                    new StorageObjectSummary(attachedKey, oldObjectTime, 100L),
                    new StorageObjectSummary(retainedKey, oldObjectTime, 100L),
                    new StorageObjectSummary(deletedKey, oldObjectTime, 100L),
                    new StorageObjectSummary(pendingDeleteKey, oldObjectTime, 100L)
                ),
                null,
                false
            ));

        when(storageProvider.listObjects(eq(MediaVisibility.PRIVATE), isNull(), anyInt()))
            .thenReturn(new StorageListPage(
                List.of(
                    new StorageObjectSummary(pendingAttachKey, oldObjectTime, 200L),
                    new StorageObjectSummary(uploadingKey, oldObjectTime, 200L)
                ),
                null,
                false
            ));

        int deletedCount = reconciliationService.reconcileAllBuckets(fixedClock);
        assertThat(deletedCount).isEqualTo(3);

        verify(storageProvider, never()).deleteObject(MediaVisibility.PUBLIC, attachedKey);
        verify(storageProvider, never()).deleteObject(MediaVisibility.PUBLIC, retainedKey);
        verify(storageProvider, never()).deleteObject(MediaVisibility.PRIVATE, pendingAttachKey);

        verify(storageProvider).deleteObject(MediaVisibility.PUBLIC, deletedKey);
        verify(storageProvider).deleteObject(MediaVisibility.PUBLIC, pendingDeleteKey);
        verify(storageProvider).deleteObject(MediaVisibility.PRIVATE, uploadingKey);
    }

    private String saveMediaWithKey(MediaVisibility visibility, MediaStatus status) {
        String key = (visibility == MediaVisibility.PUBLIC ? "public/" : "private/") + UUID.randomUUID() + ".jpg";
        mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(visibility)
            .purpose(visibility == MediaVisibility.PUBLIC ? MediaPurpose.PRODUCT_IMAGE : MediaPurpose.RETURN_EVIDENCE)
            .mediaType(MediaType.IMAGE)
            .storageKey(key)
            .originalFilename("img.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .snapshotProtected(status == MediaStatus.RETAINED)
            .status(status)
            .deletedAt(status == MediaStatus.DELETED ? LocalDateTime.now() : null)
            .build());
        return key;
    }
}
