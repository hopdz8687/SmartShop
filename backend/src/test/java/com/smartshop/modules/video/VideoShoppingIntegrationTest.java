package com.smartshop.modules.video;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.entity.MediaFile;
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
import com.smartshop.modules.video.entity.Video;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoLikeRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import com.smartshop.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class VideoShoppingIntegrationTest {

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
    private ProductVariantRepository productVariantRepository;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @MockitoSpyBean
    private MediaLinkRepository mediaLinkRepository;

    @MockitoSpyBean
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private VideoRepository videoRepository;

    @Autowired
    private VideoLikeRepository videoLikeRepository;

    @Autowired
    private VideoCommentRepository videoCommentRepository;

    @MockitoBean
    private StorageProvider storageProvider;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    private User customer;
    private User seller;
    private User admin;
    private String customerToken;
    private String sellerToken;
    private String adminToken;

    private Product otherStoreProduct;
    private Product inactiveProduct;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0));

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        customer = createUserWithRole("vid-cust-" + suffix + "@smartshop.local", "Customer " + suffix, "CUSTOMER");
        seller = createUserWithRole("vid-sell-" + suffix + "@smartshop.local", "Seller " + suffix, "SELLER");
        admin = createUserWithRole("vid-adm-" + suffix + "@smartshop.local", "Admin " + suffix, "ADMIN");
        User otherSeller = createUserWithRole("vid-other-" + suffix + "@smartshop.local", "Other Seller " + suffix, "SELLER");

        customerToken = jwtService.generateToken(customer.getId(), customer.getEmail(), List.of("CUSTOMER"));
        sellerToken = jwtService.generateToken(seller.getId(), seller.getEmail(), List.of("SELLER"));
        adminToken = jwtService.generateToken(admin.getId(), admin.getEmail(), List.of("ADMIN"));

        Store otherStore = storeRepository.save(Store.builder()
            .user(otherSeller)
            .storeName("Other Store " + suffix)
            .slug("other-store-" + suffix)
            .status(StoreStatus.ACTIVE)
            .build());

        Category category = categoryRepository.save(Category.builder()
            .name("Cat " + suffix)
            .slug("cat-" + suffix)
            .status(CategoryStatus.ACTIVE)
            .build());

        otherStoreProduct = productRepository.save(Product.builder()
            .store(otherStore)
            .category(category)
            .name("Cross-store Product " + suffix)
            .slug("cross-product-" + suffix)
            .status(ProductStatus.ACTIVE)
            .build());

        productVariantRepository.save(ProductVariant.builder()
            .product(otherStoreProduct)
            .sku("SKU-" + suffix)
            .variantName("Default")
            .price(new BigDecimal("199000.00"))
            .stockQuantity(10)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());

        inactiveProduct = productRepository.save(Product.builder()
            .store(otherStore)
            .category(category)
            .name("Inactive Product " + suffix)
            .slug("inactive-product-" + suffix)
            .status(ProductStatus.INACTIVE)
            .build());
    }

    @Test
    void publishRulesSupportCustomerSellerCrossStoreAndRejectInvalidInputs() throws Exception {
        MediaFile custMedia = createVideoMedia(customer, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(post("/api/v1/videos")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "mediaId", custMedia.getId(),
                    "caption", "Customer video without product"
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.caption").value("Customer video without product"))
            .andExpect(jsonPath("$.data.product").doesNotExist())
            .andExpect(jsonPath("$.data.media.mediaId").value(custMedia.getId()))
            .andExpect(jsonPath("$.data.publisher.email").doesNotExist());

        MediaFile sellerMedia = createVideoMedia(seller, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(post("/api/v1/videos")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "mediaId", sellerMedia.getId(),
                    "caption", "Seller cross-store video",
                    "productId", otherStoreProduct.getId()
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.product.id").value(otherStoreProduct.getId()))
            .andExpect(jsonPath("$.data.product.minPrice").value(199000.0));

        // Guest & ADMIN rejected
        mockMvc.perform(post("/api/v1/videos")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", sellerMedia.getId()))))
            .andExpect(status().isUnauthorized());

        MediaFile adminMedia = createVideoMedia(admin, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(post("/api/v1/videos")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", adminMedia.getId()))))
            .andExpect(status().isForbidden());

        // Inactive product rejected
        MediaFile m2 = createVideoMedia(customer, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(post("/api/v1/videos")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "mediaId", m2.getId(),
                    "productId", inactiveProduct.getId()
                ))))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_NOT_FOUND"));

        // Wrong media owner & wrong purpose rollback Video row
        long videoCountBefore = videoRepository.count();
        mockMvc.perform(post("/api/v1/videos")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", m2.getId()))))
            .andExpect(status().isForbidden());
        assertThat(videoRepository.count()).isEqualTo(videoCountBefore);

        MediaFile wrongPurpose = createVideoMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.VIDEO, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(post("/api/v1/videos")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", wrongPurpose.getId()))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_PURPOSE_ENTITY_MISMATCH"));
        assertThat(videoRepository.count()).isEqualTo(videoCountBefore);
    }

    @Test
    void guestFeedCursorHandlesEqualTimestampsAndUnavailableProductGracefully() throws Exception {
        LocalDateTime sameTime = LocalDateTime.now().plusDays(1);
        MediaFile m1 = createVideoMedia(customer, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.ATTACHED);
        MediaFile m2 = createVideoMedia(seller, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.ATTACHED);

        Video v1 = videoRepository.saveAndFlush(Video.builder()
            .user(customer)
            .product(otherStoreProduct)
            .caption("First equal ts")
            .createdAt(sameTime)
            .build());
        Video v2 = videoRepository.saveAndFlush(Video.builder()
            .user(seller)
            .product(null)
            .caption("Second equal ts")
            .createdAt(sameTime)
            .build());

        // Soft-delete product to ensure feed still works and hides product card
        otherStoreProduct.setDeletedAt(LocalDateTime.now());
        otherStoreProduct.setStatus(ProductStatus.INACTIVE);
        productRepository.saveAndFlush(otherStoreProduct);

        MvcResult page1 = mockMvc.perform(get("/api/v1/videos/feed").param("size", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(1))
            .andExpect(jsonPath("$.data.hasNext").value(true))
            .andExpect(jsonPath("$.data.items[0].likedByMe").value(false))
            .andReturn();

        JsonNode page1Json = objectMapper.readTree(page1.getResponse().getContentAsString()).get("data");
        long firstId = page1Json.get("items").get(0).get("id").asLong();
        String nextCursor = page1Json.get("nextCursor").asText();

        MvcResult page2 = mockMvc.perform(get("/api/v1/videos/feed")
                .param("size", "1")
                .param("cursor", nextCursor))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.items.length()").value(1))
            .andReturn();

        JsonNode page2Json = objectMapper.readTree(page2.getResponse().getContentAsString()).get("data");
        long secondId = page2Json.get("items").get(0).get("id").asLong();

        assertThat(List.of(firstId, secondId)).containsExactly(v2.getId(), v1.getId());

        mockMvc.perform(get("/api/v1/videos/{videoId}", v1.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(v1.getId()))
            .andExpect(jsonPath("$.data.product").doesNotExist());

        // My videos requires auth and returns only publisher's videos
        mockMvc.perform(get("/api/v1/users/me/videos"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/users/me/videos")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(v1.getId()));
    }

    @Test
    void likesAreIdempotentAndSafeUnderConcurrency() throws Exception {
        MediaFile media = createVideoMedia(customer, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.PENDING_ATTACH);
        MvcResult created = mockMvc.perform(post("/api/v1/videos")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", media.getId()))))
            .andExpect(status().isCreated())
            .andReturn();
        long videoId = objectMapper.readTree(created.getResponse().getContentAsString()).get("data").get("id").asLong();

        mockMvc.perform(post("/api/v1/videos/{videoId}/likes", videoId))
            .andExpect(status().isUnauthorized());

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch ready = new CountDownLatch(4);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/v1/videos/{videoId}/likes", videoId)
                        .header("Authorization", "Bearer " + sellerToken))
                    .andReturn()
                    .getResponse()
                    .getStatus();
            }));
        }
        ready.await();
        start.countDown();
        for (Future<Integer> f : futures) {
            assertThat(f.get()).isEqualTo(200);
        }
        pool.shutdown();

        assertThat(videoLikeRepository.countByVideoId(videoId)).isEqualTo(1L);

        mockMvc.perform(delete("/api/v1/videos/{videoId}/likes", videoId)
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.likedByMe").value(false))
            .andExpect(jsonPath("$.data.likeCount").value(0));

        // Repeated unlike is safe
        mockMvc.perform(delete("/api/v1/videos/{videoId}/likes", videoId)
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.likeCount").value(0));
    }

    @Test
    void commentsSupportGuestReadAuthorDeleteAndRejectEditsOrUnauthorizedDelete() throws Exception {
        MediaFile media = createVideoMedia(customer, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.PENDING_ATTACH);
        MvcResult created = mockMvc.perform(post("/api/v1/videos")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", media.getId()))))
            .andExpect(status().isCreated())
            .andReturn();
        long videoId = objectMapper.readTree(created.getResponse().getContentAsString()).get("data").get("id").asLong();

        mockMvc.perform(post("/api/v1/videos/{videoId}/comments", videoId)
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "   "))))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/videos/{videoId}/comments", videoId)
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "a".repeat(1001)))))
            .andExpect(status().isBadRequest());

        MvcResult commentRes = mockMvc.perform(post("/api/v1/videos/{videoId}/comments", videoId)
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "  Nice product!  "))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.content").value("Nice product!"))
            .andReturn();
        long commentId = objectMapper.readTree(commentRes.getResponse().getContentAsString()).get("data").get("id").asLong();

        mockMvc.perform(get("/api/v1/videos/{videoId}/comments", videoId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(commentId));

        mockMvc.perform(delete("/api/v1/videos/{videoId}/comments/{commentId}", videoId, commentId)
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/videos/{videoId}/comments/{commentId}", videoId, commentId)
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk());

        assertThat(videoCommentRepository.countByVideoId(videoId)).isZero();

        // No edit endpoints for video or comment
        mockMvc.perform(put("/api/v1/videos/{videoId}", videoId)
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().is4xxClientError());
    }

    @Test
    void hardDeleteCleansUpDependentsDetachesMediaAndRollsBackOnOutboxFailure() throws Exception {
        MediaFile media = createVideoMedia(customer, MediaPurpose.VIDEO_SHOPPING, MediaType.VIDEO, MediaStatus.PENDING_ATTACH);
        MvcResult created = mockMvc.perform(post("/api/v1/videos")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", media.getId()))))
            .andExpect(status().isCreated())
            .andReturn();
        long videoId = objectMapper.readTree(created.getResponse().getContentAsString()).get("data").get("id").asLong();

        mockMvc.perform(post("/api/v1/videos/{videoId}/likes", videoId)
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/videos/{videoId}/comments", videoId)
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "Comment to clean"))))
            .andExpect(status().isCreated());

        // Non-owner cannot delete
        mockMvc.perform(delete("/api/v1/videos/{videoId}", videoId)
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isForbidden());

        // Rollback check if outbox fails
        doThrow(new DataAccessResourceFailureException("Simulated outbox error"))
            .when(outboxRepository).saveAllAndFlush(anyList());
        mockMvc.perform(delete("/api/v1/videos/{videoId}", videoId)
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isInternalServerError());
        assertThat(videoRepository.findById(videoId)).isPresent();
        assertThat(mediaLinkRepository.existsByMediaId(media.getId())).isTrue();

        org.mockito.Mockito.reset(outboxRepository);

        // Actual delete succeeds
        mockMvc.perform(delete("/api/v1/videos/{videoId}", videoId)
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isOk());

        assertThat(videoRepository.findById(videoId)).isEmpty();
        assertThat(videoLikeRepository.countByVideoId(videoId)).isZero();
        assertThat(videoCommentRepository.countByVideoId(videoId)).isZero();
        assertThat(mediaLinkRepository.existsByMediaId(media.getId())).isFalse();
        assertThat(mediaFileRepository.findById(media.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(media.getId())).isTrue();

        mockMvc.perform(get("/api/v1/videos/{videoId}", videoId))
            .andExpect(status().isNotFound());
    }

    private User createUserWithRole(String email, String fullName, String roleName) {
        User user = userRepository.save(User.builder()
            .email(email)
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName(fullName)
            .status(UserStatus.ACTIVE)
            .build());
        Role role = roleRepository.findByName(roleName).orElseThrow();
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private MediaFile createVideoMedia(User owner, MediaPurpose purpose, MediaType mediaType, MediaStatus status) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(mediaType)
            .storageKey("public/video-shopping/" + UUID.randomUUID() + ".mp4")
            .originalFilename("clip.mp4")
            .mimeType("video/mp4")
            .sizeBytes(1024L * 1024L)
            .snapshotProtected(false)
            .status(status)
            .expiresAt(status == MediaStatus.PENDING_ATTACH ? LocalDateTime.now().plusHours(24) : null)
            .build());
    }
}
