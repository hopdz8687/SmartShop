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
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class AdminMediaRepositoryIntegrationTest {

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User ownerA;
    private User ownerB;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM media_delete_outbox");
        jdbcTemplate.execute("DELETE FROM media_links");
        jdbcTemplate.execute("DELETE FROM media_files");

        ownerA = createUser("admin-repo-a");
        ownerB = createUser("admin-repo-b");
    }

    @Test
    void aggregatesCountsAndBytesCorrectlyAcrossStatusesTypesPurposesAndOutbox() {
        saveMedia(ownerA, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.ATTACHED, 1000L, false, "a.jpg");
        saveMedia(ownerA, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.RETAINED, 2500L, true, "b.jpg");
        MediaFile pendingDelete = saveMedia(ownerB, MediaVisibility.PRIVATE, MediaPurpose.RETURN_EVIDENCE, MediaType.VIDEO, MediaStatus.PENDING_DELETE, 5000L, false, "c.mp4");
        MediaFile deleted = saveMedia(ownerB, MediaVisibility.PUBLIC, MediaPurpose.USER_AVATAR, MediaType.IMAGE, MediaStatus.DELETED, 3000L, false, "d.jpg");

        saveOutbox(pendingDelete, MediaDeleteOutboxStatus.FAILED, 10, "R2 timeout", "token-fail");
        saveOutbox(deleted, MediaDeleteOutboxStatus.DONE, 1, null, null);

        Map<MediaStatus, MediaFileRepository.StatusStatsProjection> byStatus = mediaFileRepository.aggregateStatsByStatus()
            .stream()
            .collect(Collectors.toMap(MediaFileRepository.StatusStatsProjection::getStatus, p -> p));

        assertThat(byStatus.get(MediaStatus.ATTACHED).getFileCount()).isEqualTo(1L);
        assertThat(byStatus.get(MediaStatus.ATTACHED).getTotalBytes()).isEqualTo(1000L);
        assertThat(byStatus.get(MediaStatus.RETAINED).getTotalBytes()).isEqualTo(2500L);
        assertThat(byStatus.get(MediaStatus.PENDING_DELETE).getTotalBytes()).isEqualTo(5000L);
        assertThat(byStatus.get(MediaStatus.DELETED).getTotalBytes()).isEqualTo(3000L);

        long totalTracked = byStatus.values().stream().mapToLong(MediaFileRepository.StatusStatsProjection::getTotalBytes).sum();
        long activeTracked = byStatus.entrySet().stream()
            .filter(e -> e.getKey() != MediaStatus.DELETED)
            .mapToLong(e -> e.getValue().getTotalBytes())
            .sum();
        assertThat(totalTracked).isEqualTo(11500L);
        assertThat(activeTracked).isEqualTo(8500L);
        assertThat(mediaFileRepository.countBySnapshotProtectedTrue()).isEqualTo(1L);

        Map<MediaType, MediaFileRepository.MediaTypeStatsProjection> byType = mediaFileRepository.aggregateStatsByMediaType()
            .stream()
            .collect(Collectors.toMap(MediaFileRepository.MediaTypeStatsProjection::getMediaType, p -> p));
        assertThat(byType.get(MediaType.IMAGE).getFileCount()).isEqualTo(3L);
        assertThat(byType.get(MediaType.IMAGE).getTotalBytes()).isEqualTo(6500L);
        assertThat(byType.get(MediaType.VIDEO).getFileCount()).isEqualTo(1L);
        assertThat(byType.get(MediaType.VIDEO).getTotalBytes()).isEqualTo(5000L);

        Map<MediaPurpose, Long> byPurpose = mediaFileRepository.aggregateStatsByPurpose()
            .stream()
            .collect(Collectors.toMap(MediaFileRepository.PurposeStatsProjection::getPurpose, MediaFileRepository.PurposeStatsProjection::getFileCount));
        assertThat(byPurpose.get(MediaPurpose.PRODUCT_IMAGE)).isEqualTo(2L);
        assertThat(byPurpose.get(MediaPurpose.RETURN_EVIDENCE)).isEqualTo(1L);
        assertThat(byPurpose.get(MediaPurpose.USER_AVATAR)).isEqualTo(1L);

        Map<MediaDeleteOutboxStatus, Long> outboxByStatus = outboxRepository.aggregateCountsByStatus()
            .stream()
            .collect(Collectors.toMap(MediaDeleteOutboxRepository.OutboxStatusCountProjection::getStatus, MediaDeleteOutboxRepository.OutboxStatusCountProjection::getEntryCount));
        assertThat(outboxByStatus.get(MediaDeleteOutboxStatus.FAILED)).isEqualTo(1L);
        assertThat(outboxByStatus.get(MediaDeleteOutboxStatus.DONE)).isEqualTo(1L);
    }

    @Test
    void filtersPaginatesSortsAndFetchesDetailWithoutLazyFailure() {
        MediaFile target = saveMedia(ownerA, MediaVisibility.PUBLIC, MediaPurpose.SOCIAL_POST, MediaType.IMAGE, MediaStatus.ATTACHED, 1500L, false, "HeroBanner.png");
        saveMedia(ownerA, MediaVisibility.PRIVATE, MediaPurpose.CHAT_MEDIA, MediaType.VIDEO, MediaStatus.PENDING_ATTACH, 9000L, false, "clip.mp4");
        saveMedia(ownerB, MediaVisibility.PUBLIC, MediaPurpose.SOCIAL_POST, MediaType.IMAGE, MediaStatus.ATTACHED, 2000L, true, "banner-2.png");

        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(target)
            .entityType(MediaEntityType.SOCIAL_POST)
            .entityId(101L)
            .displayOrder(0)
            .build());
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(target)
            .entityType(MediaEntityType.SOCIAL_POST)
            .entityId(102L)
            .displayOrder(1)
            .build());

        Page<MediaFile> filtered = mediaFileRepository.findForAdmin(
            MediaStatus.ATTACHED,
            MediaPurpose.SOCIAL_POST,
            MediaType.IMAGE,
            MediaVisibility.PUBLIC,
            null,
            null,
            null,
            "banner",
            PageRequest.of(0, 1, Sort.by(Sort.Direction.ASC, "sizeBytes"))
        );
        assertThat(filtered.getTotalElements()).isEqualTo(2L);
        assertThat(filtered.getContent()).hasSize(1);
        assertThat(filtered.getContent().get(0).getId()).isEqualTo(target.getId());
        assertThat(filtered.getContent().get(0).getOwner().getEmail()).isEqualTo(ownerA.getEmail());

        // Search by numeric ID
        Page<MediaFile> byId = mediaFileRepository.findForAdmin(
            null, null, null, null, null, null,
            target.getId(), String.valueOf(target.getId()),
            PageRequest.of(0, 10)
        );
        assertThat(byId.getTotalElements()).isEqualTo(1L);
        assertThat(byId.getContent().get(0).getId()).isEqualTo(target.getId());

        MediaFile detail = mediaFileRepository.findWithOwnerById(target.getId()).orElseThrow();
        assertThat(detail.getOwner().getFullName()).isEqualTo(ownerA.getFullName());

        List<MediaLink> links = mediaLinkRepository.findByMediaIdOrderByIdAsc(target.getId());
        assertThat(links).extracting(MediaLink::getEntityId).containsExactly(101L, 102L);
    }

    @Test
    void outboxFiltersLockAndConditionalRequeueOnlyAffectsFailed() {
        MediaFile failedMedia = saveMedia(ownerA, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 1024L, false, "fail.jpg");
        MediaFile processingMedia = saveMedia(ownerA, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 1024L, false, "proc.jpg");
        MediaFile pendingMedia = saveMedia(ownerA, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 1024L, false, "pend.jpg");
        MediaFile doneMedia = saveMedia(ownerA, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.DELETED, 1024L, false, "done.jpg");

        MediaDeleteOutbox failedOutbox = saveOutbox(failedMedia, MediaDeleteOutboxStatus.FAILED, 10, "502 Bad Gateway", null);
        MediaDeleteOutbox processingOutbox = saveOutbox(processingMedia, MediaDeleteOutboxStatus.PROCESSING, 2, null, "worker-claim-123");
        MediaDeleteOutbox pendingOutbox = saveOutbox(pendingMedia, MediaDeleteOutboxStatus.PENDING, 0, null, null);
        MediaDeleteOutbox doneOutbox = saveOutbox(doneMedia, MediaDeleteOutboxStatus.DONE, 1, null, null);

        Page<MediaDeleteOutbox> failedPage = outboxRepository.findForAdmin(
            MediaDeleteOutboxStatus.FAILED,
            failedMedia.getId(),
            failedOutbox.getId(),
            PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "id"))
        );
        assertThat(failedPage.getTotalElements()).isEqualTo(1L);
        assertThat(failedPage.getContent().get(0).getMedia().getOriginalFilename()).isEqualTo("fail.jpg");

        MediaDeleteOutbox withMedia = outboxRepository.findWithMediaById(failedOutbox.getId()).orElseThrow();
        assertThat(withMedia.getMedia().getId()).isEqualTo(failedMedia.getId());

        LocalDateTime retryAt = LocalDateTime.now();
        transactionTemplate.executeWithoutResult(status -> {
            MediaDeleteOutbox locked = outboxRepository.lockByIdForUpdate(failedOutbox.getId()).orElseThrow();
            assertThat(locked.getStatus()).isEqualTo(MediaDeleteOutboxStatus.FAILED);

            int updatedFailed = outboxRepository.requeueFailedIfFailed(failedOutbox.getId(), retryAt);
            assertThat(updatedFailed).isEqualTo(1);

            // Non-FAILED rows must NOT be updated
            assertThat(outboxRepository.requeueFailedIfFailed(processingOutbox.getId(), retryAt)).isZero();
            assertThat(outboxRepository.requeueFailedIfFailed(pendingOutbox.getId(), retryAt)).isZero();
            assertThat(outboxRepository.requeueFailedIfFailed(doneOutbox.getId(), retryAt)).isZero();
        });

        MediaDeleteOutbox reloadedFailed = outboxRepository.findById(failedOutbox.getId()).orElseThrow();
        assertThat(reloadedFailed.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
        assertThat(reloadedFailed.getRetryCount()).isZero();
        assertThat(reloadedFailed.getLastError()).isNull();
        assertThat(reloadedFailed.getClaimToken()).isNull();
        assertThat(reloadedFailed.getLockedUntil()).isNull();
        assertThat(reloadedFailed.getLockedBy()).isNull();

        MediaDeleteOutbox reloadedProcessing = outboxRepository.findById(processingOutbox.getId()).orElseThrow();
        assertThat(reloadedProcessing.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PROCESSING);
        assertThat(reloadedProcessing.getClaimToken()).isEqualTo("worker-claim-123");
    }

    private User createUser(String prefix) {
        return userRepository.saveAndFlush(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Name " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
    }

    private MediaFile saveMedia(
        User owner,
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
