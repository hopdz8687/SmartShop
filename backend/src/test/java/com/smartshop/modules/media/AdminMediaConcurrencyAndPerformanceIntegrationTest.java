package com.smartshop.modules.media;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.media.dto.AdminMediaDetailResponse;
import com.smartshop.modules.media.dto.AdminMediaItemResponse;
import com.smartshop.modules.media.dto.AdminMediaOutboxItemResponse;
import com.smartshop.modules.media.dto.AdminMediaOutboxRetryResponse;
import com.smartshop.modules.media.dto.AdminMediaStatsResponse;
import com.smartshop.modules.media.dto.MediaAttachItem;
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
import com.smartshop.modules.media.service.MediaDeleteOutboxService;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = {
    "app.media.r2.public-base-url=https://cdn.smartshop.test",
    "spring.jpa.properties.hibernate.generate_statistics=true"
})
class AdminMediaConcurrencyAndPerformanceIntegrationTest {

    private static final Logger log = (Logger) LoggerFactory.getLogger(AdminMediaConcurrencyAndPerformanceIntegrationTest.class);
    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired
    private AdminMediaService adminMediaService;

    @Autowired
    private MediaLinkService mediaLinkService;

    @Autowired
    private MediaDeleteOutboxService outboxService;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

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
            .email("conc-owner-" + UUID.randomUUID() + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Concurrency Tester")
            .status(UserStatus.ACTIVE)
            .build());
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(owner)
            .storeName("Conc Store " + UUID.randomUUID().toString().substring(0, 6))
            .slug("conc-store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
        Category category = categoryRepository.saveAndFlush(Category.builder()
            .name("Conc Cat " + UUID.randomUUID().toString().substring(0, 6))
            .slug("conc-cat-" + UUID.randomUUID().toString().substring(0, 8))
            .status(CategoryStatus.ACTIVE)
            .build());
        product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(category)
            .name("Conc Product")
            .slug("conc-prod-" + UUID.randomUUID().toString().substring(0, 8))
            .status(ProductStatus.ACTIVE)
            .build());
    }

    @Test
    void verifiesMariaDbInnoDbEnvironment() {
        String version = jdbcTemplate.queryForObject("SELECT VERSION()", String.class);
        String isolation;
        try {
            isolation = jdbcTemplate.queryForObject("SELECT @@tx_isolation", String.class);
        } catch (RuntimeException ex) {
            isolation = jdbcTemplate.queryForObject("SELECT @@transaction_isolation", String.class);
        }
        List<Map<String, Object>> tables = jdbcTemplate.queryForList(
            "SHOW TABLE STATUS WHERE Name IN ('media_files', 'media_links', 'media_delete_outbox')"
        );

        log.info("TEST_ENV version={}, isolation={}, tables={}", version, isolation, tables.size());
        assertThat(version).isNotBlank();
        assertThat(isolation).isEqualToIgnoringCase("REPEATABLE-READ");
        assertThat(tables).hasSize(3);
        for (Map<String, Object> table : tables) {
            assertThat(String.valueOf(table.get("Engine"))).isEqualToIgnoringCase("InnoDB");
        }
    }

    @Test
    void concurrentAdminRetryAllowsOnlyOneSuccessAndRejectsSecondWith409() throws Exception {
        MediaFile media = saveMedia(MediaStatus.PENDING_DELETE, 1024L, "conc-retry.jpg");
        MediaDeleteOutbox outbox = saveOutbox(media, MediaDeleteOutboxStatus.FAILED, 10, LocalDateTime.now().minusMinutes(5), "R2 503");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Object> f1 = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    return adminMediaService.retryOutbox(101L, outbox.getId());
                } catch (RuntimeException ex) {
                    return ex;
                }
            });
            Future<Object> f2 = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    return adminMediaService.retryOutbox(102L, outbox.getId());
                } catch (RuntimeException ex) {
                    return ex;
                }
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            Object r1 = f1.get(15, TimeUnit.SECONDS);
            Object r2 = f2.get(15, TimeUnit.SECONDS);

            List<Object> results = List.of(r1, r2);
            long successes = results.stream().filter(AdminMediaOutboxRetryResponse.class::isInstance).count();
            long conflicts = results.stream()
                .filter(BusinessException.class::isInstance)
                .map(BusinessException.class::cast)
                .filter(ex -> "OUTBOX_INVALID_STATUS".equals(ex.getErrorCode()))
                .count();

            assertThat(successes).isEqualTo(1L);
            assertThat(conflicts).isEqualTo(1L);
        } finally {
            pool.shutdownNow();
        }

        // Verify in a fresh transaction
        transactionTemplate.executeWithoutResult(status -> {
            MediaDeleteOutbox reloaded = outboxRepository.findById(outbox.getId()).orElseThrow();
            assertThat(reloaded.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
            assertThat(reloaded.getRetryCount()).isZero();
            assertThat(reloaded.getLastError()).isNull();
        });
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void concurrentRetryOutboxAndAttachMediaNeverDeadlocksAndPreservesInvariants() throws Exception {
        // Scenario 1: Outbox starts as PENDING within grace period -> attachMedia succeeds and deletes PENDING outbox; retryOutbox rejects cleanly
        for (int round = 0; round < 3; round++) {
            final int displayOrder = round;
            MediaFile media = saveMedia(MediaStatus.PENDING_DELETE, 1024L, "conc-attach-pend-" + round + ".jpg");
            MediaDeleteOutbox outbox = saveOutbox(
                media,
                MediaDeleteOutboxStatus.PENDING,
                0,
                LocalDateTime.now(APP_ZONE).plusMinutes(60),
                null
            );

            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            try {
                Future<Object> retryFuture = pool.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    try {
                        return adminMediaService.retryOutbox(101L, outbox.getId());
                    } catch (RuntimeException ex) {
                        return ex;
                    }
                });
                Future<Object> attachFuture = pool.submit(() -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    try {
                        return mediaLinkService.attachMedia(
                            owner.getId(),
                            MediaEntityType.PRODUCT,
                            product.getId(),
                            List.of(new MediaAttachItem(media.getId(), displayOrder))
                        );
                    } catch (RuntimeException ex) {
                        return ex;
                    }
                });

                assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
                start.countDown();

                Object retryResult = retryFuture.get(15, TimeUnit.SECONDS);
                Object attachResult = attachFuture.get(15, TimeUnit.SECONDS);

                assertThat(attachResult).isInstanceOf(List.class);
                assertThat(retryResult).isInstanceOfAny(BusinessException.class, ResourceNotFoundException.class);
            } finally {
                pool.shutdownNow();
            }

            transactionTemplate.executeWithoutResult(status -> {
                assertThat(mediaLinkRepository.existsByMediaId(media.getId())).isTrue();
                assertThat(mediaFileRepository.findById(media.getId()).orElseThrow().getStatus())
                    .isEqualTo(MediaStatus.ATTACHED);
                assertThat(outboxRepository.findByMediaId(media.getId())).isEmpty();
            });
        }

        // Scenario 2: Outbox starts as FAILED -> both lock media_files first, zero deadlock; retry requeues FAILED->PENDING while attach rejects
        MediaFile failedMedia = saveMedia(MediaStatus.PENDING_DELETE, 1024L, "conc-attach-fail.jpg");
        MediaDeleteOutbox failedOutbox = saveOutbox(failedMedia, MediaDeleteOutboxStatus.FAILED, 5, LocalDateTime.now().minusMinutes(5), "Err");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Object> retryFuture = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    return adminMediaService.retryOutbox(101L, failedOutbox.getId());
                } catch (RuntimeException ex) {
                    return ex;
                }
            });
            Future<Object> attachFuture = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                try {
                    return mediaLinkService.attachMedia(
                        owner.getId(),
                        MediaEntityType.PRODUCT,
                        product.getId(),
                        List.of(new MediaAttachItem(failedMedia.getId(), 9))
                    );
                } catch (RuntimeException ex) {
                    return ex;
                }
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            Object retryResult = retryFuture.get(15, TimeUnit.SECONDS);
            Object attachResult = attachFuture.get(15, TimeUnit.SECONDS);

            assertThat(retryResult).isInstanceOf(AdminMediaOutboxRetryResponse.class);
            assertThat(attachResult).isInstanceOf(BusinessException.class);
        } finally {
            pool.shutdownNow();
        }
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void concurrentRetryOutboxAndWorkerProcessOutboxBatchNeverDeadlocksOrDeletesProtectedMedia() throws Exception {
        // Worker runs at T - 10s: duePending (T - 5m) is due, while failedOutbox requeued at T has nextRetryAt = T > (T - 10s)
        Clock workerClock = Clock.fixed(Instant.now().minusSeconds(10), APP_ZONE);
        MediaFile failedMedia = saveMedia(MediaStatus.PENDING_DELETE, 1024L, "conc-worker-failed.jpg");
        MediaDeleteOutbox failedOutbox = saveOutbox(failedMedia, MediaDeleteOutboxStatus.FAILED, 10, LocalDateTime.now(APP_ZONE).minusMinutes(5), "Err");

        MediaFile duePendingMedia = saveMedia(MediaStatus.PENDING_DELETE, 1024L, "conc-worker-due.jpg");
        MediaDeleteOutbox duePendingOutbox = saveOutbox(duePendingMedia, MediaDeleteOutboxStatus.PENDING, 0, LocalDateTime.now(APP_ZONE).minusMinutes(5), null);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Object> adminFuture = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return adminMediaService.retryOutbox(101L, failedOutbox.getId());
            });
            Future<Integer> workerFuture = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return outboxService.processOutboxBatch(workerClock, "worker-conc");
            });

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            Object adminResult = adminFuture.get(15, TimeUnit.SECONDS);
            Integer workerProcessed = workerFuture.get(15, TimeUnit.SECONDS);

            assertThat(adminResult).isInstanceOf(AdminMediaOutboxRetryResponse.class);
            assertThat(workerProcessed).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }

        // Verify both records in a fresh transaction
        transactionTemplate.executeWithoutResult(status -> {
            MediaDeleteOutbox reloadedDueOutbox = outboxRepository.findById(duePendingOutbox.getId()).orElseThrow();
            assertThat(reloadedDueOutbox.getStatus()).isEqualTo(MediaDeleteOutboxStatus.DONE);
            MediaFile reloadedDueMedia = mediaFileRepository.findById(duePendingMedia.getId()).orElseThrow();
            assertThat(reloadedDueMedia.getStatus()).isEqualTo(MediaStatus.DELETED);

            MediaDeleteOutbox reloadedFailedOutbox = outboxRepository.findById(failedOutbox.getId()).orElseThrow();
            assertThat(reloadedFailedOutbox.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
            assertThat(reloadedFailedOutbox.getRetryCount()).isZero();
            assertThat(reloadedFailedOutbox.getClaimToken()).isNull();
            assertThat(reloadedFailedOutbox.getLockedUntil()).isNull();
            assertThat(reloadedFailedOutbox.getLockedBy()).isNull();
            assertThat(reloadedFailedOutbox.getLastError()).isNull();

            MediaFile reloadedFailedMedia = mediaFileRepository.findById(failedMedia.getId()).orElseThrow();
            assertThat(reloadedFailedMedia.getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        });

        verify(storageProvider, times(1)).deleteObject(MediaVisibility.PUBLIC, duePendingMedia.getStorageKey());
        verify(storageProvider, never()).deleteObject(MediaVisibility.PUBLIC, failedMedia.getStorageKey());
    }

    @Test
    void measuresQueryCountsToVerifyConstantQueryBehaviorWithoutNPlusOne() {
        List<MediaFile> files = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            MediaFile mf = saveMedia(MediaStatus.PENDING_DELETE, 1000L + i, "perf-" + i + ".jpg");
            files.add(mf);
            saveOutbox(mf, MediaDeleteOutboxStatus.FAILED, 1, LocalDateTime.now().minusMinutes(1), "err");
        }
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(files.get(0))
            .entityType(MediaEntityType.PRODUCT)
            .entityId(product.getId())
            .displayOrder(0)
            .build());

        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);

        // Compare listMedia page size 2 vs size 10 (must NOT grow linearly with N)
        stats.clear();
        Page<AdminMediaItemResponse> mediaPage2 = adminMediaService.listMedia(null, null, null, null, null, null, null, PageRequest.of(0, 2));
        long mediaQueriesSize2 = stats.getPrepareStatementCount();

        stats.clear();
        Page<AdminMediaItemResponse> mediaPage10 = adminMediaService.listMedia(null, null, null, null, null, null, null, PageRequest.of(0, 10));
        long mediaQueriesSize10 = stats.getPrepareStatementCount();

        assertThat(mediaPage2.getContent()).hasSize(2);
        assertThat(mediaPage10.getContent()).hasSize(10);
        assertThat(mediaQueriesSize10).isEqualTo(mediaQueriesSize2);

        // Compare listOutbox page size 2 vs size 10 (must NOT grow linearly with N)
        stats.clear();
        Page<AdminMediaOutboxItemResponse> outboxPage2 = adminMediaService.listOutbox(null, null, null, PageRequest.of(0, 2));
        long outboxQueriesSize2 = stats.getPrepareStatementCount();

        stats.clear();
        Page<AdminMediaOutboxItemResponse> outboxPage10 = adminMediaService.listOutbox(null, null, null, PageRequest.of(0, 10));
        long outboxQueriesSize10 = stats.getPrepareStatementCount();

        assertThat(outboxPage2.getContent()).hasSize(2);
        assertThat(outboxPage10.getContent()).hasSize(10);
        assertThat(outboxQueriesSize10).isEqualTo(outboxQueriesSize2);

        // Detail query count
        stats.clear();
        AdminMediaDetailResponse detail = adminMediaService.getMediaDetail(files.get(0).getId());
        long detailQueries = stats.getPrepareStatementCount();
        assertThat(detail.links()).hasSize(1);
        assertThat(detailQueries).isLessThanOrEqualTo(4L);

        // Stats aggregate query count
        stats.clear();
        AdminMediaStatsResponse aggStats = adminMediaService.getStats();
        long statsQueries = stats.getPrepareStatementCount();
        assertThat(aggStats.totalFiles()).isEqualTo(10L);
        assertThat(statsQueries).isLessThanOrEqualTo(6L);

        log.info(
            "QUERY_PERF_METRICS mediaSize2={}, mediaSize10={}, outboxSize2={}, outboxSize10={}, detail={}, stats={}",
            mediaQueriesSize2, mediaQueriesSize10, outboxQueriesSize2, outboxQueriesSize10, detailQueries, statsQueries
        );
    }

    private MediaFile saveMedia(MediaStatus status, long sizeBytes, String filename) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(MediaPurpose.PRODUCT_IMAGE)
            .mediaType(MediaType.IMAGE)
            .storageKey("public/product-image/" + UUID.randomUUID() + ".jpg")
            .originalFilename(filename)
            .mimeType("image/jpeg")
            .sizeBytes(sizeBytes)
            .uploadToken("secret-upload-token")
            .snapshotProtected(false)
            .status(status)
            .build());
    }

    private MediaDeleteOutbox saveOutbox(
        MediaFile media,
        MediaDeleteOutboxStatus status,
        int retryCount,
        LocalDateTime nextRetryAt,
        String lastError
    ) {
        return outboxRepository.saveAndFlush(MediaDeleteOutbox.builder()
            .media(media)
            .visibility(media.getVisibility())
            .storageKey(media.getStorageKey())
            .status(status)
            .retryCount(retryCount)
            .nextRetryAt(nextRetryAt)
            .lastError(lastError)
            .build());
    }
}
