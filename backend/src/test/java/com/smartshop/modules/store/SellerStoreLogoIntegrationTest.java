package com.smartshop.modules.store;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import com.smartshop.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.media.r2.public-base-url=https://cdn.smartshop.test")
class SellerStoreLogoIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    private User seller;
    private User otherSeller;
    private Store store;
    private String sellerToken;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0, String.class));

        seller = createUserWithRole("SELLER", "Seller Owner");
        otherSeller = createUserWithRole("SELLER", "Other Seller");
        store = storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("Test Store " + UUID.randomUUID().toString().substring(0, 6))
            .slug("test-store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
        sellerToken = jwtService.generateToken(seller.getId(), seller.getEmail(), List.of("SELLER"));
    }

    @Test
    void storeLogoLifecycleAttachReplaceIdempotentRollbackAndPreserveOtherPurposes() throws Exception {
        MediaFile firstLogo = createImageMedia(seller, MediaPurpose.STORE_LOGO, MediaStatus.PENDING_ATTACH);
        String expectedFirstUrl = "https://cdn.smartshop.test/" + firstLogo.getStorageKey();

        // 1. Attach logo successfully
        mockMvc.perform(put("/api/v1/seller/stores/me/logo")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", firstLogo.getId()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.logoUrl").value(expectedFirstUrl));

        assertThat(mediaFileRepository.findById(firstLogo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(storeRepository.findById(store.getId()).orElseThrow().getLogoUrl())
            .isEqualTo(expectedFirstUrl);

        // Attach a STORE_COVER link to verify logo replacement does not detach other purposes
        MediaFile storeCover = createImageMedia(seller, MediaPurpose.STORE_COVER, MediaStatus.ATTACHED);
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(storeCover)
            .entityType(MediaEntityType.STORE)
            .entityId(store.getId())
            .displayOrder(0)
            .build());

        // 2. Idempotent re-submit with same mediaId does not create duplicate links or outbox entries
        mockMvc.perform(put("/api/v1/seller/stores/me/logo")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", firstLogo.getId()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.logoUrl").value(expectedFirstUrl));

        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.STORE,
            store.getId()
        )).hasSize(2);
        assertThat(outboxRepository.existsByMediaId(firstLogo.getId())).isFalse();

        // 3. Reject media not owned by seller & roll back keeping firstLogo intact
        MediaFile otherUserMedia = createImageMedia(otherSeller, MediaPurpose.STORE_LOGO, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(put("/api/v1/seller/stores/me/logo")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", otherUserMedia.getId()))))
            .andExpect(status().isForbidden());

        assertThat(storeRepository.findById(store.getId()).orElseThrow().getLogoUrl()).isEqualTo(expectedFirstUrl);
        assertThat(mediaFileRepository.findById(firstLogo.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(firstLogo.getId())).isFalse();

        // 4. Reject wrong purpose (e.g. USER_AVATAR) & roll back keeping firstLogo intact
        MediaFile wrongPurpose = createImageMedia(seller, MediaPurpose.USER_AVATAR, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(put("/api/v1/seller/stores/me/logo")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", wrongPurpose.getId()))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_PURPOSE_ENTITY_MISMATCH"));

        assertThat(storeRepository.findById(store.getId()).orElseThrow().getLogoUrl()).isEqualTo(expectedFirstUrl);
        assertThat(mediaFileRepository.findById(firstLogo.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(firstLogo.getId())).isFalse();

        // 5. Replace old logo with new logo -> firstLogo detached & queued to outbox, STORE_COVER untouched
        MediaFile secondLogo = createImageMedia(seller, MediaPurpose.STORE_LOGO, MediaStatus.PENDING_ATTACH);
        String expectedSecondUrl = "https://cdn.smartshop.test/" + secondLogo.getStorageKey();

        mockMvc.perform(put("/api/v1/seller/stores/me/logo")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", secondLogo.getId()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.logoUrl").value(expectedSecondUrl));

        assertThat(storeRepository.findById(store.getId()).orElseThrow().getLogoUrl()).isEqualTo(expectedSecondUrl);
        assertThat(mediaFileRepository.findById(firstLogo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(firstLogo.getId())).isTrue();
        assertThat(mediaFileRepository.findById(secondLogo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);

        // Verify STORE_COVER link was not detached
        List<MediaLink> remainingLinks = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.STORE,
            store.getId()
        );
        assertThat(remainingLinks).extracting(link -> link.getMedia().getId())
            .containsExactlyInAnyOrder(secondLogo.getId(), storeCover.getId());
    }

    @Test
    void legacyUpdateMyStoreSynchronizesStoreLogoAcrossUnchangedReplaceClearExternalInvalidAndProtectedCases() throws Exception {
        MediaFile firstLogo = createImageMedia(seller, MediaPurpose.STORE_LOGO, MediaStatus.PENDING_ATTACH);
        String firstUrl = "https://cdn.smartshop.test/" + firstLogo.getStorageKey();

        mockMvc.perform(put("/api/v1/seller/stores/me/logo")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", firstLogo.getId()))))
            .andExpect(status().isOk());

        MediaFile storeCover = createImageMedia(seller, MediaPurpose.STORE_COVER, MediaStatus.ATTACHED);
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(storeCover)
            .entityType(MediaEntityType.STORE)
            .entityId(store.getId())
            .displayOrder(0)
            .build());

        // 1. Unchanged logoUrl -> no detach, no outbox
        mockMvc.perform(put("/api/v1/seller/stores/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "storeName", "Updated Store Name",
                    "logoUrl", firstUrl
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.logoUrl").value(firstUrl));

        assertThat(mediaFileRepository.findById(firstLogo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(firstLogo.getId())).isFalse();

        // 2. Invalid new R2 logo (owned by otherSeller, wrong purpose, missing key) -> rejected & rolls back keeping firstLogo intact
        MediaFile otherOwnerLogo = createImageMedia(otherSeller, MediaPurpose.STORE_LOGO, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(put("/api/v1/seller/stores/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "storeName", "Updated Store Name",
                    "logoUrl", "https://cdn.smartshop.test/" + otherOwnerLogo.getStorageKey()
                ))))
            .andExpect(status().isForbidden());

        MediaFile wrongPurposeLogo = createImageMedia(seller, MediaPurpose.USER_AVATAR, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(put("/api/v1/seller/stores/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "storeName", "Updated Store Name",
                    "logoUrl", "https://cdn.smartshop.test/" + wrongPurposeLogo.getStorageKey()
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_PURPOSE_ENTITY_MISMATCH"));

        mockMvc.perform(put("/api/v1/seller/stores/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "storeName", "Updated Store Name",
                    "logoUrl", "https://cdn.smartshop.test/public/store_logo/missing-key.webp"
                ))))
            .andExpect(status().isNotFound());

        assertThat(storeRepository.findById(store.getId()).orElseThrow().getLogoUrl()).isEqualTo(firstUrl);
        assertThat(mediaFileRepository.findById(firstLogo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(firstLogo.getId())).isFalse();

        // 3. Replace R2 logo with another R2 logo via legacy endpoint
        MediaFile secondLogo = createImageMedia(seller, MediaPurpose.STORE_LOGO, MediaStatus.PENDING_ATTACH);
        String secondUrl = "https://cdn.smartshop.test/" + secondLogo.getStorageKey();

        mockMvc.perform(put("/api/v1/seller/stores/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "storeName", "Updated Store Name",
                    "logoUrl", secondUrl
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.logoUrl").value(secondUrl));

        assertThat(storeRepository.findById(store.getId()).orElseThrow().getLogoUrl()).isEqualTo(secondUrl);
        assertThat(mediaFileRepository.findById(firstLogo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(firstLogo.getId())).isTrue();
        assertThat(mediaFileRepository.findById(secondLogo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);

        // 4. Replace R2 logo with external URL -> detaches secondLogo, does NOT create fake link/outbox for external URL
        String externalUrl = "https://external.cdn.example.com/store-logo.png";
        mockMvc.perform(put("/api/v1/seller/stores/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "storeName", "Updated Store Name",
                    "logoUrl", externalUrl
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.logoUrl").value(externalUrl));

        assertThat(storeRepository.findById(store.getId()).orElseThrow().getLogoUrl()).isEqualTo(externalUrl);
        assertThat(mediaFileRepository.findById(secondLogo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(secondLogo.getId())).isTrue();
        assertThat(mediaFileRepository.findByStorageKey(externalUrl)).isEmpty();

        // 5. Attach a snapshot-protected third logo and clear logoUrl via legacy endpoint -> RETAINED without outbox, STORE_COVER untouched
        MediaFile protectedLogo = createImageMedia(seller, MediaPurpose.STORE_LOGO, MediaStatus.PENDING_ATTACH);
        protectedLogo.setSnapshotProtected(true);
        mediaFileRepository.saveAndFlush(protectedLogo);
        String protectedUrl = "https://cdn.smartshop.test/" + protectedLogo.getStorageKey();

        mockMvc.perform(put("/api/v1/seller/stores/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "storeName", "Updated Store Name",
                    "logoUrl", protectedUrl
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.logoUrl").value(protectedUrl));

        mockMvc.perform(put("/api/v1/seller/stores/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "storeName", "Updated Store Name",
                    "logoUrl", ""
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.logoUrl").isEmpty());

        assertThat(storeRepository.findById(store.getId()).orElseThrow().getLogoUrl()).isNull();
        assertThat(mediaFileRepository.findById(protectedLogo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.RETAINED);
        assertThat(outboxRepository.existsByMediaId(protectedLogo.getId())).isFalse();

        List<MediaLink> finalLinks = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.STORE,
            store.getId()
        );
        assertThat(finalLinks).extracting(link -> link.getMedia().getId())
            .containsExactly(storeCover.getId());
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void legacyUpdateMyStoreDetachesStaleStoreLogoLinksWhenTargetMediaAlreadyLinked() throws Exception {
        MediaFile logoA = createImageMedia(seller, MediaPurpose.STORE_LOGO, MediaStatus.ATTACHED);
        MediaFile logoB = createImageMedia(seller, MediaPurpose.STORE_LOGO, MediaStatus.ATTACHED);
        MediaFile storeCover = createImageMedia(seller, MediaPurpose.STORE_COVER, MediaStatus.ATTACHED);

        String urlA = "https://cdn.smartshop.test/" + logoA.getStorageKey();
        String urlB = "https://cdn.smartshop.test/" + logoB.getStorageKey();
        store.setLogoUrl(urlA);
        storeRepository.saveAndFlush(store);

        mediaLinkRepository.saveAllAndFlush(List.of(
            MediaLink.builder().media(logoA).entityType(MediaEntityType.STORE).entityId(store.getId()).displayOrder(0).build(),
            MediaLink.builder().media(logoB).entityType(MediaEntityType.STORE).entityId(store.getId()).displayOrder(1).build(),
            MediaLink.builder().media(storeCover).entityType(MediaEntityType.STORE).entityId(store.getId()).displayOrder(0).build()
        ));

        mockMvc.perform(put("/api/v1/seller/stores/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "storeName", "Store With Stale Logo",
                    "logoUrl", urlB
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.logoUrl").value(urlB));

        assertThat(storeRepository.findById(store.getId()).orElseThrow().getLogoUrl()).isEqualTo(urlB);
        assertThat(mediaLinkRepository.existsByMediaId(logoB.getId())).isTrue();
        assertThat(mediaFileRepository.findById(logoB.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(logoB.getId())).isFalse();

        assertThat(mediaLinkRepository.existsByMediaId(logoA.getId())).isFalse();
        assertThat(mediaFileRepository.findById(logoA.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(logoA.getId())).isTrue();

        List<MediaLink> remainingLinks = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.STORE,
            store.getId()
        );
        assertThat(remainingLinks).extracting(link -> link.getMedia().getId())
            .containsExactlyInAnyOrder(logoB.getId(), storeCover.getId());
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void legacyUpdateMyStoreRejectsInvalidMediaStatusAndRollsBackWithoutDetachingOldLogo() throws Exception {
        MediaFile oldLogo = createImageMedia(seller, MediaPurpose.STORE_LOGO, MediaStatus.PENDING_ATTACH);
        String oldUrl = "https://cdn.smartshop.test/" + oldLogo.getStorageKey();

        mockMvc.perform(put("/api/v1/seller/stores/me/logo")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", oldLogo.getId()))))
            .andExpect(status().isOk());

        MediaFile uploadingLogo = createImageMedia(seller, MediaPurpose.STORE_LOGO, MediaStatus.UPLOADING);
        String uploadingUrl = "https://cdn.smartshop.test/" + uploadingLogo.getStorageKey();

        mockMvc.perform(put("/api/v1/seller/stores/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "storeName", "Rollback Store",
                    "logoUrl", uploadingUrl
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_INVALID_STATUS"));

        assertThat(storeRepository.findById(store.getId()).orElseThrow().getLogoUrl()).isEqualTo(oldUrl);
        assertThat(mediaLinkRepository.existsByMediaId(oldLogo.getId())).isTrue();
        assertThat(mediaFileRepository.findById(oldLogo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(oldLogo.getId())).isFalse();
        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    private User createUserWithRole(String roleName, String fullName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = User.builder()
            .email(UUID.randomUUID() + "@test.com")
            .passwordHash("hashed-password")
            .fullName(fullName)
            .status(UserStatus.ACTIVE)
            .build();
        user = userRepository.saveAndFlush(user);
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private MediaFile createImageMedia(User owner, MediaPurpose purpose, MediaStatus status) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(MediaType.IMAGE)
            .mimeType("image/webp")
            .originalFilename("logo.webp")
            .storageKey("public/" + purpose.name().toLowerCase() + "/" + UUID.randomUUID() + ".webp")
            .sizeBytes(1024L)
            .checksumSha256("abc123")
            .status(status)
            .expiresAt(status == MediaStatus.ATTACHED ? null : LocalDateTime.now().plusHours(24))
            .build());
    }
}
