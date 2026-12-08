package com.smartshop.modules.media;

import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductImage;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.media.r2.public-base-url=https://cdn.smartshop.test")
class AdminMediaControllerIntegrationTest {

    private static final String PUBLIC_BASE = "https://cdn.smartshop.test";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductImageRepository productImageRepository;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;
    private User admin;
    private User customer;
    private Product product;
    private String adminToken;
    private String customerToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        jdbcTemplate.execute("DELETE FROM media_delete_outbox");
        jdbcTemplate.execute("DELETE FROM media_links");
        jdbcTemplate.execute("DELETE FROM media_files");

        admin = createUserWithRole("ADMIN", "Admin Controller");
        customer = createUserWithRole("CUSTOMER", "Customer User");
        adminToken = jwtService.generateToken(admin.getId(), admin.getEmail(), List.of("ADMIN"), 0);
        customerToken = jwtService.generateToken(customer.getId(), customer.getEmail(), List.of("CUSTOMER"), 0);

        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(admin)
            .storeName("Ctrl Media Store " + UUID.randomUUID().toString().substring(0, 6))
            .slug("ctrl-media-store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
        Category category = categoryRepository.saveAndFlush(Category.builder()
            .name("Ctrl Media Cat " + UUID.randomUUID().toString().substring(0, 6))
            .slug("ctrl-media-cat-" + UUID.randomUUID().toString().substring(0, 8))
            .status(CategoryStatus.ACTIVE)
            .build());
        product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(category)
            .name("Ctrl Media Product")
            .slug("ctrl-media-prod-" + UUID.randomUUID().toString().substring(0, 8))
            .status(ProductStatus.ACTIVE)
            .build());
    }

    @Test
    void enforcesAuthenticationAndAdminRoleAcrossAllFiveEndpoints() throws Exception {
        MediaFile media = saveMedia(customer, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 1000L, "sec.jpg");
        MediaDeleteOutbox outbox = saveOutbox(media, MediaDeleteOutboxStatus.FAILED, 10, "err", null);

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/admin/media/stats")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/media")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/media/{id}", media.getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/media/outbox")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/admin/media/outbox/{id}/retry", outbox.getId())).andExpect(status().isUnauthorized());

        // Non-admin (CUSTOMER) -> 403
        mockMvc.perform(get("/api/v1/admin/media/stats").header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/media").header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/media/{id}", media.getId()).header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/media/outbox").header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/media/outbox/{id}/retry", outbox.getId())
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden());
    }

    @Test
    void readEndpointsSupportStatsFilteringValidationAndHideSensitiveFields() throws Exception {
        MediaFile attached = saveMedia(customer, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.ATTACHED, 1500L, "hero-image.jpg");
        MediaFile privateEvidence = saveMedia(customer, MediaVisibility.PRIVATE, MediaPurpose.RETURN_EVIDENCE, MediaType.VIDEO, MediaStatus.PENDING_DELETE, 3500L, "evidence.mp4");

        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(attached)
            .entityType(MediaEntityType.PRODUCT)
            .entityId(product.getId())
            .displayOrder(0)
            .build());
        MediaDeleteOutbox outbox = saveOutbox(privateEvidence, MediaDeleteOutboxStatus.FAILED, 5, "502", "internal-claim-token-secret");

        // 1. Stats
        mockMvc.perform(get("/api/v1/admin/media/stats")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.totalFiles").value(2))
            .andExpect(jsonPath("$.data.totalTrackedBytes").value(5000))
            .andExpect(jsonPath("$.data.activeTrackedBytes").value(5000))
            .andExpect(jsonPath("$.data.outboxCountsByStatus.FAILED").value(1));

        // 2. Media list with filter + whitelisted sort
        MvcResult listResult = mockMvc.perform(get("/api/v1/admin/media")
                .header("Authorization", "Bearer " + adminToken)
                .param("status", "ATTACHED")
                .param("purpose", "PRODUCT_IMAGE")
                .param("keyword", "hero")
                .param("page", "0")
                .param("size", "10")
                .param("sort", "sizeBytes,asc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(attached.getId()))
            .andReturn();
        assertThat(listResult.getResponse().getContentAsString())
            .doesNotContain("secret-upload-token")
            .doesNotContain("signedUrl");

        // 3. Pagination & sort & enum validation
        mockMvc.perform(get("/api/v1/admin/media")
                .header("Authorization", "Bearer " + adminToken)
                .param("size", "101"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST_PARAMETER"));

        mockMvc.perform(get("/api/v1/admin/media")
                .header("Authorization", "Bearer " + adminToken)
                .param("page", "-1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST_PARAMETER"));

        mockMvc.perform(get("/api/v1/admin/media")
                .header("Authorization", "Bearer " + adminToken)
                .param("sort", "uploadToken,asc"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_SORT_FIELD"));

        mockMvc.perform(get("/api/v1/admin/media")
                .header("Authorization", "Bearer " + adminToken)
                .param("status", "NOT_A_VALID_STATUS"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST_PARAMETER"));

        // 4. Media detail (success & 404 & no sensitive fields)
        MvcResult detailResult = mockMvc.perform(get("/api/v1/admin/media/{mediaId}", privateEvidence.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(privateEvidence.getId()))
            .andExpect(jsonPath("$.data.owner.userId").value(customer.getId()))
            .andExpect(jsonPath("$.data.outbox.id").value(outbox.getId()))
            .andReturn();
        assertThat(detailResult.getResponse().getContentAsString())
            .doesNotContain("secret-upload-token")
            .doesNotContain("internal-claim-token-secret")
            .doesNotContain("signedUrl");

        mockMvc.perform(get("/api/v1/admin/media/{mediaId}", 999_999_999L)
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_NOT_FOUND"));

        // 5. Outbox list
        MvcResult outboxResult = mockMvc.perform(get("/api/v1/admin/media/outbox")
                .header("Authorization", "Bearer " + adminToken)
                .param("status", "FAILED")
                .param("mediaId", String.valueOf(privateEvidence.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(outbox.getId()))
            .andReturn();
        assertThat(outboxResult.getResponse().getContentAsString())
            .doesNotContain("internal-claim-token-secret");
    }

    @Test
    void retryEndpointHandlesFailedPendingProcessingMissingAndLegacyReferencedSafely() throws Exception {
        MediaFile failedSafe = saveMedia(customer, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 500L, "safe.jpg");
        MediaDeleteOutbox failedOutbox = saveOutbox(failedSafe, MediaDeleteOutboxStatus.FAILED, 10, "Transient 503", null);

        MediaFile pendingMedia = saveMedia(customer, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 500L, "pend.jpg");
        MediaDeleteOutbox pendingOutbox = saveOutbox(pendingMedia, MediaDeleteOutboxStatus.PENDING, 0, null, null);

        MediaFile procMedia = saveMedia(customer, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 500L, "proc.jpg");
        MediaDeleteOutbox procOutbox = saveOutbox(procMedia, MediaDeleteOutboxStatus.PROCESSING, 3, null, "worker-lease-token");

        MediaFile legacyMedia = saveMedia(customer, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, 500L, "legacy.jpg");
        productImageRepository.saveAndFlush(ProductImage.builder()
            .product(product)
            .imageUrl(PUBLIC_BASE + "/" + legacyMedia.getStorageKey())
            .displayOrder(0)
            .isPrimary(false)
            .build());
        MediaDeleteOutbox legacyOutbox = saveOutbox(legacyMedia, MediaDeleteOutboxStatus.FAILED, 4, "Blocked", null);

        // 1. Retry FAILED -> 200 OK, PENDING, retryCount=0 (query param adminUserId ignored, uses JWT principal)
        mockMvc.perform(post("/api/v1/admin/media/outbox/{outboxId}/retry", failedOutbox.getId())
                .header("Authorization", "Bearer " + adminToken)
                .param("adminUserId", "12345"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.outboxId").value(failedOutbox.getId()))
            .andExpect(jsonPath("$.data.previousStatus").value("FAILED"))
            .andExpect(jsonPath("$.data.newStatus").value("PENDING"))
            .andExpect(jsonPath("$.data.retryCount").value(0));

        // 2. Retry PENDING -> 409
        mockMvc.perform(post("/api/v1/admin/media/outbox/{outboxId}/retry", pendingOutbox.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("OUTBOX_INVALID_STATUS"));

        // 3. Retry PROCESSING -> 409 and preserves claimToken/lease
        mockMvc.perform(post("/api/v1/admin/media/outbox/{outboxId}/retry", procOutbox.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("OUTBOX_INVALID_STATUS"));

        MediaDeleteOutbox reloadedProc = outboxRepository.findById(procOutbox.getId()).orElseThrow();
        assertThat(reloadedProc.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PROCESSING);
        assertThat(reloadedProc.getClaimToken()).isEqualTo("worker-lease-token");

        // 4. Retry missing outbox -> 404
        mockMvc.perform(post("/api/v1/admin/media/outbox/{outboxId}/retry", 999_999_999L)
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("OUTBOX_NOT_FOUND"));

        // 5. Retry legacy referenced -> 409 MEDIA_STILL_REFERENCED
        mockMvc.perform(post("/api/v1/admin/media/outbox/{outboxId}/retry", legacyOutbox.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_STILL_REFERENCED"));

        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    private User createUserWithRole(String roleName, String fullName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email(roleName.toLowerCase() + "-ctrl-" + UUID.randomUUID() + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName(fullName)
            .status(UserStatus.ACTIVE)
            .emailVerified(Boolean.TRUE)
            .tokenVersion(0)
            .build());
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private MediaFile saveMedia(
        User owner,
        MediaVisibility visibility,
        MediaPurpose purpose,
        MediaType mediaType,
        MediaStatus status,
        long sizeBytes,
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
            .snapshotProtected(false)
            .status(status)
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
