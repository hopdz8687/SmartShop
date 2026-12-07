package com.smartshop.modules.store;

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
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class PublicStorefrontIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
    @Autowired private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    private final List<Long> createdProductIds = new ArrayList<>();
    private final List<Long> createdCategoryIds = new ArrayList<>();
    private final List<Long> createdStoreIds = new ArrayList<>();
    private final List<Long> createdMediaIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.test.smartshop/" + inv.getArgument(0));
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    @AfterEach
    void tearDown() {
        for (Long productId : createdProductIds) {
            jdbcTemplate.update("DELETE FROM product_variants WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        }
        createdProductIds.clear();

        for (Long categoryId : createdCategoryIds) {
            jdbcTemplate.update("DELETE FROM categories WHERE id = ?", categoryId);
        }
        createdCategoryIds.clear();

        for (Long storeId : createdStoreIds) {
            jdbcTemplate.update("DELETE FROM stores WHERE id = ?", storeId);
        }
        createdStoreIds.clear();

        for (Long mediaId : createdMediaIds) {
            jdbcTemplate.update("DELETE FROM media_delete_outbox WHERE media_id = ?", mediaId);
            jdbcTemplate.update("DELETE FROM media_links WHERE media_id = ?", mediaId);
            jdbcTemplate.update("DELETE FROM media_files WHERE id = ?", mediaId);
        }
        createdMediaIds.clear();

        for (Long userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM user_roles WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        createdUserIds.clear();
    }

    @Test
    void guestCanAccessPublicStoreProductsAndDetailWithoutInternalFields() throws Exception {
        User seller = createUser("SELLER", UserStatus.ACTIVE);
        Store store = createStore(seller, StoreStatus.ACTIVE, "https://cdn.test.smartshop/cover.jpg");
        Category category = createCategory();
        Product product = createProductWithVariant(store, category, ProductStatus.ACTIVE, "SmartPhone Pro");

        // Guest GET public store
        mockMvc.perform(get("/api/v1/stores/{id}", store.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(store.getId()))
            .andExpect(jsonPath("$.data.storeName").value(store.getStoreName()))
            .andExpect(jsonPath("$.data.coverUrl").value("https://cdn.test.smartshop/cover.jpg"))
            .andExpect(jsonPath("$.data.contactEmail").value("shop@test.com"))
            .andExpect(jsonPath("$.data.contactPhone").value("0901234567"))
            .andExpect(jsonPath("$.data.userId").doesNotExist())
            .andExpect(jsonPath("$.data.deletedAt").doesNotExist())
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist());

        // Guest GET public product listing, store-filtered best_selling search, and product detail
        mockMvc.perform(get("/api/v1/products"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/products/search")
                .param("storeId", String.valueOf(store.getId()))
                .param("sort", "best_selling"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(product.getId()));

        mockMvc.perform(get("/api/v1/products/{id}", product.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(product.getId()))
            .andExpect(jsonPath("$.data.storeId").value(store.getId()));
    }

    @Test
    void rejectsMissingInactiveSuspendedAndLockedOwnerStores() throws Exception {
        User activeSeller = createUser("SELLER", UserStatus.ACTIVE);
        Store suspendedStore = createStore(activeSeller, StoreStatus.SUSPENDED, null);

        User lockedSeller = createUser("SELLER", UserStatus.LOCKED);
        Store lockedOwnerStore = createStore(lockedSeller, StoreStatus.ACTIVE, null);
        Category category = createCategory();
        createProductWithVariant(lockedOwnerStore, category, ProductStatus.ACTIVE, "Hidden Locked Product");

        mockMvc.perform(get("/api/v1/stores/{id}", 9999999L))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("STORE_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/stores/{id}", suspendedStore.getId()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("STORE_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/stores/{id}", lockedOwnerStore.getId()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("STORE_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/products/search")
                .param("storeId", String.valueOf(lockedOwnerStore.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").isEmpty());
    }

    @Test
    void storeProductSearchFiltersByStoreCategoryPriceSortAndPagination() throws Exception {
        User seller1 = createUser("SELLER", UserStatus.ACTIVE);
        User seller2 = createUser("SELLER", UserStatus.ACTIVE);
        Store store1 = createStore(seller1, StoreStatus.ACTIVE, null);
        Store store2 = createStore(seller2, StoreStatus.ACTIVE, null);

        Category catPhones = createCategory();
        Category catLaptops = createCategory();

        Product cheapPhone = createProductWithVariant(store1, catPhones, ProductStatus.ACTIVE, "Alpha Phone Lite", new BigDecimal("100000.00"));
        Product midPhone = createProductWithVariant(store1, catPhones, ProductStatus.ACTIVE, "Alpha Phone Pro", new BigDecimal("250000.00"));
        Product laptop = createProductWithVariant(store1, catLaptops, ProductStatus.ACTIVE, "Alpha Laptop", new BigDecimal("500000.00"));
        createProductWithVariant(store1, catPhones, ProductStatus.INACTIVE, "Alpha Hidden", new BigDecimal("150000.00"));
        createProductWithVariant(store2, catPhones, ProductStatus.ACTIVE, "Alpha Other Shop Phone", new BigDecimal("120000.00"));

        // Store isolation + pagination (size=2, 3 active products in store1)
        mockMvc.perform(get("/api/v1/products/search")
                .param("storeId", String.valueOf(store1.getId()))
                .param("keyword", "Alpha")
                .param("sort", "price_asc")
                .param("page", "0")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(3))
            .andExpect(jsonPath("$.data.totalPages").value(2))
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andExpect(jsonPath("$.data.content[0].id").value(cheapPhone.getId()))
            .andExpect(jsonPath("$.data.content[1].id").value(midPhone.getId()));

        mockMvc.perform(get("/api/v1/products/search")
                .param("storeId", String.valueOf(store1.getId()))
                .param("keyword", "Alpha")
                .param("sort", "price_asc")
                .param("page", "1")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(laptop.getId()));

        // Category + Price range + price_desc
        mockMvc.perform(get("/api/v1/products/search")
                .param("storeId", String.valueOf(store1.getId()))
                .param("categoryId", String.valueOf(catPhones.getId()))
                .param("minPrice", "150000")
                .param("maxPrice", "300000")
                .param("sort", "price_desc"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(midPhone.getId()));

        // best_selling + newest succeed for Guest
        mockMvc.perform(get("/api/v1/products/search")
                .param("storeId", String.valueOf(store1.getId()))
                .param("sort", "best_selling"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(3));
    }

    @Test
    void priceRangeFilterRequiresSingleVariantMatchingBothBoundsAcrossAllSorts() throws Exception {
        User seller = createUser("SELLER", UserStatus.ACTIVE);
        Store store = createStore(seller, StoreStatus.ACTIVE, null);
        Category category = createCategory();

        // Single product with two variants: 100.000 and 500.000
        Product multiVariantProduct = createProductWithVariant(
            store,
            category,
            ProductStatus.ACTIVE,
            "Dual Variant Product",
            new BigDecimal("100000.00")
        );
        variantRepository.saveAndFlush(ProductVariant.builder()
            .product(multiVariantProduct)
            .variantName("High Tier")
            .sku("SKU-HIGH-" + UUID.randomUUID().toString().substring(0, 8))
            .price(new BigDecimal("500000.00"))
            .stockQuantity(5)
            .isDefault(false)
            .status(VariantStatus.ACTIVE)
            .build());

        for (String sort : List.of("newest", "price_asc", "price_desc", "best_selling")) {
            // 200.000 - 300.000: neither 100.000 nor 500.000 is in [200.000, 300.000] -> excluded
            mockMvc.perform(get("/api/v1/products/search")
                    .param("storeId", String.valueOf(store.getId()))
                    .param("minPrice", "200000")
                    .param("maxPrice", "300000")
                    .param("sort", sort))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0))
                .andExpect(jsonPath("$.data.content").isEmpty());

            // 400.000 - 600.000: 500.000 variant matches -> included
            mockMvc.perform(get("/api/v1/products/search")
                    .param("storeId", String.valueOf(store.getId()))
                    .param("minPrice", "400000")
                    .param("maxPrice", "600000")
                    .param("sort", sort))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(multiVariantProduct.getId()));

            // minPrice = 200.000 only: 500.000 variant matches -> included
            mockMvc.perform(get("/api/v1/products/search")
                    .param("storeId", String.valueOf(store.getId()))
                    .param("minPrice", "200000")
                    .param("sort", sort))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(multiVariantProduct.getId()));

            // maxPrice = 300.000 only: 100.000 variant matches -> included
            mockMvc.perform(get("/api/v1/products/search")
                    .param("storeId", String.valueOf(store.getId()))
                    .param("maxPrice", "300000")
                    .param("sort", sort))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].id").value(multiVariantProduct.getId()));
        }
    }

    @Test
    void sellerCanUpdateCoverAndRejectsInvalidPurposeOrNonOwnerMedia() throws Exception {
        User seller = createUser("SELLER", UserStatus.ACTIVE);
        User otherUser = createUser("CUSTOMER", UserStatus.ACTIVE);
        Store store = createStore(seller, StoreStatus.ACTIVE, null);

        String sellerToken = "Bearer " + jwtService.generateToken(seller.getId(), seller.getEmail(), List.of("SELLER"));
        String customerToken = "Bearer " + jwtService.generateToken(otherUser.getId(), otherUser.getEmail(), List.of("CUSTOMER"));

        MediaFile cover1 = createImageMedia(seller, MediaPurpose.STORE_COVER);
        MediaFile cover2 = createImageMedia(seller, MediaPurpose.STORE_COVER);
        MediaFile wrongPurpose = createImageMedia(seller, MediaPurpose.STORE_LOGO);
        MediaFile otherOwnerCover = createImageMedia(otherUser, MediaPurpose.STORE_COVER);

        // Non-seller rejected
        mockMvc.perform(put("/api/v1/seller/stores/me/cover")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", cover1.getId()))))
            .andExpect(status().isForbidden());

        // Wrong purpose rejected
        mockMvc.perform(put("/api/v1/seller/stores/me/cover")
                .header("Authorization", sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", wrongPurpose.getId()))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_PURPOSE_ENTITY_MISMATCH"));

        // Non-owner media rejected
        mockMvc.perform(put("/api/v1/seller/stores/me/cover")
                .header("Authorization", sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", otherOwnerCover.getId()))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        // First cover attach succeeds
        mockMvc.perform(put("/api/v1/seller/stores/me/cover")
                .header("Authorization", sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", cover1.getId()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.coverUrl").value("https://cdn.test.smartshop/" + cover1.getStorageKey()));

        assertThat(mediaFileRepository.findById(cover1.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);

        // Replacing cover detaches cover1 -> PENDING_DELETE + outbox
        mockMvc.perform(put("/api/v1/seller/stores/me/cover")
                .header("Authorization", sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", cover2.getId()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.coverUrl").value("https://cdn.test.smartshop/" + cover2.getStorageKey()));

        assertThat(mediaLinkRepository.existsByMediaId(cover1.getId())).isFalse();
        assertThat(mediaFileRepository.findById(cover1.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findByMediaId(cover1.getId()))
            .isPresent()
            .get()
            .extracting(o -> o.getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.PENDING);
    }

    private User createUser(String roleName, UserStatus status) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email("shop02-" + UUID.randomUUID() + "@test.com")
            .passwordHash("encoded-pw")
            .fullName("Test " + roleName)
            .status(status)
            .build());
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        createdUserIds.add(user.getId());
        return user;
    }

    private Store createStore(User owner, StoreStatus status, String coverUrl) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(owner)
            .storeName("Shop " + uid)
            .slug("shop-" + uid)
            .description("Mô tả cửa hàng " + uid)
            .coverUrl(coverUrl)
            .contactEmail("shop@test.com")
            .contactPhone("0901234567")
            .status(status)
            .build());
        createdStoreIds.add(store.getId());
        return store;
    }

    private Category createCategory() {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Category category = categoryRepository.saveAndFlush(Category.builder()
            .name("Cat " + uid)
            .slug("cat-" + uid)
            .status(CategoryStatus.ACTIVE)
            .build());
        createdCategoryIds.add(category.getId());
        return category;
    }

    private Product createProductWithVariant(Store store, Category category, ProductStatus status, String name) {
        return createProductWithVariant(store, category, status, name, new BigDecimal("199000.00"));
    }

    private Product createProductWithVariant(
        Store store,
        Category category,
        ProductStatus status,
        String name,
        BigDecimal price
    ) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Product product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(category)
            .name(name)
            .slug("prod-" + uid)
            .status(status)
            .build());
        variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .variantName("Default")
            .sku("SKU-" + uid)
            .price(price)
            .stockQuantity(10)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());
        createdProductIds.add(product.getId());
        return product;
    }

    private MediaFile createImageMedia(User owner, MediaPurpose purpose) {
        MediaFile file = mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(com.smartshop.modules.media.entity.MediaType.IMAGE)
            .mimeType("image/jpeg")
            .originalFilename("banner.jpg")
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .storageKey("store-cover/" + UUID.randomUUID() + ".jpg")
            .sizeBytes(2048L)
            .checksumSha256(UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", ""))
            .status(MediaStatus.PENDING_ATTACH)
            .expiresAt(LocalDateTime.now().plusHours(1))
            .build());
        createdMediaIds.add(file.getId());
        return file;
    }

    @Test
    void publicStoreIncludesSafeOwnerSummaryAndHidesInactiveOrLockedStores() throws Exception {
        User activeOwner = createUser("SELLER", UserStatus.ACTIVE);
        activeOwner.setUsername("owner_ok_" + UUID.randomUUID().toString().substring(0, 6));
        activeOwner.setAvatarUrl("https://cdn.test.smartshop/owner-avatar.jpg");
        activeOwner = userRepository.saveAndFlush(activeOwner);
        User customer = createUser("CUSTOMER", UserStatus.ACTIVE);
        Store activeStore = createStore(activeOwner, StoreStatus.ACTIVE, null);

        // Guest sees public store with safe owner summary and no PII
        mockMvc.perform(get("/api/v1/stores/{id}", activeStore.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(activeStore.getId()))
            .andExpect(jsonPath("$.data.storeName").value(activeStore.getStoreName()))
            .andExpect(jsonPath("$.data.owner.userId").value(activeOwner.getId()))
            .andExpect(jsonPath("$.data.owner.fullName").value(activeOwner.getFullName()))
            .andExpect(jsonPath("$.data.owner.username").value(activeOwner.getUsername()))
            .andExpect(jsonPath("$.data.owner.avatarUrl").value("https://cdn.test.smartshop/owner-avatar.jpg"))
            .andExpect(jsonPath("$.data.owner.email").doesNotExist())
            .andExpect(jsonPath("$.data.owner.phone").doesNotExist())
            .andExpect(jsonPath("$.data.owner.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.data.owner.tokenVersion").doesNotExist());

        // Customer sees same owner summary
        String customerToken = "Bearer " + jwtService.generateToken(customer.getId(), customer.getEmail(), List.of("CUSTOMER"));
        mockMvc.perform(get("/api/v1/stores/{id}", activeStore.getId())
                .header("Authorization", customerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.owner.userId").value(activeOwner.getId()))
            .andExpect(jsonPath("$.data.owner.username").value(activeOwner.getUsername()));

        // Locked owner -> store is not public (404)
        User lockedOwner = createUser("SELLER", UserStatus.LOCKED);
        Store lockedOwnerStore = createStore(lockedOwner, StoreStatus.ACTIVE, null);
        mockMvc.perform(get("/api/v1/stores/{id}", lockedOwnerStore.getId()))
            .andExpect(status().isNotFound());

        // Soft-deleted owner -> store is not public (404)
        User deletedOwner = createUser("SELLER", UserStatus.ACTIVE);
        deletedOwner.setDeletedAt(LocalDateTime.now());
        deletedOwner = userRepository.saveAndFlush(deletedOwner);
        Store deletedOwnerStore = createStore(deletedOwner, StoreStatus.ACTIVE, null);
        mockMvc.perform(get("/api/v1/stores/{id}", deletedOwnerStore.getId()))
            .andExpect(status().isNotFound());

        // Suspended store -> not public (404)
        User suspOwner = createUser("SELLER", UserStatus.ACTIVE);
        Store suspStore = createStore(suspOwner, StoreStatus.SUSPENDED, null);
        mockMvc.perform(get("/api/v1/stores/{id}", suspStore.getId()))
            .andExpect(status().isNotFound());
    }
}
