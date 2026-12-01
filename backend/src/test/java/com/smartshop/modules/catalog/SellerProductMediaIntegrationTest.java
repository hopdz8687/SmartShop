package com.smartshop.modules.catalog;

import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.ProductImage;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.repository.OrderItemRepository;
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
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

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
class SellerProductMediaIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private ObjectMapper objectMapper;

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
    private com.smartshop.modules.media.repository.MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0));
    }

    private User createSeller(String prefix) {
        Role sellerRole = roleRepository.findByName("SELLER").orElseThrow();
        User user = userRepository.save(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Pass@1234"))
            .fullName("Seller " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(user.getId(), sellerRole.getId()))
            .user(user)
            .role(sellerRole)
            .build());
        storeRepository.save(Store.builder()
            .user(user)
            .storeName("Store " + UUID.randomUUID())
            .slug("store-" + UUID.randomUUID())
            .status(StoreStatus.ACTIVE)
            .build());
        return user;
    }

    private Category createCategory() {
        return categoryRepository.save(Category.builder()
            .name("Cat " + UUID.randomUUID())
            .slug("cat-" + UUID.randomUUID())
            .status(CategoryStatus.ACTIVE)
            .build());
    }

    private MediaFile createMediaFile(
        User owner,
        MediaPurpose purpose,
        MediaVisibility visibility,
        MediaStatus status,
        boolean snapshotProtected
    ) {
        String key = "public/product/" + UUID.randomUUID() + ".jpg";
        return mediaFileRepository.save(MediaFile.builder()
            .owner(owner)
            .purpose(purpose)
            .mediaType(com.smartshop.modules.media.entity.MediaType.IMAGE)
            .visibility(visibility)
            .status(status)
            .storageKey(key)
            .originalFilename("photo.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .snapshotProtected(snapshotProtected)
            .expiresAt(LocalDateTime.now().plusHours(12))
            .build());
    }

    private String tokenFor(User user) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of("SELLER"));
    }

    @Test
    void createProductWithMediaAndPrimarySelection_attachesAtomicallyAndReturnsInDetail() throws Exception {
        User seller = createSeller("create");
        Category category = createCategory();
        MediaFile m1 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        MediaFile m2 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        String token = tokenFor(seller);

        String body = """
            {
              "categoryId": %d,
              "name": "Media Product %s",
              "description": "Product with media",
              "brand": "SmartBrand",
              "status": "ACTIVE",
              "variants": [
                {
                  "sku": "SKU-%s",
                  "variantName": "Default",
                  "price": 150000,
                  "stockQuantity": 5,
                  "isDefault": true,
                  "status": "ACTIVE"
                }
              ],
              "mediaIds": [%d, %d],
              "primaryMediaId": %d
            }
            """.formatted(category.getId(), UUID.randomUUID(), UUID.randomUUID(), m1.getId(), m2.getId(), m2.getId());

        MvcResult result = mockMvc.perform(post("/api/v1/seller/products")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.mediaImages.length()").value(2))
            .andExpect(jsonPath("$.data.mediaImages[0].mediaId").value(m2.getId()))
            .andExpect(jsonPath("$.data.mediaImages[0].isPrimary").value(true))
            .andExpect(jsonPath("$.data.mediaImages[1].mediaId").value(m1.getId()))
            .andExpect(jsonPath("$.data.mediaImages[1].isPrimary").value(false))
            .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        long productId = json.path("data").path("id").asLong();

        assertThat(mediaFileRepository.findById(m1.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(mediaFileRepository.findById(m2.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);

        mockMvc.perform(get("/api/v1/seller/products/{id}", productId)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.mediaImages.length()").value(2))
            .andExpect(jsonPath("$.data.mediaImages[0].mediaId").value(m2.getId()))
            .andExpect(jsonPath("$.data.mediaImages[0].url").value("https://cdn.smartshop.test/" + m2.getStorageKey()));
    }

    @Test
    void attachFailureOnCreateProduct_rollsBackProductAndVariants() throws Exception {
        User seller = createSeller("rollback");
        User otherSeller = createSeller("other");
        Category category = createCategory();
        MediaFile foreignMedia = createMediaFile(otherSeller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        long countBefore = productRepository.count();

        String body = """
            {
              "categoryId": %d,
              "name": "Rollback Product %s",
              "variants": [
                {
                  "sku": "SKU-RB-%s",
                  "variantName": "Default",
                  "price": 100000,
                  "stockQuantity": 3,
                  "isDefault": true,
                  "status": "ACTIVE"
                }
              ],
              "mediaIds": [%d]
            }
            """.formatted(category.getId(), UUID.randomUUID(), UUID.randomUUID(), foreignMedia.getId());

        mockMvc.perform(post("/api/v1/seller/products")
                .header("Authorization", "Bearer " + tokenFor(seller))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isForbidden());

        assertThat(productRepository.count()).isEqualTo(countBefore);
        assertThat(mediaFileRepository.findById(foreignMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_ATTACH);
    }

    @Test
    void wrongPurposeOrStatus_rejectedWhenAttachingToExistingProduct() throws Exception {
        User seller = createSeller("purpose");
        Category category = createCategory();
        String token = tokenFor(seller);
        long productId = createBasicProduct(token, category.getId());

        MediaFile avatarMedia = createMediaFile(seller, MediaPurpose.USER_AVATAR, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        mockMvc.perform(post("/api/v1/seller/products/{id}/media", productId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\": [%d]}".formatted(avatarMedia.getId())))
            .andExpect(status().isBadRequest());

        MediaFile uploadingMedia = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.UPLOADING, false);
        mockMvc.perform(post("/api/v1/seller/products/{id}/media", productId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\": [%d]}".formatted(uploadingMedia.getId())))
            .andExpect(status().isBadRequest());
    }

    @Test
    void crossSellerCannotAttachSetPrimaryOrDetach() throws Exception {
        User owner = createSeller("owner");
        User attacker = createSeller("attacker");
        Category category = createCategory();
        String ownerToken = tokenFor(owner);
        String attackerToken = tokenFor(attacker);

        long productId = createBasicProduct(ownerToken, category.getId());
        MediaFile ownerMedia = createMediaFile(owner, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        mockMvc.perform(post("/api/v1/seller/products/{id}/media", productId)
                .header("Authorization", "Bearer " + ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\": [%d]}".formatted(ownerMedia.getId())))
            .andExpect(status().isOk());

        MediaFile attackerMedia = createMediaFile(attacker, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        mockMvc.perform(post("/api/v1/seller/products/{id}/media", productId)
                .header("Authorization", "Bearer " + attackerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\": [%d]}".formatted(attackerMedia.getId())))
            .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/seller/products/{id}/media/{mediaId}/primary", productId, ownerMedia.getId())
                .header("Authorization", "Bearer " + attackerToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/seller/products/{id}/media/{mediaId}", productId, ownerMedia.getId())
                .header("Authorization", "Bearer " + attackerToken))
            .andExpect(status().isForbidden());
    }

    @Test
    void max10ImagesAcrossLegacyAndMedia_enforced() throws Exception {
        User seller = createSeller("limit");
        Category category = createCategory();
        String token = tokenFor(seller);
        long productId = createBasicProduct(token, category.getId());

        // Add 3 legacy images
        var product = productRepository.findById(productId).orElseThrow();
        for (int i = 0; i < 3; i++) {
            productImageRepository.save(ProductImage.builder()
                .product(product)
                .imageUrl("https://legacy.example.com/" + i + ".jpg")
                .displayOrder(i)
                .isPrimary(i == 0)
                .build());
        }

        // Attaching 8 media images (3 + 8 = 11 > 10) must fail
        List<Long> eightIds = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            eightIds.add(createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false).getId());
        }
        mockMvc.perform(post("/api/v1/seller/products/{id}/media", productId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\": " + eightIds + "}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MAX_PRODUCT_IMAGES_EXCEEDED"));

        // Attaching 7 media images (3 + 7 = 10) succeeds
        List<Long> sevenIds = eightIds.subList(0, 7);
        mockMvc.perform(post("/api/v1/seller/products/{id}/media", productId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\": " + sevenIds + "}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(7));
    }

    @Test
    void detachMedia_respectsSnapshotProtectedRetainedVsPendingDeleteOutbox_andSetPrimary() throws Exception {
        User seller = createSeller("detach");
        Category category = createCategory();
        String token = tokenFor(seller);
        long productId = createBasicProduct(token, category.getId());

        MediaFile normalMedia = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        MediaFile protectedMedia = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, true);

        mockMvc.perform(post("/api/v1/seller/products/{id}/media", productId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\": [%d, %d]}".formatted(normalMedia.getId(), protectedMedia.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].mediaId").value(normalMedia.getId()))
            .andExpect(jsonPath("$.data[0].isPrimary").value(true));

        // Switch primary to protectedMedia
        mockMvc.perform(put("/api/v1/seller/products/{id}/media/{mediaId}/primary", productId, protectedMedia.getId())
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].mediaId").value(protectedMedia.getId()))
            .andExpect(jsonPath("$.data[0].isPrimary").value(true));

        // Detach normalMedia -> PENDING_DELETE + outbox
        mockMvc.perform(delete("/api/v1/seller/products/{id}/media/{mediaId}", productId, normalMedia.getId())
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());

        assertThat(mediaFileRepository.findById(normalMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findAll().stream().anyMatch(o -> o.getMedia().getId().equals(normalMedia.getId()))).isTrue();

        // Detach protectedMedia -> RETAINED + no outbox
        mockMvc.perform(delete("/api/v1/seller/products/{id}/media/{mediaId}", productId, protectedMedia.getId())
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());

        assertThat(mediaFileRepository.findById(protectedMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.RETAINED);
        assertThat(outboxRepository.findAll().stream().anyMatch(o -> o.getMedia().getId().equals(protectedMedia.getId()))).isFalse();
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(MediaEntityType.PRODUCT, productId))
            .isEmpty();
    }

    @Test
    void legacyProductImageEndpoints_continueWorking() throws Exception {
        User seller = createSeller("legacy");
        Category category = createCategory();
        String token = tokenFor(seller);
        long productId = createBasicProduct(token, category.getId());

        MvcResult addResult = mockMvc.perform(post("/api/v1/seller/products/{id}/images", productId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"imageUrl\": \"https://legacy.example.com/main.jpg\", \"isPrimary\": true}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.imageUrl").value("https://legacy.example.com/main.jpg"))
            .andReturn();

        long imageId = objectMapper.readTree(addResult.getResponse().getContentAsString())
            .path("data").path("id").asLong();

        mockMvc.perform(get("/api/v1/seller/products/{id}", productId)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.images.length()").value(1));

        mockMvc.perform(delete("/api/v1/seller/images/{imageId}", imageId)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());
    }

    private long createBasicProduct(String token, Long categoryId) throws Exception {
        String body = """
            {
              "categoryId": %d,
              "name": "Basic Product %s",
              "variants": [
                {
                  "sku": "SKU-BASE-%s",
                  "variantName": "Default",
                  "price": 120000,
                  "stockQuantity": 10,
                  "isDefault": true,
                  "status": "ACTIVE"
                }
              ]
            }
            """.formatted(categoryId, UUID.randomUUID(), UUID.randomUUID());

        MvcResult res = mockMvc.perform(post("/api/v1/seller/products")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString())
            .path("data").path("id").asLong();
    }

    private User createCustomer(String prefix) {
        Role customerRole = roleRepository.findByName("CUSTOMER").orElseThrow();
        User user = userRepository.save(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Pass@1234"))
            .fullName("Customer " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(user.getId(), customerRole.getId()))
            .user(user)
            .role(customerRole)
            .build());
        return user;
    }

    @Test
    void publicProductDetailAndListing_returnMediaImagesAndPrimaryImageUrl() throws Exception {
        User seller = createSeller("pubmedia");
        Category category = createCategory();
        String token = tokenFor(seller);
        String uniqueName = "Public Media Product " + UUID.randomUUID();
        MediaFile m1 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        MediaFile m2 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);

        String body = """
            {
              "categoryId": %d,
              "name": "%s",
              "status": "ACTIVE",
              "variants": [
                {
                  "sku": "SKU-PUB-%s",
                  "variantName": "Default",
                  "price": 200000,
                  "stockQuantity": 8,
                  "isDefault": true,
                  "status": "ACTIVE"
                }
              ],
              "mediaIds": [%d, %d],
              "primaryMediaId": %d
            }
            """.formatted(category.getId(), uniqueName, UUID.randomUUID(), m1.getId(), m2.getId(), m2.getId());

        MvcResult createRes = mockMvc.perform(post("/api/v1/seller/products")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andReturn();
        long productId = objectMapper.readTree(createRes.getResponse().getContentAsString())
            .path("data").path("id").asLong();
        String expectedPrimaryUrl = "https://cdn.smartshop.test/" + m2.getStorageKey();

        // Public detail returns mediaImages
        mockMvc.perform(get("/api/v1/products/{id}", productId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.mediaImages.length()").value(2))
            .andExpect(jsonPath("$.data.mediaImages[0].mediaId").value(m2.getId()))
            .andExpect(jsonPath("$.data.mediaImages[0].isPrimary").value(true))
            .andExpect(jsonPath("$.data.mediaImages[0].url").value(expectedPrimaryUrl))
            .andExpect(jsonPath("$.data.mediaImages[1].mediaId").value(m1.getId()))
            .andExpect(jsonPath("$.data.mediaImages[1].isPrimary").value(false));

        // Public listing (toSummaryPageFromIds) returns primaryImageUrl from Media
        mockMvc.perform(get("/api/v1/products/search")
                .param("categoryId", String.valueOf(category.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(productId))
            .andExpect(jsonPath("$.data.content[0].primaryImageUrl").value(expectedPrimaryUrl));

        // Seller listing (toSummaryPage) returns primaryImageUrl from Media
        mockMvc.perform(get("/api/v1/seller/products")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(productId))
            .andExpect(jsonPath("$.data.content[0].primaryImageUrl").value(expectedPrimaryUrl));
    }

    @Test
    void mixedLegacyAndMedia_keepsSinglePrimaryImageConsistent() throws Exception {
        User seller = createSeller("mixed");
        Category category = createCategory();
        String token = tokenFor(seller);
        String uniqueName = "Mixed Primary Product " + UUID.randomUUID();

        String createBody = """
            {
              "categoryId": %d,
              "name": "%s",
              "status": "ACTIVE",
              "variants": [
                {
                  "sku": "SKU-MIX-%s",
                  "variantName": "Default",
                  "price": 180000,
                  "stockQuantity": 10,
                  "isDefault": true,
                  "status": "ACTIVE"
                }
              ],
              "images": [
                {
                  "imageUrl": "https://legacy.example.com/old-primary.jpg",
                  "isPrimary": true,
                  "displayOrder": 0
                }
              ]
            }
            """.formatted(category.getId(), uniqueName, UUID.randomUUID());

        MvcResult createRes = mockMvc.perform(post("/api/v1/seller/products")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(createBody))
            .andExpect(status().isCreated())
            .andReturn();
        long productId = objectMapper.readTree(createRes.getResponse().getContentAsString())
            .path("data").path("id").asLong();

        MediaFile m1 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        MediaFile m2 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);

        // Attach Media without setting primaryMediaId -> legacy image remains primary, all mediaImages have isPrimary=false
        mockMvc.perform(post("/api/v1/seller/products/{id}/media", productId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\": [%d, %d]}".formatted(m1.getId(), m2.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].isPrimary").value(false))
            .andExpect(jsonPath("$.data[1].isPrimary").value(false));

        mockMvc.perform(get("/api/v1/products/{id}", productId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.images[0].isPrimary").value(true))
            .andExpect(jsonPath("$.data.mediaImages[0].isPrimary").value(false))
            .andExpect(jsonPath("$.data.mediaImages[1].isPrimary").value(false));

        mockMvc.perform(get("/api/v1/products/search").param("categoryId", String.valueOf(category.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].primaryImageUrl").value("https://legacy.example.com/old-primary.jpg"));

        // Explicitly set m2 as primary -> legacy primary cleared (not deleted), m2 becomes sole primary
        String expectedMediaUrl = "https://cdn.smartshop.test/" + m2.getStorageKey();
        mockMvc.perform(put("/api/v1/seller/products/{id}/media/{mediaId}/primary", productId, m2.getId())
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data[0].mediaId").value(m2.getId()))
            .andExpect(jsonPath("$.data[0].isPrimary").value(true))
            .andExpect(jsonPath("$.data[1].isPrimary").value(false));

        mockMvc.perform(get("/api/v1/products/{id}", productId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.images.length()").value(1))
            .andExpect(jsonPath("$.data.images[0].isPrimary").value(false))
            .andExpect(jsonPath("$.data.mediaImages[0].mediaId").value(m2.getId()))
            .andExpect(jsonPath("$.data.mediaImages[0].isPrimary").value(true));

        mockMvc.perform(get("/api/v1/products/search").param("categoryId", String.valueOf(category.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].primaryImageUrl").value(expectedMediaUrl));
    }

    @Test
    void checkoutWithMediaOnlyProduct_savesUrlSnapshotInOrderItem() throws Exception {
        User seller = createSeller("checkout-media");
        User customer = createCustomer("buyer-media");
        Category category = createCategory();
        String sellerToken = tokenFor(seller);
        String customerToken = jwtService.generateToken(customer.getId(), customer.getEmail(), List.of("CUSTOMER"));

        MediaFile m1 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        MediaFile m2 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);

        String productBody = """
            {
              "categoryId": %d,
              "name": "Checkout Media Product %s",
              "status": "ACTIVE",
              "variants": [
                {
                  "sku": "SKU-CHK-%s",
                  "variantName": "Default",
                  "price": 250000,
                  "stockQuantity": 10,
                  "isDefault": true,
                  "status": "ACTIVE"
                }
              ],
              "mediaIds": [%d, %d],
              "primaryMediaId": %d
            }
            """.formatted(category.getId(), UUID.randomUUID(), UUID.randomUUID(), m1.getId(), m2.getId(), m2.getId());

        MvcResult productRes = mockMvc.perform(post("/api/v1/seller/products")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(productBody))
            .andExpect(status().isCreated())
            .andReturn();
        long variantId = objectMapper.readTree(productRes.getResponse().getContentAsString())
            .path("data").path("variants").get(0).path("id").asLong();

        MvcResult cartRes = mockMvc.perform(post("/api/v1/cart/items")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"variantId\": %d, \"quantity\": 2}".formatted(variantId)))
            .andExpect(status().isCreated())
            .andReturn();
        long cartItemId = objectMapper.readTree(cartRes.getResponse().getContentAsString())
            .path("data").path("items").get(0).path("id").asLong();

        String expectedSnapshotUrl = "https://cdn.smartshop.test/" + m2.getStorageKey();

        mockMvc.perform(get("/api/v1/cart")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items[0].primaryImageUrl").value(expectedSnapshotUrl));

        mockMvc.perform(post("/api/v1/orders/checkout-preview")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"cartItemIds\": [%d], \"shippingProvince\": \"Ho Chi Minh\"}".formatted(cartItemId)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.stores[0].items[0].productImage").value(expectedSnapshotUrl));

        String checkoutBody = """
            {
              "cartItemIds": [%d],
              "recipientName": "Tran Van B",
              "recipientPhone": "0909123456",
              "shippingProvince": "Ho Chi Minh",
              "shippingDistrict": "Quan 1",
              "shippingWard": "Ben Nghe",
              "shippingAddress": "456 Nguyen Hue"
            }
            """.formatted(cartItemId);

        MvcResult orderRes = mockMvc.perform(post("/api/v1/orders")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(checkoutBody))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productImage").value(expectedSnapshotUrl))
            .andReturn();

        long sellerOrderId = objectMapper.readTree(orderRes.getResponse().getContentAsString())
            .path("data").path("sellerOrders").get(0).path("id").asLong();
        var items = orderItemRepository.findBySellerOrderIdOrderByIdAsc(sellerOrderId);
        assertThat(items).hasSize(1);
        assertThat(items.get(0).getProductImage()).isEqualTo(expectedSnapshotUrl);
    }

    @Test
    void cartAndCheckoutWithLegacyImageProduct_keepsLegacyImageUrl() throws Exception {
        User seller = createSeller("checkout-legacy");
        User customer = createCustomer("buyer-legacy");
        Category category = createCategory();
        String sellerToken = tokenFor(seller);
        String customerToken = jwtService.generateToken(customer.getId(), customer.getEmail(), List.of("CUSTOMER"));
        String legacyUrl = "https://legacy.example.com/item-main.jpg";

        String productBody = """
            {
              "categoryId": %d,
              "name": "Checkout Legacy Product %s",
              "status": "ACTIVE",
              "variants": [
                {
                  "sku": "SKU-LGC-%s",
                  "variantName": "Default",
                  "price": 175000,
                  "stockQuantity": 10,
                  "isDefault": true,
                  "status": "ACTIVE"
                }
              ],
              "images": [
                {
                  "imageUrl": "%s",
                  "isPrimary": true,
                  "displayOrder": 0
                }
              ]
            }
            """.formatted(category.getId(), UUID.randomUUID(), UUID.randomUUID(), legacyUrl);

        MvcResult productRes = mockMvc.perform(post("/api/v1/seller/products")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(productBody))
            .andExpect(status().isCreated())
            .andReturn();
        long variantId = objectMapper.readTree(productRes.getResponse().getContentAsString())
            .path("data").path("variants").get(0).path("id").asLong();

        MvcResult cartRes = mockMvc.perform(post("/api/v1/cart/items")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"variantId\": %d, \"quantity\": 1}".formatted(variantId)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.items[0].primaryImageUrl").value(legacyUrl))
            .andReturn();
        long cartItemId = objectMapper.readTree(cartRes.getResponse().getContentAsString())
            .path("data").path("items").get(0).path("id").asLong();

        mockMvc.perform(post("/api/v1/orders/checkout-preview")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"cartItemIds\": [%d], \"shippingProvince\": \"Ho Chi Minh\"}".formatted(cartItemId)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.stores[0].items[0].productImage").value(legacyUrl));

        String checkoutBody = """
            {
              "cartItemIds": [%d],
              "recipientName": "Nguyen Van C",
              "recipientPhone": "0909123456",
              "shippingProvince": "Ho Chi Minh",
              "shippingDistrict": "Quan 1",
              "shippingWard": "Ben Nghe",
              "shippingAddress": "789 Hai Ba Trung"
            }
            """.formatted(cartItemId);

        mockMvc.perform(post("/api/v1/orders")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(checkoutBody))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productImage").value(legacyUrl));
    }

    @Test
    void createProductWithLegacyPrimaryAndPrimaryMediaId_clearsLegacyPrimaryAndKeepsSoleMediaPrimary() throws Exception {
        User seller = createSeller("create-mixed");
        Category category = createCategory();
        String token = tokenFor(seller);
        MediaFile m1 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        MediaFile m2 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);

        String body = """
            {
              "categoryId": %d,
              "name": "Create Mixed Primary %s",
              "status": "ACTIVE",
              "variants": [
                {
                  "sku": "SKU-CMIX-%s",
                  "variantName": "Default",
                  "price": 190000,
                  "stockQuantity": 7,
                  "isDefault": true,
                  "status": "ACTIVE"
                }
              ],
              "images": [
                {
                  "imageUrl": "https://legacy.example.com/initial-primary.jpg",
                  "isPrimary": true,
                  "displayOrder": 0
                }
              ],
              "mediaIds": [%d, %d],
              "primaryMediaId": %d
            }
            """.formatted(category.getId(), UUID.randomUUID(), UUID.randomUUID(), m1.getId(), m2.getId(), m2.getId());

        String expectedMediaUrl = "https://cdn.smartshop.test/" + m2.getStorageKey();

        MvcResult createRes = mockMvc.perform(post("/api/v1/seller/products")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.images.length()").value(1))
            .andExpect(jsonPath("$.data.images[0].imageUrl").value("https://legacy.example.com/initial-primary.jpg"))
            .andExpect(jsonPath("$.data.images[0].isPrimary").value(false))
            .andExpect(jsonPath("$.data.mediaImages.length()").value(2))
            .andExpect(jsonPath("$.data.mediaImages[0].mediaId").value(m2.getId()))
            .andExpect(jsonPath("$.data.mediaImages[0].isPrimary").value(true))
            .andExpect(jsonPath("$.data.mediaImages[1].mediaId").value(m1.getId()))
            .andExpect(jsonPath("$.data.mediaImages[1].isPrimary").value(false))
            .andReturn();

        long productId = objectMapper.readTree(createRes.getResponse().getContentAsString())
            .path("data").path("id").asLong();

        mockMvc.perform(get("/api/v1/products/{id}", productId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.images.length()").value(1))
            .andExpect(jsonPath("$.data.images[0].isPrimary").value(false))
            .andExpect(jsonPath("$.data.mediaImages[0].mediaId").value(m2.getId()))
            .andExpect(jsonPath("$.data.mediaImages[0].isPrimary").value(true))
            .andExpect(jsonPath("$.data.mediaImages[0].url").value(expectedMediaUrl))
            .andExpect(jsonPath("$.data.mediaImages[1].isPrimary").value(false));

        mockMvc.perform(get("/api/v1/products/search").param("categoryId", String.valueOf(category.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(productId))
            .andExpect(jsonPath("$.data.content[0].primaryImageUrl").value(expectedMediaUrl));
    }

    @Test
    void createProductWithLegacyPrimaryAndMediaIdsWithoutPrimaryMediaId_usesFirstMediaAsPrimary() throws Exception {
        User seller = createSeller("create-mixed-default");
        Category category = createCategory();
        String token = tokenFor(seller);
        MediaFile m1 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);
        MediaFile m2 = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaVisibility.PUBLIC, MediaStatus.PENDING_ATTACH, false);

        String body = """
            {
              "categoryId": %d,
              "name": "Create Mixed Default Primary %s",
              "status": "ACTIVE",
              "variants": [
                {
                  "sku": "SKU-CMIXD-%s",
                  "variantName": "Default",
                  "price": 210000,
                  "stockQuantity": 5,
                  "isDefault": true,
                  "status": "ACTIVE"
                }
              ],
              "images": [
                {
                  "imageUrl": "https://legacy.example.com/initial-legacy.jpg",
                  "isPrimary": true,
                  "displayOrder": 0
                }
              ],
              "mediaIds": [%d, %d]
            }
            """.formatted(category.getId(), UUID.randomUUID(), UUID.randomUUID(), m1.getId(), m2.getId());

        String expectedFirstMediaUrl = "https://cdn.smartshop.test/" + m1.getStorageKey();

        MvcResult createRes = mockMvc.perform(post("/api/v1/seller/products")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.images.length()").value(1))
            .andExpect(jsonPath("$.data.images[0].imageUrl").value("https://legacy.example.com/initial-legacy.jpg"))
            .andExpect(jsonPath("$.data.images[0].isPrimary").value(false))
            .andExpect(jsonPath("$.data.mediaImages.length()").value(2))
            .andExpect(jsonPath("$.data.mediaImages[0].mediaId").value(m1.getId()))
            .andExpect(jsonPath("$.data.mediaImages[0].isPrimary").value(true))
            .andExpect(jsonPath("$.data.mediaImages[1].mediaId").value(m2.getId()))
            .andExpect(jsonPath("$.data.mediaImages[1].isPrimary").value(false))
            .andReturn();

        long productId = objectMapper.readTree(createRes.getResponse().getContentAsString())
            .path("data").path("id").asLong();

        mockMvc.perform(get("/api/v1/products/{id}", productId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.images.length()").value(1))
            .andExpect(jsonPath("$.data.images[0].isPrimary").value(false))
            .andExpect(jsonPath("$.data.mediaImages[0].mediaId").value(m1.getId()))
            .andExpect(jsonPath("$.data.mediaImages[0].isPrimary").value(true))
            .andExpect(jsonPath("$.data.mediaImages[0].url").value(expectedFirstMediaUrl))
            .andExpect(jsonPath("$.data.mediaImages[1].mediaId").value(m2.getId()))
            .andExpect(jsonPath("$.data.mediaImages[1].isPrimary").value(false));

        mockMvc.perform(get("/api/v1/products/search").param("categoryId", String.valueOf(category.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(productId))
            .andExpect(jsonPath("$.data.content[0].primaryImageUrl").value(expectedFirstMediaUrl));
    }
}
