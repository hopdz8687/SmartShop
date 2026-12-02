package com.smartshop.modules.media;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.service.ProductService;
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
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.video.entity.Video;
import com.smartshop.modules.video.repository.VideoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest
class MediaLinkServiceIntegrationTest {

    @Autowired
    private MediaLinkService mediaLinkService;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @MockitoSpyBean
    private MediaLinkRepository mediaLinkRepository;

    @MockitoSpyBean
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductService productService;

    @Autowired
    private VideoRepository videoRepository;

    @MockitoBean
    private StorageProvider storageProvider;

    private User sellerA;
    private User userB;
    private Store storeA;
    private Product productA;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        sellerA = userRepository.save(User.builder()
            .email("link-seller-a-" + suffix + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Seller A")
            .status(UserStatus.ACTIVE)
            .build());

        userB = userRepository.save(User.builder()
            .email("link-user-b-" + suffix + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("User B")
            .status(UserStatus.ACTIVE)
            .build());

        storeA = storeRepository.save(Store.builder()
            .user(sellerA)
            .storeName("Store A " + suffix)
            .slug("store-a-" + suffix)
            .status(StoreStatus.ACTIVE)
            .build());

        Category category = categoryRepository.save(Category.builder()
            .name("Cat " + suffix)
            .slug("cat-" + suffix)
            .status(CategoryStatus.ACTIVE)
            .build());

        productA = productRepository.save(Product.builder()
            .store(storeA)
            .category(category)
            .name("Product A " + suffix)
            .slug("product-a-" + suffix)
            .status(ProductStatus.ACTIVE)
            .build());
    }

    @Test
    void attachesPendingMediaSuccessfullyAndClearsExpiresAt() {
        MediaFile media1 = createMedia(sellerA, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, false);
        MediaFile media2 = createMedia(sellerA, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, false);

        List<MediaLink> links = mediaLinkService.attachMedia(
            sellerA.getId(),
            MediaEntityType.PRODUCT,
            productA.getId(),
            List.of(new MediaAttachItem(media2.getId(), 2), new MediaAttachItem(media1.getId(), 1))
        );

        assertThat(links).hasSize(2);
        MediaFile updated1 = mediaFileRepository.findById(media1.getId()).orElseThrow();
        MediaFile updated2 = mediaFileRepository.findById(media2.getId()).orElseThrow();
        assertThat(updated1.getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(updated1.getExpiresAt()).isNull();
        assertThat(updated2.getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(updated2.getExpiresAt()).isNull();

        List<MediaLink> ordered = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT,
            productA.getId()
        );
        assertThat(ordered).extracting(l -> l.getMedia().getId()).containsExactly(media1.getId(), media2.getId());
        verifyNoInteractions(storageProvider);
    }

    @Test
    void rejectsNonPendingAttachMediaStatuses() {
        for (MediaStatus status : new MediaStatus[]{
            MediaStatus.ATTACHED,
            MediaStatus.UPLOADING,
            MediaStatus.PENDING_DELETE,
            MediaStatus.DELETED,
            MediaStatus.RETAINED
        }) {
            MediaFile media = createMedia(sellerA, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, status, false);
            assertThatThrownBy(() -> mediaLinkService.attachMedia(
                sellerA.getId(),
                MediaEntityType.PRODUCT,
                productA.getId(),
                List.of(new MediaAttachItem(media.getId(), 0))
            ))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", "MEDIA_INVALID_STATUS");
        }
        verifyNoInteractions(storageProvider);
    }

    @Test
    void rejectsMediaOwnedByAnotherUserAndUnauthorizedEntityOwnership() {
        MediaFile mediaOwnedByB = createMedia(userB, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, false);
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            sellerA.getId(),
            MediaEntityType.PRODUCT,
            productA.getId(),
            List.of(new MediaAttachItem(mediaOwnedByB.getId(), 0))
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "ACCESS_DENIED");

        MediaFile storeLogoOfB = createMedia(userB, MediaPurpose.STORE_LOGO, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, false);
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            userB.getId(),
            MediaEntityType.STORE,
            storeA.getId(),
            List.of(new MediaAttachItem(storeLogoOfB.getId(), 0))
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "ACCESS_DENIED");

        assertThat(mediaFileRepository.findById(mediaOwnedByB.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_ATTACH);
        assertThat(mediaFileRepository.findById(storeLogoOfB.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_ATTACH);
        verifyNoInteractions(storageProvider);
    }

    @Test
    void rejectsIncompatiblePurposeEntityTypeAndUnsupportedReviews() {
        MediaFile avatarMedia = createMedia(sellerA, MediaPurpose.USER_AVATAR, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, false);
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            sellerA.getId(),
            MediaEntityType.PRODUCT,
            productA.getId(),
            List.of(new MediaAttachItem(avatarMedia.getId(), 0))
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_PURPOSE_ENTITY_MISMATCH");

        MediaFile reviewMedia = createMedia(sellerA, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, false);
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            sellerA.getId(),
            MediaEntityType.PRODUCT_REVIEW,
            999999L,
            List.of(new MediaAttachItem(reviewMedia.getId(), 0))
        ))
            .isInstanceOf(com.smartshop.common.exception.ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_NOT_FOUND");

        verifyNoInteractions(storageProvider);
    }

    @Test
    void detachWithNoRemainingReferencesSetsPendingDeleteAndCreatesOutboxInSameTransaction() {
        MediaFile media = createMedia(sellerA, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, false);
        mediaLinkService.attachMedia(
            sellerA.getId(),
            MediaEntityType.PRODUCT,
            productA.getId(),
            List.of(new MediaAttachItem(media.getId(), 0))
        );

        mediaLinkService.detachMedia(
            sellerA.getId(),
            MediaEntityType.PRODUCT,
            productA.getId(),
            List.of(media.getId())
        );

        MediaFile detached = mediaFileRepository.findById(media.getId()).orElseThrow();
        assertThat(detached.getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(mediaLinkRepository.existsByMediaId(media.getId())).isFalse();

        MediaDeleteOutbox outbox = outboxRepository.findByMediaId(media.getId()).orElseThrow();
        assertThat(outbox.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
        assertThat(outbox.getStorageKey()).isEqualTo(media.getStorageKey());
        verifyNoInteractions(storageProvider);
    }

    @Test
    void detachWithSnapshotProtectionTransitionsToRetainedWithoutOutbox() {
        MediaFile media = createMedia(sellerA, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, true);
        mediaLinkService.attachMedia(
            sellerA.getId(),
            MediaEntityType.PRODUCT,
            productA.getId(),
            List.of(new MediaAttachItem(media.getId(), 0))
        );

        mediaLinkService.detachMedia(
            sellerA.getId(),
            MediaEntityType.PRODUCT,
            productA.getId(),
            List.of(media.getId())
        );

        MediaFile retained = mediaFileRepository.findById(media.getId()).orElseThrow();
        assertThat(retained.getStatus()).isEqualTo(MediaStatus.RETAINED);
        assertThat(mediaLinkRepository.existsByMediaId(media.getId())).isFalse();
        assertThat(outboxRepository.existsByMediaId(media.getId())).isFalse();
        verifyNoInteractions(storageProvider);
    }

    @Test
    void detachWhileOtherReferencesRemainKeepsAttachedStatus() {
        MediaFile media = createMedia(sellerA, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, false);
        mediaLinkService.attachMedia(
            sellerA.getId(),
            MediaEntityType.PRODUCT,
            productA.getId(),
            List.of(new MediaAttachItem(media.getId(), 0))
        );

        Product anotherProduct = productRepository.save(Product.builder()
            .store(storeA)
            .category(productA.getCategory())
            .name("Product B")
            .slug("product-b-" + UUID.randomUUID().toString().substring(0, 8))
            .status(ProductStatus.ACTIVE)
            .build());
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(mediaFileRepository.findById(media.getId()).orElseThrow())
            .entityType(MediaEntityType.PRODUCT)
            .entityId(anotherProduct.getId())
            .displayOrder(0)
            .build());

        mediaLinkService.detachMedia(
            sellerA.getId(),
            MediaEntityType.PRODUCT,
            productA.getId(),
            List.of(media.getId())
        );

        assertThat(mediaFileRepository.findById(media.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(mediaLinkRepository.existsByMediaId(media.getId())).isTrue();
        assertThat(outboxRepository.existsByMediaId(media.getId())).isFalse();
        verifyNoInteractions(storageProvider);
    }

    @Test
    void rollsBackAttachWhenMediaLinkPersistenceFails() {
        MediaFile media = createMedia(sellerA, MediaPurpose.USER_AVATAR, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, false);
        doThrow(new DataAccessResourceFailureException("Simulated MediaLink failure"))
            .when(mediaLinkRepository).saveAllAndFlush(anyList());

        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            sellerA.getId(),
            MediaEntityType.USER,
            sellerA.getId(),
            List.of(new MediaAttachItem(media.getId(), 0))
        )).isInstanceOf(DataAccessResourceFailureException.class);

        MediaFile rolledBack = mediaFileRepository.findById(media.getId()).orElseThrow();
        assertThat(rolledBack.getStatus()).isEqualTo(MediaStatus.PENDING_ATTACH);
        assertThat(rolledBack.getExpiresAt()).isNotNull();
        assertThat(mediaLinkRepository.existsByMediaId(media.getId())).isFalse();
        verifyNoInteractions(storageProvider);
    }

    @Test
    void rollsBackDetachWhenOutboxPersistenceFails() {
        MediaFile media = createMedia(sellerA, MediaPurpose.USER_AVATAR, MediaType.IMAGE, MediaStatus.PENDING_ATTACH, false);
        mediaLinkService.attachMedia(
            sellerA.getId(),
            MediaEntityType.USER,
            sellerA.getId(),
            List.of(new MediaAttachItem(media.getId(), 0))
        );

        doThrow(new DataAccessResourceFailureException("Simulated Outbox failure"))
            .when(outboxRepository).saveAllAndFlush(anyList());

        assertThatThrownBy(() -> mediaLinkService.detachMedia(
            sellerA.getId(),
            MediaEntityType.USER,
            sellerA.getId(),
            List.of(media.getId())
        )).isInstanceOf(DataAccessResourceFailureException.class);

        MediaFile rolledBack = mediaFileRepository.findById(media.getId()).orElseThrow();
        assertThat(rolledBack.getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(mediaLinkRepository.existsByMediaId(media.getId())).isTrue();
        assertThat(outboxRepository.existsByMediaId(media.getId())).isFalse();
        verifyNoInteractions(storageProvider);
    }

    @Test
    void attachesAndDetachesVideoShoppingMediaForVideoEntity() {
        MediaFile videoMedia = createMedia(userB, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.PENDING_ATTACH, false);
        Video targetVideo = videoRepository.saveAndFlush(Video.builder()
            .user(userB)
            .caption("Owned by userB")
            .build());
        Long videoId = targetVideo.getId();

        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            userB.getId(),
            MediaEntityType.VIDEO,
            999999999L,
            List.of(new MediaAttachItem(videoMedia.getId(), 0))
        )).isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "VIDEO_NOT_FOUND");

        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            sellerA.getId(),
            MediaEntityType.VIDEO,
            videoId,
            List.of(new MediaAttachItem(createMedia(sellerA, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.PENDING_ATTACH, false).getId(), 0))
        )).isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "ACCESS_DENIED");

        List<MediaLink> links = mediaLinkService.attachMedia(
            userB.getId(),
            MediaEntityType.VIDEO,
            videoId,
            List.of(new MediaAttachItem(videoMedia.getId(), 0))
        );
        assertThat(links).hasSize(1);
        assertThat(mediaFileRepository.findById(videoMedia.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);

        MediaFile secondVideo = createMedia(userB, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.PENDING_ATTACH, false);
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            userB.getId(),
            MediaEntityType.VIDEO,
            videoId,
            List.of(new MediaAttachItem(secondVideo.getId(), 0))
        )).isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_ATTACHMENT_LIMIT_EXCEEDED");

        MediaFile reviewVideo = createMedia(userB, MediaPurpose.PRODUCT_REVIEW, MediaType.VIDEO, MediaStatus.PENDING_ATTACH, false);
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            userB.getId(),
            MediaEntityType.VIDEO,
            videoId,
            List.of(new MediaAttachItem(reviewVideo.getId(), 0))
        )).isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_PURPOSE_ENTITY_MISMATCH");

        assertThatThrownBy(() -> mediaLinkService.detachMedia(
            sellerA.getId(),
            MediaEntityType.VIDEO,
            videoId,
            List.of(videoMedia.getId())
        )).isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "ACCESS_DENIED");

        mediaLinkService.detachMedia(userB.getId(), MediaEntityType.VIDEO, videoId, List.of(videoMedia.getId()));
        assertThat(mediaLinkRepository.existsByMediaId(videoMedia.getId())).isFalse();
        assertThat(mediaFileRepository.findById(videoMedia.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(videoMedia.getId())).isTrue();
    }

    @Test
    void validatesProductAndStoreEligibilityAcrossStores() {
        Product crossStore = productService.getEligiblePublicProduct(productA.getId());
        assertThat(crossStore.getId()).isEqualTo(productA.getId());

        productA.setStatus(ProductStatus.INACTIVE);
        productRepository.saveAndFlush(productA);
        assertThatThrownBy(() -> productService.getEligiblePublicProduct(productA.getId()))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "PRODUCT_NOT_FOUND");

        productA.setStatus(ProductStatus.ACTIVE);
        productRepository.saveAndFlush(productA);

        storeA.setStatus(StoreStatus.SUSPENDED);
        storeRepository.saveAndFlush(storeA);
        assertThatThrownBy(() -> productService.getEligiblePublicProduct(productA.getId()))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "PRODUCT_NOT_FOUND");

        storeA.setStatus(StoreStatus.ACTIVE);
        storeA.setDeletedAt(LocalDateTime.now());
        storeRepository.saveAndFlush(storeA);
        assertThatThrownBy(() -> productService.getEligiblePublicProduct(productA.getId()))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "PRODUCT_NOT_FOUND");
    }

    private MediaFile createMedia(
        User owner,
        MediaPurpose purpose,
        MediaType mediaType,
        MediaStatus status,
        boolean snapshotProtected
    ) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(purpose == MediaPurpose.RETURN_EVIDENCE ? MediaVisibility.PRIVATE : MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(mediaType)
            .storageKey("public/" + UUID.randomUUID() + ".jpg")
            .originalFilename("img.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .snapshotProtected(snapshotProtected)
            .status(status)
            .expiresAt(status == MediaStatus.PENDING_ATTACH ? LocalDateTime.now().plusHours(24) : null)
            .uploadToken(status == MediaStatus.UPLOADING ? "tok-" + UUID.randomUUID() : null)
            .build());
    }
}
