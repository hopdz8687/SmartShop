package com.smartshop.modules.media;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductImage;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.media.dto.AdminMediaDetailResponse;
import com.smartshop.modules.media.dto.AdminMediaItemResponse;
import com.smartshop.modules.media.dto.AdminMediaOutboxItemResponse;
import com.smartshop.modules.media.dto.AdminMediaOutboxRetryResponse;
import com.smartshop.modules.media.dto.AdminMediaStatsResponse;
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
import com.smartshop.modules.media.service.AdminMediaService;
import com.smartshop.modules.media.service.MediaReferenceSafetyService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = "app.media.r2.public-base-url=https://cdn.smartshop.test")
class AdminMediaServiceIntegrationTest {

    private static final String PUBLIC_BASE = "https://cdn.smartshop.test";

    @Autowired
    private AdminMediaService adminMediaService;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @MockitoSpyBean
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @MockitoSpyBean
    private MediaReferenceSafetyService referenceSafetyService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductImageRepository productImageRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageProvider storageProvider;

    private User owner;
    private Product product;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM media_delete_outbox");
        jdbcTemplate.execute("DELETE FROM media_links");
        jdbcTemplate.execute("DELETE FROM media_files");

        owner = userRepository.saveAndFlush(User.builder()
            .email("adm-svc-" + UUID.randomUUID() + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Admin Service Tester")
            .status(UserStatus.ACTIVE)
            .build());
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(owner)
            .storeName("Adm Media Store " + UUID.randomUUID().toString().substring(0, 6))
            .slug("adm-media-store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
        Category category = categoryRepository.saveAndFlush(Category.builder()
            .name("Adm Media Cat " + UUID.randomUUID().toString().substring(0, 6))
            .slug("adm-media-cat-" + UUID.randomUUID().toString().substring(0, 8))
            .status(CategoryStatus.ACTIVE)
            .build());
        product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(category)
            .name("Adm Media Product")
            .slug("adm-media-prod-" + UUID.randomUUID().toString().substring(0, 8))
            .status(ProductStatus.ACTIVE)
            .build());
    }

    @Test
    void readOperationsMapStatsListDetailAndOutboxWithoutExposingSensitiveFields() {
        MediaFile attached = saveMedia(MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.ATTACHED, 1200L, false, "attached.jpg");
        MediaFile deleted = saveMedia(MediaVisibility.PRIVATE, MediaPurpose.RETURN_EVIDENCE, MediaType.VIDEO, MediaStatus.DELETED, 4000L, false, "deleted.mp4");
        MediaFile retained = saveMedia(MediaVisibility.PUBLIC, MediaPurpose.USER_AVATAR, MediaType.IMAGE, MediaStatus.RETAINED, 800L, true, "retained.png");

        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(attached)
            .entityType(MediaEntityType.PRODUCT)
            .entityId(product.getId())
            .displayOrder(0)
            .build());

        MediaDeleteOutbox failedOutbox = saveOutbox(retained, MediaDeleteOutboxStatus.FAILED, 10, "R2 503", "secret-claim-token");

        AdminMediaStatsResponse stats = adminMediaService.getStats();
        assertThat(stats.totalFiles()).isEqualTo(3L);
        assertThat(stats.totalTrackedBytes()).isEqualTo(6000L);
        assertThat(stats.activeTrackedBytes()).isEqualTo(2000L);
        assertThat(stats.snapshotProtectedCount()).isEqualTo(1L);
        assertThat(stats.countsByStatus()).containsKeys(MediaStatus.values());
        assertThat(stats.countsByStatus().get(MediaStatus.UPLOADING)).isZero();
        assertThat(stats.countsByMediaType()).containsKeys(MediaType.values());
        assertThat(stats.countsByPurpose()).containsKeys(MediaPurpose.values());
        assertThat(stats.outboxCountsByStatus()).containsKeys(MediaDeleteOutboxStatus.values());
        assertThat(stats.outboxCountsByStatus().get(MediaDeleteOutboxStatus.FAILED)).isEqualTo(1L);

        Page<AdminMediaItemResponse> mediaPage = adminMediaService.listMedia(
            MediaStatus.ATTACHED, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaVisibility.PUBLIC,
            false, owner.getId(), "attached", PageRequest.of(0, 10)
        );
        assertThat(mediaPage.getTotalElements()).isEqualTo(1L);
        assertThat(mediaPage.getContent().get(0).id()).isEqualTo(attached.getId());
        assertThat(mediaPage.getContent().get(0).ownerEmail()).isEqualTo(owner.getEmail());

        // Detail when outbox does NOT exist
        AdminMediaDetailResponse attachedDetail = adminMediaService.getMediaDetail(attached.getId());
        assertThat(attachedDetail.owner().email()).isEqualTo(owner.getEmail());
        assertThat(attachedDetail.links()).hasSize(1);
        assertThat(attachedDetail.outbox()).isNull();

        // Detail when outbox DOES exist
        AdminMediaDetailResponse retainedDetail = adminMediaService.getMediaDetail(retained.getId());
        assertThat(retainedDetail.outbox()).isNotNull();
        assertThat(retainedDetail.outbox().status()).isEqualTo(MediaDeleteOutboxStatus.FAILED);

        // Detail missing -> 404 MEDIA_NOT_FOUND
        assertThatThrownBy(() -> adminMediaService.getMediaDetail(999_999_999L))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_NOT_FOUND");

        Page<AdminMediaOutboxItemResponse> outboxPage = adminMediaService.listOutbox(
            MediaDeleteOutboxStatus.FAILED, retained.getId(), failedOutbox.getId(), PageRequest.of(0, 10)
        );
        assertThat(outboxPage.getTotalElements()).isEqualTo(1L);
        assertThat(outboxPage.getContent().get(0).originalFilename()).isEqualTo("retained.png");
    }

    @Test
    void retryOutboxRejectsMissingAndNonFailedStatusesWithoutMutatingStateOrLeases() {
        assertThatThrownBy(() -> adminMediaService.retryOutbox(1L, 999_999_999L))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "OUTBOX_NOT_FOUND");

        MediaFile pendingMedia = saveMedia(MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 100L, false, "p.jpg");
        MediaFile procMedia = saveMedia(MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 100L, false, "proc.jpg");
        MediaFile doneMedia = saveMedia(MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.DELETED, 100L, false, "d.jpg");

        MediaDeleteOutbox pendingOutbox = saveOutbox(pendingMedia, MediaDeleteOutboxStatus.PENDING, 0, null, null);
        MediaDeleteOutbox procOutbox = saveOutbox(procMedia, MediaDeleteOutboxStatus.PROCESSING, 2, null, "active-worker-token");
        MediaDeleteOutbox doneOutbox = saveOutbox(doneMedia, MediaDeleteOutboxStatus.DONE, 1, null, null);

        for (MediaDeleteOutbox invalid : List.of(pendingOutbox, procOutbox, doneOutbox)) {
            assertThatThrownBy(() -> adminMediaService.retryOutbox(1L, invalid.getId()))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", "OUTBOX_INVALID_STATUS");
        }

        MediaDeleteOutbox reloadedProc = outboxRepository.findById(procOutbox.getId()).orElseThrow();
        assertThat(reloadedProc.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PROCESSING);
        assertThat(reloadedProc.getClaimToken()).isEqualTo("active-worker-token");
        assertThat(reloadedProc.getLockedBy()).isEqualTo("worker-1");
        assertThat(reloadedProc.getLockedUntil()).isNotNull();
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void retryOutboxHandlesSafeToDeleteReattachedSnapshotProtectedAndAbortReferencedOutcomes() {
        Logger serviceLogger = (Logger) LoggerFactory.getLogger(AdminMediaService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        serviceLogger.addAppender(appender);

        try {
            // 1. SAFE_TO_DELETE -> PENDING, retryCount = 0, audit log emitted after commit
            MediaFile safeMedia = saveMedia(MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 500L, false, "safe.jpg");
            MediaDeleteOutbox safeOutbox = saveOutbox(safeMedia, MediaDeleteOutboxStatus.FAILED, 10, "Transient error", null);

            AdminMediaOutboxRetryResponse safeResp = adminMediaService.retryOutbox(99L, safeOutbox.getId());
            assertThat(safeResp.previousStatus()).isEqualTo(MediaDeleteOutboxStatus.FAILED);
            assertThat(safeResp.newStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
            assertThat(safeResp.retryCount()).isZero();

            MediaDeleteOutbox reloadedSafe = outboxRepository.findById(safeOutbox.getId()).orElseThrow();
            assertThat(reloadedSafe.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
            assertThat(reloadedSafe.getRetryCount()).isZero();
            assertThat(reloadedSafe.getLastError()).isNull();
            assertThat(reloadedSafe.getClaimToken()).isNull();

            assertThat(appender.list).anyMatch(e -> e.getFormattedMessage().contains("outcome=REQUEUED")
                && e.getFormattedMessage().contains("outboxId=" + safeOutbox.getId()));

            // 2. REATTACHED_ACTIVE -> ATTACHED + DONE
            MediaFile reattachedMedia = saveMedia(MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 500L, false, "reattached.jpg");
            mediaLinkRepository.saveAndFlush(MediaLink.builder()
                .media(reattachedMedia)
                .entityType(MediaEntityType.PRODUCT)
                .entityId(product.getId())
                .displayOrder(0)
                .build());
            MediaDeleteOutbox reattachedOutbox = saveOutbox(reattachedMedia, MediaDeleteOutboxStatus.FAILED, 4, "Old error", null);

            AdminMediaOutboxRetryResponse reattachedResp = adminMediaService.retryOutbox(99L, reattachedOutbox.getId());
            assertThat(reattachedResp.newStatus()).isEqualTo(MediaDeleteOutboxStatus.DONE);
            assertThat(mediaFileRepository.findById(reattachedMedia.getId()).orElseThrow().getStatus())
                .isEqualTo(MediaStatus.ATTACHED);
            assertThat(outboxRepository.findById(reattachedOutbox.getId()).orElseThrow().getStatus())
                .isEqualTo(MediaDeleteOutboxStatus.DONE);

            // 3. RETAIN_SNAPSHOT -> RETAINED + DONE
            MediaFile snapshotMedia = saveMedia(MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 500L, true, "snap.jpg");
            MediaDeleteOutbox snapshotOutbox = saveOutbox(snapshotMedia, MediaDeleteOutboxStatus.FAILED, 3, "Old error", null);

            AdminMediaOutboxRetryResponse snapResp = adminMediaService.retryOutbox(99L, snapshotOutbox.getId());
            assertThat(snapResp.newStatus()).isEqualTo(MediaDeleteOutboxStatus.DONE);
            assertThat(mediaFileRepository.findById(snapshotMedia.getId()).orElseThrow().getStatus())
                .isEqualTo(MediaStatus.RETAINED);
            assertThat(outboxRepository.findById(snapshotOutbox.getId()).orElseThrow().getStatus())
                .isEqualTo(MediaDeleteOutboxStatus.DONE);

            // 4. ABORT_REFERENCED (legacy ProductImage) -> 409, FAILED & retryCount & lastError preserved
            MediaFile legacyMedia = saveMedia(MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 500L, false, "legacy.jpg");
            productImageRepository.saveAndFlush(ProductImage.builder()
                .product(product)
                .imageUrl(PUBLIC_BASE + "/" + legacyMedia.getStorageKey())
                .displayOrder(0)
                .isPrimary(false)
                .build());
            MediaDeleteOutbox legacyOutbox = saveOutbox(legacyMedia, MediaDeleteOutboxStatus.FAILED, 7, "Refused legacy", null);

            assertThatThrownBy(() -> adminMediaService.retryOutbox(99L, legacyOutbox.getId()))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", "MEDIA_STILL_REFERENCED");

            MediaDeleteOutbox reloadedLegacy = outboxRepository.findById(legacyOutbox.getId()).orElseThrow();
            assertThat(reloadedLegacy.getStatus()).isEqualTo(MediaDeleteOutboxStatus.FAILED);
            assertThat(reloadedLegacy.getRetryCount()).isEqualTo(7);
            assertThat(reloadedLegacy.getLastError()).isEqualTo("Refused legacy");

            verify(storageProvider, never()).deleteObject(any(), anyString());
        } finally {
            serviceLogger.detachAppender(appender);
        }
    }

    @Test
    void retryOutboxRollsBackOnDbErrorOrZeroConditionalUpdateWithoutEmittingSuccessAuditLog() {
        Logger serviceLogger = (Logger) LoggerFactory.getLogger(AdminMediaService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        serviceLogger.addAppender(appender);

        try {
            MediaFile media = saveMedia(MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 500L, false, "err.jpg");
            MediaDeleteOutbox outbox = saveOutbox(media, MediaDeleteOutboxStatus.FAILED, 6, "Old fail", null);

            // 1. Safety Gate DB error -> fail-closed & rollback, no REQUEUED log
            doThrow(new DataAccessResourceFailureException("Simulated DB error"))
                .when(referenceSafetyService).verifyBeforePhysicalDelete(any(MediaFile.class));

            try {
                assertThatThrownBy(() -> adminMediaService.retryOutbox(99L, outbox.getId()))
                    .isInstanceOf(DataAccessResourceFailureException.class);
            } finally {
                reset(referenceSafetyService);
            }

            MediaDeleteOutbox afterDbErr = outboxRepository.findById(outbox.getId()).orElseThrow();
            assertThat(afterDbErr.getStatus()).isEqualTo(MediaDeleteOutboxStatus.FAILED);
            assertThat(afterDbErr.getRetryCount()).isEqualTo(6);
            assertThat(appender.list).noneMatch(e -> e.getFormattedMessage().contains("outcome=REQUEUED"));
            assertThat(appender.list).anyMatch(e -> e.getFormattedMessage().contains("outcome=ERROR_ROLLED_BACK"));

            // 2. Conditional update returns 0 -> throws 409 and does NOT emit REQUEUED
            appender.list.clear();
            doReturn(0).when(outboxRepository).requeueFailedIfFailed(any(), any());
            try {
                assertThatThrownBy(() -> adminMediaService.retryOutbox(99L, outbox.getId()))
                    .isInstanceOf(BusinessException.class)
                    .hasFieldOrPropertyWithValue("errorCode", "OUTBOX_INVALID_STATUS");
            } finally {
                reset(outboxRepository);
            }

            assertThat(appender.list).noneMatch(e -> e.getFormattedMessage().contains("outcome=REQUEUED"));
            verify(storageProvider, never()).deleteObject(any(), anyString());
        } finally {
            serviceLogger.detachAppender(appender);
        }
    }

    private MediaFile saveMedia(
        MediaVisibility visibility,
        MediaPurpose purpose,
        MediaType mediaType,
        MediaStatus status,
        long sizeBytes,
        boolean snapshotProtected,
        String filename
    ) {
        String prefix = visibility == MediaVisibility.PUBLIC ? "public/" : "private/";
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(visibility)
            .purpose(purpose)
            .mediaType(mediaType)
            .storageKey(prefix + purpose.name().toLowerCase().replace('_', '-') + "/" + UUID.randomUUID() + ".dat")
            .originalFilename(filename)
            .mimeType(mediaType == MediaType.IMAGE ? "image/jpeg" : "video/mp4")
            .sizeBytes(sizeBytes)
            .uploadToken("secret-upload-token")
            .snapshotProtected(snapshotProtected)
            .status(status)
            .deletedAt(status == MediaStatus.DELETED ? LocalDateTime.now() : null)
            .build());
    }

    private MediaDeleteOutbox saveOutbox(
        MediaFile media,
        MediaDeleteOutboxStatus status,
        int retryCount,
        String lastError,
        String claimToken
    ) {
        return outboxRepository.saveAndFlush(MediaDeleteOutbox.builder()
            .media(media)
            .visibility(media.getVisibility())
            .storageKey(media.getStorageKey())
            .status(status)
            .retryCount(retryCount)
            .nextRetryAt(LocalDateTime.now().minusMinutes(5))
            .claimToken(claimToken)
            .lockedUntil(claimToken != null ? LocalDateTime.now().plusMinutes(5) : null)
            .lockedBy(claimToken != null ? "worker-1" : null)
            .lastError(lastError)
            .build());
    }
}
