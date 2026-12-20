package com.smartshop.modules.catalog;

import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductImage;
import com.smartshop.modules.catalog.entity.ProductModerationAction;
import com.smartshop.modules.catalog.entity.ProductModerationLog;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.catalog.repository.ProductModerationLogRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaReferenceSafetyService;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AdminProductIntegrationTest {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private ProductImageRepository imageRepository;
    @Autowired private ProductModerationLogRepository logRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
    @Autowired private MediaReferenceSafetyService safetyService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean private StorageProvider storageProvider;

    private MockMvc mockMvc;

    private final List<Long> createdProductIds = new ArrayList<>();
    private final List<Long> createdMediaIds = new ArrayList<>();
    private final List<Long> createdStoreIds = new ArrayList<>();
    private final List<Long> createdCategoryIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        for (Long productId : createdProductIds) {
            jdbcTemplate.update("DELETE FROM product_moderation_logs WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM media_links WHERE entity_type = 'PRODUCT' AND entity_id = ?", productId);
            jdbcTemplate.update("DELETE FROM product_images WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM product_variants WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        }
        createdProductIds.clear();

        for (Long mediaId : createdMediaIds) {
            jdbcTemplate.update("DELETE FROM media_delete_outbox WHERE media_id = ?", mediaId);
            jdbcTemplate.update("DELETE FROM media_links WHERE media_id = ?", mediaId);
            jdbcTemplate.update("DELETE FROM media_files WHERE id = ?", mediaId);
        }
        createdMediaIds.clear();

        for (Long storeId : createdStoreIds) {
            jdbcTemplate.update("DELETE FROM stores WHERE id = ?", storeId);
        }
        createdStoreIds.clear();

        for (Long categoryId : createdCategoryIds) {
            jdbcTemplate.update("DELETE FROM categories WHERE id = ?", categoryId);
        }
        createdCategoryIds.clear();

        for (Long uid : createdUserIds) {
            jdbcTemplate.update("DELETE FROM product_moderation_logs WHERE actor_user_id = ?", uid);
        }
        if (!createdUserIds.isEmpty()) {
            userRoleRepository.deleteAll(
                userRoleRepository.findAll().stream()
                    .filter(ur -> createdUserIds.contains(ur.getUser().getId()))
                    .toList()
            );
            userRepository.deleteAllById(createdUserIds);
            createdUserIds.clear();
        }
    }

    private User createUser(String roleName, String fullName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email("admin-prod-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Pass@1234"))
            .fullName(fullName)
            .status(UserStatus.ACTIVE)
            .build());
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        createdUserIds.add(user.getId());
        return user;
    }

    private Store createStore(User seller, String name) {
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName(name)
            .slug("store-" + UUID.randomUUID())
            .status(StoreStatus.ACTIVE)
            .build());
        createdStoreIds.add(store.getId());
        return store;
    }

    private Category createCategory(String name) {
        Category cat = categoryRepository.saveAndFlush(Category.builder()
            .name(name)
            .slug("cat-" + UUID.randomUUID())
            .status(CategoryStatus.ACTIVE)
            .build());
        createdCategoryIds.add(cat.getId());
        return cat;
    }

    private Product createProduct(Store store, Category category, String name, String brand, ProductStatus status, String sku, BigDecimal price) {
        Product product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(category)
            .name(name)
            .slug("prod-" + UUID.randomUUID())
            .brand(brand)
            .status(status)
            .build());
        createdProductIds.add(product.getId());

        variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .sku(sku)
            .variantName("Default")
            .price(price)
            .stockQuantity(10)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());
        return product;
    }

    private MediaFile attachProductMedia(User owner, Long productId, boolean snapshotProtected, String storageKey) {
        MediaFile media = mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(MediaPurpose.PRODUCT_IMAGE)
            .mediaType(com.smartshop.modules.media.entity.MediaType.IMAGE)
            .storageKey(storageKey)
            .originalFilename("item.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .snapshotProtected(snapshotProtected)
            .status(MediaStatus.ATTACHED)
            .uploadToken("secret-token-" + UUID.randomUUID())
            .build());
        createdMediaIds.add(media.getId());

        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(media)
            .entityType(MediaEntityType.PRODUCT)
            .entityId(productId)
            .displayOrder(0)
            .build());
        return media;
    }

    private String tokenFor(User user, String roleName) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roleName));
    }

    @Test
    void customerAndSellerCannotAccessAdminProductEndpoints() throws Exception {
        User customer = createUser("CUSTOMER", "Cust");
        User seller = createUser("SELLER", "Sell");
        String custToken = tokenFor(customer, "CUSTOMER");
        String sellToken = tokenFor(seller, "SELLER");

        for (String token : List.of(custToken, sellToken)) {
            mockMvc.perform(get("/api/v1/admin/products").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/admin/products/1").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/v1/admin/products/1/status")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"status\":\"INACTIVE\"}")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/v1/admin/products/1").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/v1/admin/products/1/priority")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"pinned\":true,\"priorityLevel\":10}")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/v1/admin/products/1/priority/reset").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/admin/products/moderation-logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        }
    }

    @Test
    void listFilterDetailStatusAndHideSensitiveFieldsWork() throws Exception {
        User admin = createUser("ADMIN", "Admin User");
        User seller = createUser("SELLER", "Seller One");
        String adminToken = tokenFor(admin, "ADMIN");
        Store store = createStore(seller, "Galaxy Unique Store");
        Category category = createCategory("Gadgets " + UUID.randomUUID());

        String uniqueSku = "SKU-ADM-" + UUID.randomUUID().toString().substring(0, 8);
        Product p = createProduct(store, category, "Omega SmartWatch", "OmegaBrand", ProductStatus.PENDING, uniqueSku, new BigDecimal("500000"));
        MediaFile media = attachProductMedia(seller, p.getId(), false, "public/products/" + UUID.randomUUID() + ".jpg");

        // Search by SKU
        mockMvc.perform(get("/api/v1/admin/products")
                .param("keyword", uniqueSku)
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(p.getId()));

        // Search by Store name
        mockMvc.perform(get("/api/v1/admin/products")
                .param("keyword", "Galaxy Unique Store")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(p.getId()));

        // Detail returns safe media (no uploadToken / storageKey)
        MvcResult detailRes = mockMvc.perform(get("/api/v1/admin/products/" + p.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(p.getId()))
            .andExpect(jsonPath("$.data.mediaImages[0].mediaId").value(media.getId()))
            .andReturn();
        String body = detailRes.getResponse().getContentAsString();
        assertThat(body).doesNotContain("uploadToken", "secret-token-", "storageKey", "claimToken");

        // Update status writes moderation log
        mockMvc.perform(put("/api/v1/admin/products/" + p.getId() + "/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\",\"reason\":\"Approved\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        mockMvc.perform(get("/api/v1/admin/products/moderation-logs")
                .param("productId", String.valueOf(p.getId()))
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].action").value("UPDATE_STATUS"))
            .andExpect(jsonPath("$.data.content[0].actorName").value("Admin User"));
    }

    @Test
    void softDeleteProductDetachesMediaProtectsLegacyAndSnapshotAndHandlesConcurrency() throws Exception {
        User admin = createUser("ADMIN", "Admin Deleter");
        User seller = createUser("SELLER", "Seller Two");
        String adminToken = tokenFor(admin, "ADMIN");
        Store store = createStore(seller, "Delete Test Store " + UUID.randomUUID());
        Category category = createCategory("Cat Del " + UUID.randomUUID());

        Product p = createProduct(store, category, "Delete Me", "BrandX", ProductStatus.ACTIVE, "SKU-DEL-" + UUID.randomUUID().toString().substring(0, 8), new BigDecimal("100000"));
        p.setPinned(true);
        p.setPriorityLevel(500);
        productRepository.saveAndFlush(p);

        String legacyKey = "public/products/" + UUID.randomUUID() + ".jpg";
        MediaFile legacyMedia = attachProductMedia(seller, p.getId(), false, legacyKey);
        imageRepository.saveAndFlush(ProductImage.builder()
            .product(p)
            .imageUrl("https://cdn.smartshop.test/" + legacyKey)
            .displayOrder(0)
            .isPrimary(true)
            .build());

        MediaFile cleanMedia = attachProductMedia(seller, p.getId(), false, "public/products/" + UUID.randomUUID() + ".jpg");
        MediaFile snapshotMedia = attachProductMedia(seller, p.getId(), true, "public/products/" + UUID.randomUUID() + ".jpg");

        // Concurrent delete requests -> 1 succeeds (200), 1 fails (409)
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(delete("/api/v1/admin/products/" + p.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Policy violation\"}")
                        .header("Authorization", "Bearer " + adminToken))
                    .andReturn()
                    .getResponse()
                    .getStatus();
            }));
        }
        ready.await(5, TimeUnit.SECONDS);
        go.countDown();
        List<Integer> statuses = List.of(futures.get(0).get(), futures.get(1).get());
        executor.shutdownNow();

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);

        // Verify product soft deleted, priority reset, variants intact, legacy product_images intact
        Product reloaded = productRepository.findById(p.getId()).orElseThrow();
        assertThat(reloaded.getDeletedAt()).isNotNull();
        assertThat(reloaded.getStatus()).isEqualTo(ProductStatus.INACTIVE);
        assertThat(reloaded.isPinned()).isFalse();
        assertThat(reloaded.getPriorityLevel()).isZero();
        assertThat(variantRepository.findByProductIdOrderByIsDefaultDescIdAsc(p.getId()))
            .allMatch(v -> v.getStatus() == VariantStatus.ACTIVE);
        assertThat(imageRepository.countByProductId(p.getId())).isEqualTo(1L);

        // Exactly 1 ADMIN_DELETE_PRODUCT log
        List<ProductModerationLog> logs = logRepository.findForAdmin(
            p.getId(), null, ProductModerationAction.ADMIN_DELETE_PRODUCT, org.springframework.data.domain.PageRequest.of(0, 10)
        ).getContent();
        assertThat(logs).hasSize(1);

        // Media safety checks
        assertThat(mediaLinkRepository.existsByMediaId(cleanMedia.getId())).isFalse();
        assertThat(outboxRepository.findByMediaId(cleanMedia.getId()))
            .isPresent()
            .get()
            .extracting(o -> o.getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.PENDING);

        MediaFile reloadedSnapshot = mediaFileRepository.findById(snapshotMedia.getId()).orElseThrow();
        assertThat(reloadedSnapshot.getStatus()).isEqualTo(MediaStatus.RETAINED);
        assertThat(safetyService.verifyBeforePhysicalDelete(reloadedSnapshot).outcome())
            .isEqualTo(MediaReferenceSafetyService.Outcome.RETAIN_SNAPSHOT);

        MediaFile reloadedLegacy = mediaFileRepository.findById(legacyMedia.getId()).orElseThrow();
        assertThat(safetyService.verifyBeforePhysicalDelete(reloadedLegacy).outcome())
            .isEqualTo(MediaReferenceSafetyService.Outcome.ABORT_REFERENCED);

        // Reject status & priority changes after soft delete
        mockMvc.perform(put("/api/v1/admin/products/" + p.getId() + "/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"ACTIVE\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_ALREADY_DELETED"));

        mockMvc.perform(put("/api/v1/admin/products/" + p.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pinned\":true,\"priorityLevel\":10}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_ALREADY_DELETED"));

        // Add one normal ACTIVE and one normal INACTIVE product in the same store to verify deletedOnly isolation
        Product pNormalActive = createProduct(store, category, "Normal Active", "BrandY", ProductStatus.ACTIVE, "SKU-NA-" + UUID.randomUUID().toString().substring(0, 6), new BigDecimal("50000"));
        Product pNormalInactive = createProduct(store, category, "Normal Inactive", "BrandZ", ProductStatus.INACTIVE, "SKU-NI-" + UUID.randomUUID().toString().substring(0, 6), new BigDecimal("60000"));

        // Default list (all statuses) excludes soft-deleted product
        MvcResult allRes = mockMvc.perform(get("/api/v1/admin/products")
                .param("storeId", String.valueOf(store.getId()))
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(2))
            .andReturn();
        List<Long> allIds = new ArrayList<>();
        objectMapper.readTree(allRes.getResponse().getContentAsString()).path("data").path("content")
            .forEach(n -> allIds.add(n.path("id").asLong()));
        assertThat(allIds).containsExactlyInAnyOrder(pNormalActive.getId(), pNormalInactive.getId());

        // status=ACTIVE returns only pNormalActive (excludes soft-deleted)
        mockMvc.perform(get("/api/v1/admin/products")
                .param("storeId", String.valueOf(store.getId()))
                .param("status", "ACTIVE")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(pNormalActive.getId()));

        // status=INACTIVE returns only pNormalInactive (excludes soft-deleted even though its status is INACTIVE)
        mockMvc.perform(get("/api/v1/admin/products")
                .param("storeId", String.valueOf(store.getId()))
                .param("status", "INACTIVE")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(pNormalInactive.getId()));

        // deletedOnly=true returns ONLY soft-deleted product (no normal ACTIVE/INACTIVE products)
        mockMvc.perform(get("/api/v1/admin/products")
                .param("storeId", String.valueOf(store.getId()))
                .param("deletedOnly", "true")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(p.getId()));

        // deletedOnly=true combined with keyword works accurately
        mockMvc.perform(get("/api/v1/admin/products")
                .param("storeId", String.valueOf(store.getId()))
                .param("deletedOnly", "true")
                .param("keyword", "Delete Me")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(p.getId()));

        mockMvc.perform(get("/api/v1/admin/products")
                .param("storeId", String.valueOf(store.getId()))
                .param("deletedOnly", "true")
                .param("keyword", "Normal Active")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(0));

        // Excluded from default keyword list, included when includeDeleted=true
        mockMvc.perform(get("/api/v1/admin/products")
                .param("keyword", "Delete Me")
                .param("storeId", String.valueOf(store.getId()))
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(0));

        mockMvc.perform(get("/api/v1/admin/products")
                .param("keyword", "Delete Me")
                .param("storeId", String.valueOf(store.getId()))
                .param("includeDeleted", "true")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void pinPriorityValidationExpiryResetAndNewestOnlyPublicSort() throws Exception {
        User admin = createUser("ADMIN", "Admin Prio");
        User seller = createUser("SELLER", "Seller Prio");
        String adminToken = tokenFor(admin, "ADMIN");
        Store store = createStore(seller, "Prio Store " + UUID.randomUUID());
        Category category = createCategory("Prio Cat " + UUID.randomUUID());
        LocalDateTime now = LocalDateTime.now(APP_ZONE);

        Product pCheapNormal = createProduct(store, category, "Cheap Normal", "B", ProductStatus.ACTIVE, "SKU-P1-" + UUID.randomUUID().toString().substring(0, 6), new BigDecimal("10000"));
        Product pExpPinned = createProduct(store, category, "Expensive Pinned", "B", ProductStatus.ACTIVE, "SKU-P2-" + UUID.randomUUID().toString().substring(0, 6), new BigDecimal("990000"));
        Product pExpired = createProduct(store, category, "Expired Pinned", "B", ProductStatus.ACTIVE, "SKU-P3-" + UUID.randomUUID().toString().substring(0, 6), new BigDecimal("500000"));
        Product pDraft = createProduct(store, category, "Draft Product", "B", ProductStatus.DRAFT, "SKU-P4-" + UUID.randomUUID().toString().substring(0, 6), new BigDecimal("200000"));

        // Validation: non-ACTIVE blocked
        mockMvc.perform(put("/api/v1/admin/products/" + pDraft.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pinned\":true,\"priorityLevel\":10}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_NOT_ACTIVE"));

        // Validation: level > 1000 blocked
        mockMvc.perform(put("/api/v1/admin/products/" + pExpPinned.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"priorityLevel\":1001}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isBadRequest());

        // Pin expensive product & set expired priority on pExpired via DB
        mockMvc.perform(put("/api/v1/admin/products/" + pExpPinned.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pinned\":true,\"priorityLevel\":100,\"reason\":\"Featured\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.pinned").value(true))
            .andExpect(jsonPath("$.data.priorityActive").value(true));

        jdbcTemplate.update(
            "UPDATE products SET is_pinned = 1, priority_level = 999, priority_until = ? WHERE id = ?",
            now.minusMinutes(1),
            pExpired.getId()
        );

        // Public newest sort puts pExpPinned FIRST, expired falls back below newer normal
        MvcResult newestRes = mockMvc.perform(get("/api/v1/products/search")
                .param("storeId", String.valueOf(store.getId()))
                .param("sort", "newest"))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode newestContent = objectMapper.readTree(newestRes.getResponse().getContentAsString()).path("data").path("content");
        assertThat(newestContent.get(0).path("id").asLong()).isEqualTo(pExpPinned.getId());

        // Public price_asc sort is NOT affected by Pin/Priority -> pCheapNormal is FIRST
        MvcResult priceAscRes = mockMvc.perform(get("/api/v1/products/search")
                .param("storeId", String.valueOf(store.getId()))
                .param("sort", "price_asc"))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode priceAscContent = objectMapper.readTree(priceAscRes.getResponse().getContentAsString()).path("data").path("content");
        assertThat(priceAscContent.get(0).path("id").asLong()).isEqualTo(pCheapNormal.getId());

        // Reset priority
        mockMvc.perform(post("/api/v1/admin/products/" + pExpPinned.getId() + "/priority/reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Done\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.pinned").value(false))
            .andExpect(jsonPath("$.data.priorityLevel").value(0))
            .andExpect(jsonPath("$.data.priorityUntil").isEmpty());
    }
}
