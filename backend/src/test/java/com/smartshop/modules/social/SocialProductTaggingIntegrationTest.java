package com.smartshop.modules.social;

import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductImage;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.social.entity.SocialPostProduct;
import com.smartshop.modules.social.repository.SocialPostProductRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SocialProductTaggingIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository productVariantRepository;
    @Autowired private ProductImageRepository productImageRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private SocialPostRepository socialPostRepository;
    @Autowired private SocialPostProductRepository socialPostProductRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;
    private final List<Long> createdPostIds = new ArrayList<>();
    private final List<Long> createdProductIds = new ArrayList<>();
    private final List<Long> createdStoreIds = new ArrayList<>();
    private final List<Long> createdCategoryIds = new ArrayList<>();
    private final List<Long> createdMediaIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.example.com/" + inv.getArgument(0));
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    @AfterEach
    void tearDown() {
        for (Long postId : createdPostIds) {
            jdbcTemplate.update("DELETE FROM social_post_products WHERE post_id = ?", postId);
            jdbcTemplate.update(
                "DELETE FROM media_links WHERE entity_type = 'SOCIAL_POST' AND entity_id = ?",
                postId
            );
            jdbcTemplate.update("DELETE FROM social_posts WHERE id = ?", postId);
        }
        createdPostIds.clear();

        for (Long productId : createdProductIds) {
            jdbcTemplate.update(
                "DELETE FROM media_links WHERE entity_type = 'PRODUCT' AND entity_id = ?",
                productId
            );
            jdbcTemplate.update("DELETE FROM product_images WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM product_variants WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        }
        createdProductIds.clear();

        if (!createdStoreIds.isEmpty()) {
            storeRepository.deleteAllById(createdStoreIds);
            createdStoreIds.clear();
        }
        if (!createdCategoryIds.isEmpty()) {
            categoryRepository.deleteAllById(createdCategoryIds);
            createdCategoryIds.clear();
        }
        if (!createdMediaIds.isEmpty()) {
            mediaFileRepository.deleteAllById(createdMediaIds);
            createdMediaIds.clear();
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
            .email("social06-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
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

    private String tokenFor(User user, String roleName) {
        return "Bearer " + jwtService.generateToken(user.getId(), user.getEmail(), List.of(roleName));
    }

    private Category createCategory(String name, CategoryStatus status) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Category category = categoryRepository.saveAndFlush(Category.builder()
            .name(name + " " + uid)
            .slug("cat-" + uid)
            .status(status)
            .build());
        createdCategoryIds.add(category.getId());
        return category;
    }

    private Store createStore(User owner, String name, StoreStatus status, LocalDateTime deletedAt) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(owner)
            .storeName(name + " " + uid)
            .slug("store-" + uid)
            .status(status)
            .deletedAt(deletedAt)
            .build());
        createdStoreIds.add(store.getId());
        return store;
    }

    private Product createProduct(
        Store store,
        Category category,
        String name,
        ProductStatus status,
        LocalDateTime deletedAt
    ) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Product product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(category)
            .name(name)
            .slug("prod-" + uid)
            .status(status)
            .deletedAt(deletedAt)
            .build());
        createdProductIds.add(product.getId());
        return product;
    }

    private ProductVariant createVariant(Product product, BigDecimal price, VariantStatus status) {
        return productVariantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .sku("SKU-" + UUID.randomUUID().toString().substring(0, 10))
            .variantName("Default")
            .price(price)
            .stockQuantity(10)
            .status(status)
            .isDefault(true)
            .build());
    }

    private ProductImage createPrimaryImage(Product product, String url) {
        return productImageRepository.saveAndFlush(ProductImage.builder()
            .product(product)
            .imageUrl(url)
            .isPrimary(true)
            .displayOrder(0)
            .build());
    }

    private MediaFile createMediaFile(User owner, MediaPurpose purpose, MediaStatus status, String key) {
        MediaFile media = mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(com.smartshop.modules.media.entity.MediaType.IMAGE)
            .storageKey(key)
            .originalFilename("photo.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .status(status)
            .build());
        createdMediaIds.add(media.getId());
        return media;
    }

    private Long extractPostId(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        Long id = root.path("data").path("id").asLong();
        createdPostIds.add(id);
        return id;
    }

    @Test
    void createPostProductTaggingRulesAndRollback() throws Exception {
        User customer = createUser("CUSTOMER", "Customer");
        User sellerA = createUser("SELLER", "Seller A");
        User sellerB = createUser("SELLER", "Seller B");
        User admin = createUser("ADMIN", "Admin");

        String customerToken = tokenFor(customer, "CUSTOMER");
        String sellerAToken = tokenFor(sellerA, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        Category activeCat = createCategory("Active Cat", CategoryStatus.ACTIVE);
        Category inactiveCat = createCategory("Inactive Cat", CategoryStatus.INACTIVE);

        Store activeStoreB = createStore(sellerB, "Store B", StoreStatus.ACTIVE, null);
        Store inactiveStore = createStore(createUser("SELLER", "Inactive Owner"), "Inactive Store", StoreStatus.INACTIVE, null);
        Store deletedStore = createStore(createUser("SELLER", "Deleted Owner"), "Deleted Store", StoreStatus.ACTIVE, LocalDateTime.now());

        List<Product> activeProducts = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            Product p = createProduct(activeStoreB, activeCat, "Product " + i, ProductStatus.ACTIVE, null);
            createVariant(p, new BigDecimal(i * 10000), VariantStatus.ACTIVE);
            activeProducts.add(p);
        }

        Product inactiveProd = createProduct(activeStoreB, activeCat, "Inactive Prod", ProductStatus.INACTIVE, null);
        Product deletedProd = createProduct(activeStoreB, activeCat, "Deleted Prod", ProductStatus.ACTIVE, LocalDateTime.now());
        Product prodInInactiveStore = createProduct(inactiveStore, activeCat, "Inactive Store Prod", ProductStatus.ACTIVE, null);
        Product prodInDeletedStore = createProduct(deletedStore, activeCat, "Deleted Store Prod", ProductStatus.ACTIVE, null);
        Product prodInInactiveCat = createProduct(activeStoreB, inactiveCat, "Inactive Cat Prod", ProductStatus.ACTIVE, null);

        // 1. Create without productIds -> products = []
        MvcResult noTagsRes = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"No product tags\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.products").isArray())
            .andExpect(jsonPath("$.data.products.length()").value(0))
            .andReturn();
        extractPostId(noTagsRes);

        // 2. CUSTOMER, SELLER (cross-store), ADMIN can tag valid public products; 5 products preserve order
        List<Long> fiveIds = activeProducts.subList(0, 5).stream().map(Product::getId).toList();
        Long customerTaggedPostId = extractPostId(mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Customer tag\",\"productIds\":[" + fiveIds.get(0) + "]}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.products.length()").value(1))
            .andExpect(jsonPath("$.data.products[0].id").value(fiveIds.get(0)))
            .andExpect(jsonPath("$.data.products[0].available").value(true))
            .andReturn());
        List<SocialPostProduct> customerSavedTags = socialPostProductRepository
            .findByPostIdOrderByDisplayOrderAscIdAsc(customerTaggedPostId);
        assertThat(customerSavedTags).hasSize(1);
        assertThat(customerSavedTags.get(0).getProduct().getId()).isEqualTo(fiveIds.get(0));

        MvcResult fiveTagsRes = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", sellerAToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Five tags\",\"productIds\":" + objectMapper.writeValueAsString(fiveIds) + "}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.products.length()").value(5))
            .andExpect(jsonPath("$.data.products[0].id").value(fiveIds.get(0)))
            .andExpect(jsonPath("$.data.products[4].id").value(fiveIds.get(4)))
            .andExpect(jsonPath("$.data.products[0].available").value(true))
            .andReturn();
        extractPostId(fiveTagsRes);

        MvcResult adminTagRes = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Admin tag\",\"productIds\":[" + fiveIds.get(0) + "]}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.products.length()").value(1))
            .andReturn();
        extractPostId(adminTagRes);

        // 3. Exceed 5 products -> 400 PRODUCT_TAG_LIMIT_EXCEEDED
        List<Long> sixIds = activeProducts.stream().map(Product::getId).toList();
        long countBeforeFailures = socialPostRepository.count();
        long linksBeforeFailures = socialPostProductRepository.count();

        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Six tags\",\"productIds\":" + objectMapper.writeValueAsString(sixIds) + "}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_TAG_LIMIT_EXCEEDED"));

        // 4. Duplicate productId -> 400 DUPLICATE_PRODUCT_TAG
        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Dup\",\"productIds\":[" + fiveIds.get(0) + "," + fiveIds.get(0) + "]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("DUPLICATE_PRODUCT_TAG"));

        // 5. Invalid/non-public products (including partial list with valid + invalid) -> 404 PRODUCT_NOT_FOUND & full rollback
        for (Long badId : List.of(
            999999999L,
            inactiveProd.getId(),
            deletedProd.getId(),
            prodInInactiveStore.getId(),
            prodInDeletedStore.getId(),
            prodInInactiveCat.getId()
        )) {
            mockMvc.perform(post("/api/v1/social/posts")
                    .header("Authorization", customerToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"content\":\"Bad tag\",\"productIds\":[" + fiveIds.get(0) + "," + badId + "]}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("PRODUCT_NOT_FOUND"));
        }

        assertThat(socialPostRepository.count()).isEqualTo(countBeforeFailures);
        assertThat(socialPostProductRepository.count()).isEqualTo(linksBeforeFailures);
    }

    @Test
    void updatePostProductTaggingSyncAndRollback() throws Exception {
        User author = createUser("CUSTOMER", "Author");
        User other = createUser("CUSTOMER", "Other");
        User seller = createUser("SELLER", "Store Owner");

        String authorToken = tokenFor(author, "CUSTOMER");
        String otherToken = tokenFor(other, "CUSTOMER");

        Category cat = createCategory("Cat", CategoryStatus.ACTIVE);
        Store store = createStore(seller, "Store", StoreStatus.ACTIVE, null);

        Product p1 = createProduct(store, cat, "P1", ProductStatus.ACTIVE, null);
        Product p2 = createProduct(store, cat, "P2", ProductStatus.ACTIVE, null);
        Product p3 = createProduct(store, cat, "P3", ProductStatus.ACTIVE, null);
        Product p4 = createProduct(store, cat, "P4", ProductStatus.ACTIVE, null);
        Product p5 = createProduct(store, cat, "P5", ProductStatus.ACTIVE, null);
        Product p6 = createProduct(store, cat, "P6", ProductStatus.ACTIVE, null);
        Product inactive = createProduct(store, cat, "Inactive", ProductStatus.INACTIVE, null);

        MediaFile media1 = createMediaFile(author, MediaPurpose.SOCIAL_POST, MediaStatus.PENDING_ATTACH, "social/test1.jpg");
        MediaFile media2 = createMediaFile(author, MediaPurpose.SOCIAL_POST, MediaStatus.PENDING_ATTACH, "social/test2.jpg");

        // Create post with media1 and [p1, p2]
        Long postId = extractPostId(mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Initial\",\"mediaIds\":[" + media1.getId() + "],\"productIds\":[" + p1.getId() + "," + p2.getId() + "]}"))
            .andExpect(status().isCreated())
            .andReturn());

        // 1. Omitted productIds -> preserves [p1, p2]
        mockMvc.perform(put("/api/v1/social/posts/{postId}", postId)
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Updated content only\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.products.length()").value(2))
            .andExpect(jsonPath("$.data.products[0].id").value(p1.getId()))
            .andExpect(jsonPath("$.data.products[1].id").value(p2.getId()));

        // 2. Explicit productIds: null -> preserves [p1, p2]
        mockMvc.perform(put("/api/v1/social/posts/{postId}", postId)
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Null productIds\",\"productIds\":null}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.products.length()").value(2));

        // 3. Keep p2, remove p1, add p3 in new order [p3, p2]
        mockMvc.perform(put("/api/v1/social/posts/{postId}", postId)
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Reordered\",\"productIds\":[" + p3.getId() + "," + p2.getId() + "]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.products.length()").value(2))
            .andExpect(jsonPath("$.data.products[0].id").value(p3.getId()))
            .andExpect(jsonPath("$.data.products[1].id").value(p2.getId()));

        // 4. Non-author -> 403 ACCESS_DENIED, no changes
        mockMvc.perform(put("/api/v1/social/posts/{postId}", postId)
                .header("Authorization", otherToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Hack\",\"productIds\":[]}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        // 5. Combined mediaIds + invalid productIds -> rolls back both media and product links
        mockMvc.perform(put("/api/v1/social/posts/{postId}", postId)
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Fail combo\",\"mediaIds\":[" + media2.getId() + "],\"productIds\":[" + p1.getId() + "," + inactive.getId() + "]}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_NOT_FOUND"));

        // Duplicate & limit exceeded on update -> no changes
        mockMvc.perform(put("/api/v1/social/posts/{postId}", postId)
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Dup\",\"productIds\":[" + p1.getId() + "," + p1.getId() + "]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("DUPLICATE_PRODUCT_TAG"));

        mockMvc.perform(put("/api/v1/social/posts/{postId}", postId)
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Too many\",\"productIds\":[" + p1.getId() + "," + p2.getId() + "," + p3.getId() + "," + p4.getId() + "," + p5.getId() + "," + p6.getId() + "]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_TAG_LIMIT_EXCEEDED"));

        // Verify media1 and [p3, p2] are still intact
        mockMvc.perform(get("/api/v1/social/posts/{postId}", postId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("Reordered"))
            .andExpect(jsonPath("$.data.media.length()").value(1))
            .andExpect(jsonPath("$.data.media[0].mediaId").value(media1.getId()))
            .andExpect(jsonPath("$.data.products.length()").value(2))
            .andExpect(jsonPath("$.data.products[0].id").value(p3.getId()))
            .andExpect(jsonPath("$.data.products[1].id").value(p2.getId()));

        // 6. Empty list [] -> removes all product tags
        mockMvc.perform(put("/api/v1/social/posts/{postId}", postId)
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Cleared tags\",\"productIds\":[]}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.products.length()").value(0));

        assertThat(socialPostProductRepository.findByPostIdOrderByDisplayOrderAscIdAsc(postId)).isEmpty();
    }

    @Test
    void hydrationDynamicAvailabilityPricingAndImages() throws Exception {
        User author = createUser("CUSTOMER", "Feed Author");
        User seller = createUser("SELLER", "Catalog Seller");
        String authorToken = tokenFor(author, "CUSTOMER");

        Category cat = createCategory("Electronics", CategoryStatus.ACTIVE);
        Store store = createStore(seller, "Tech Store", StoreStatus.ACTIVE, null);

        Product p1 = createProduct(store, cat, "Phone X", ProductStatus.ACTIVE, null);
        ProductVariant p1Var1 = createVariant(p1, new BigDecimal("500000.00"), VariantStatus.ACTIVE);
        ProductVariant p1Var2 = productVariantRepository.saveAndFlush(ProductVariant.builder()
            .product(p1)
            .sku("SKU-" + UUID.randomUUID().toString().substring(0, 10))
            .variantName("Pro")
            .price(new BigDecimal("700000.00"))
            .stockQuantity(5)
            .status(VariantStatus.ACTIVE)
            .isDefault(false)
            .build());
        createPrimaryImage(p1, "https://cdn.example.com/phone-x.jpg");

        // p2 uses MediaLink fallback for primaryImageUrl and has no active variant later
        Product p2 = createProduct(store, cat, "Case Y", ProductStatus.ACTIVE, null);
        ProductVariant p2Var = createVariant(p2, new BigDecimal("50000.00"), VariantStatus.ACTIVE);
        MediaFile p2Media = createMediaFile(seller, MediaPurpose.PRODUCT_IMAGE, MediaStatus.ATTACHED, "products/case-y.jpg");
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(p2Media)
            .entityType(MediaEntityType.PRODUCT)
            .entityId(p2.getId())
            .displayOrder(0)
            .build());

        Long postId = extractPostId(mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Check these out\",\"productIds\":[" + p1.getId() + "," + p2.getId() + "]}"))
            .andExpect(status().isCreated())
            .andReturn());

        // 1. Feed, Post Detail, My Posts all hydrate ordered products
        mockMvc.perform(get("/api/v1/social/feed").param("size", "20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[?(@.id==" + postId + ")].products[0].id").value(p1.getId().intValue()))
            .andExpect(jsonPath("$.data.content[?(@.id==" + postId + ")].products[0].minPrice").value(500000.0))
            .andExpect(jsonPath("$.data.content[?(@.id==" + postId + ")].products[0].primaryImageUrl").value("https://cdn.example.com/phone-x.jpg"))
            .andExpect(jsonPath("$.data.content[?(@.id==" + postId + ")].products[1].id").value(p2.getId().intValue()))
            .andExpect(jsonPath("$.data.content[?(@.id==" + postId + ")].products[1].primaryImageUrl").isNotEmpty());

        mockMvc.perform(get("/api/v1/social/posts/me").header("Authorization", authorToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].products.length()").value(2));

        // 2. Dynamic price update & no active variant -> minPrice reflects live data (not snapshot)
        p1Var1.setPrice(new BigDecimal("420000.00"));
        productVariantRepository.saveAndFlush(p1Var1);
        p2Var.setStatus(VariantStatus.INACTIVE);
        productVariantRepository.saveAndFlush(p2Var);

        mockMvc.perform(get("/api/v1/social/posts/{postId}", postId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.products[0].minPrice").value(420000.0))
            .andExpect(jsonPath("$.data.products[1].available").value(true))
            .andExpect(jsonPath("$.data.products[1].minPrice").value(nullValue()));

        // 3. Product becomes INACTIVE -> post still visible, product available=false, no price/slug/image, link preserved
        p1.setStatus(ProductStatus.INACTIVE);
        productRepository.saveAndFlush(p1);

        mockMvc.perform(get("/api/v1/social/posts/{postId}", postId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.products.length()").value(2))
            .andExpect(jsonPath("$.data.products[0].available").value(false))
            .andExpect(jsonPath("$.data.products[0].minPrice").value(nullValue()))
            .andExpect(jsonPath("$.data.products[0].slug").value(nullValue()))
            .andExpect(jsonPath("$.data.products[0].primaryImageUrl").value(nullValue()));

        // Re-activate p1 -> available=true again
        p1.setStatus(ProductStatus.ACTIVE);
        productRepository.saveAndFlush(p1);
        mockMvc.perform(get("/api/v1/social/posts/{postId}", postId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.products[0].available").value(true))
            .andExpect(jsonPath("$.data.products[0].minPrice").value(420000.0));

        // 4. Category INACTIVE -> available=false; restore -> available=true
        cat.setStatus(CategoryStatus.INACTIVE);
        categoryRepository.saveAndFlush(cat);
        mockMvc.perform(get("/api/v1/social/posts/{postId}", postId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.products[0].available").value(false));
        cat.setStatus(CategoryStatus.ACTIVE);
        categoryRepository.saveAndFlush(cat);

        // 5. Store INACTIVE -> available=false; restore -> available=true
        store.setStatus(StoreStatus.INACTIVE);
        storeRepository.saveAndFlush(store);
        mockMvc.perform(get("/api/v1/social/posts/{postId}", postId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.products[0].available").value(false));
        store.setStatus(StoreStatus.ACTIVE);
        storeRepository.saveAndFlush(store);

        // 6. Product soft-deleted -> available=false, link preserved in DB
        p1.setDeletedAt(LocalDateTime.now());
        productRepository.saveAndFlush(p1);
        mockMvc.perform(get("/api/v1/social/posts/{postId}", postId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.products[0].available").value(false));

        assertThat(socialPostProductRepository.findByPostIdOrderByDisplayOrderAscIdAsc(postId)).hasSize(2);
    }
}
