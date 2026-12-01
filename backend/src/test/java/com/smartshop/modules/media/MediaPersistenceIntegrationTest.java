package com.smartshop.modules.media;

import com.smartshop.modules.media.config.MediaR2Properties;
import com.smartshop.modules.media.config.MediaUploadProperties;
import com.smartshop.modules.media.storage.MediaStorageException;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.media.storage.UnconfiguredStorageProvider;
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
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class MediaPersistenceIntegrationTest {

    @Autowired
    private MediaR2Properties mediaR2Properties;

    @Autowired
    private MediaUploadProperties mediaUploadProperties;

    @Autowired
    private StorageProvider storageProvider;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private MediaDeleteOutboxRepository mediaDeleteOutboxRepository;

    @Autowired
    private EntityManager entityManager;

    @Test
    void contextLoadsWithoutR2CredentialsAndBindsMediaProperties() {
        assertThat(mediaR2Properties.isEnabled()).isFalse();
        assertThat(mediaR2Properties.getUploadTimeoutSeconds()).isEqualTo(300);
        assertThat(mediaUploadProperties.getMaxImageBytes()).isEqualTo(5_242_880L);
        assertThat(mediaUploadProperties.getMaxVideoBytes()).isEqualTo(52_428_800L);
        assertThat(storageProvider).isInstanceOf(UnconfiguredStorageProvider.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> storageProvider.buildPublicUrl("products/a.jpg"))
            .isInstanceOf(MediaStorageException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_STORAGE_NOT_CONFIGURED");
    }

    @Test
    void persistsAndQueriesMediaFileLinkAndDeleteOutbox() {
        User owner = userRepository.save(User.builder()
            .email("media-test-" + UUID.randomUUID() + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Media Test User")
            .status(UserStatus.ACTIVE)
            .build());

        LocalDateTime expiresAt = LocalDateTime.now().plusMinutes(15).withNano(0);
        String storageKey = "public/products/test-" + UUID.randomUUID() + ".webp";

        MediaFile mediaFile = mediaFileRepository.save(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(MediaPurpose.PRODUCT_IMAGE)
            .mediaType(MediaType.IMAGE)
            .storageKey(storageKey)
            .originalFilename("product.webp")
            .mimeType("image/webp")
            .sizeBytes(204_800L)
            .checksumSha256("a".repeat(64))
            .snapshotProtected(false)
            .status(MediaStatus.UPLOADING)
            .uploadToken("tok-" + UUID.randomUUID())
            .expiresAt(expiresAt)
            .build());

        MediaLink mediaLink = mediaLinkRepository.save(MediaLink.builder()
            .media(mediaFile)
            .entityType(MediaEntityType.PRODUCT)
            .entityId(999L)
            .displayOrder(1)
            .build());

        LocalDateTime lockedUntil = LocalDateTime.now().plusMinutes(5).withNano(0);
        MediaDeleteOutbox outbox = mediaDeleteOutboxRepository.save(MediaDeleteOutbox.builder()
            .media(mediaFile)
            .visibility(MediaVisibility.PUBLIC)
            .storageKey(storageKey)
            .status(MediaDeleteOutboxStatus.PENDING)
            .retryCount(0)
            .nextRetryAt(LocalDateTime.now().minusSeconds(5))
            .claimToken("claim-" + UUID.randomUUID())
            .lockedUntil(lockedUntil)
            .lockedBy("worker-1")
            .build());

        entityManager.flush();
        entityManager.clear();

        MediaFile loadedFile = mediaFileRepository.findByStorageKey(storageKey).orElseThrow();
        assertThat(loadedFile.getId()).isEqualTo(mediaFile.getId());
        assertThat(loadedFile.getStorageProvider()).isEqualTo(StorageProviderType.CLOUDFLARE_R2);
        assertThat(loadedFile.getVisibility()).isEqualTo(MediaVisibility.PUBLIC);
        assertThat(loadedFile.getPurpose()).isEqualTo(MediaPurpose.PRODUCT_IMAGE);
        assertThat(loadedFile.getMediaType()).isEqualTo(MediaType.IMAGE);
        assertThat(loadedFile.getStatus()).isEqualTo(MediaStatus.UPLOADING);
        assertThat(loadedFile.getUploadToken()).startsWith("tok-");
        assertThat(loadedFile.getSnapshotProtected()).isFalse();
        assertThat(loadedFile.getCreatedAt()).isNotNull();
        assertThat(loadedFile.getUpdatedAt()).isNotNull();

        assertThat(mediaFileRepository.findAllByIdInForUpdateOrderByIdAsc(List.of(loadedFile.getId())))
            .hasSize(1);
        assertThat(mediaFileRepository.countByOwnerIdAndStatusIn(
            owner.getId(),
            List.of(MediaStatus.UPLOADING, MediaStatus.PENDING_ATTACH)
        )).isEqualTo(1L);
        assertThat(mediaFileRepository.sumSizeBytesByOwnerIdAndStatusIn(
            owner.getId(),
            List.of(MediaStatus.UPLOADING, MediaStatus.PENDING_ATTACH)
        )).isEqualTo(204_800L);

        List<MediaLink> links = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT,
            999L
        );
        assertThat(links).hasSize(1);
        assertThat(links.getFirst().getId()).isEqualTo(mediaLink.getId());
        assertThat(mediaLinkRepository.existsByMediaId(loadedFile.getId())).isTrue();

        MediaDeleteOutbox loadedOutbox = mediaDeleteOutboxRepository.findByMediaId(loadedFile.getId()).orElseThrow();
        assertThat(loadedOutbox.getId()).isEqualTo(outbox.getId());
        assertThat(loadedOutbox.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
        assertThat(loadedOutbox.getClaimToken()).startsWith("claim-");
        assertThat(loadedOutbox.getLockedBy()).isEqualTo("worker-1");
        assertThat(loadedOutbox.getLockedUntil()).isEqualTo(lockedUntil);
        assertThat(mediaDeleteOutboxRepository.existsByMediaId(loadedFile.getId())).isTrue();
        assertThat(mediaDeleteOutboxRepository.findReadyIdsByStatus(
            MediaDeleteOutboxStatus.PENDING,
            LocalDateTime.now(),
            PageRequest.of(0, 10)
        )).contains(loadedOutbox.getId());
    }
}
