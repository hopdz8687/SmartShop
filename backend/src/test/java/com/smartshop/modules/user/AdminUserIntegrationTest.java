package com.smartshop.modules.user;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaDeleteOutbox;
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
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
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
import com.smartshop.modules.user.service.AdminUserService;
import com.smartshop.security.JwtProperties;
import com.smartshop.security.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import javax.crypto.SecretKey;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AdminUserIntegrationTest {

    private static final String INITIAL_PASSWORD = "Password123!";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JwtProperties jwtProperties;

    @Autowired
    private PasswordEncoder passwordEncoder;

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
    private ProductVariantRepository variantRepository;

    @Autowired
    private AdminUserService adminUserService;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private SocialPostRepository socialPostRepository;

    @MockitoSpyBean
    private MediaLinkService mediaLinkService;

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

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0, String.class));

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        customer = createUserWithRole("adm-cust-" + suffix + "@smartshop.local", "Customer " + suffix, "CUSTOMER");
        seller = createUserWithRole("adm-sell-" + suffix + "@smartshop.local", "Seller " + suffix, "SELLER");
        admin = createUserWithRole("adm-root-" + suffix + "@smartshop.local", "Admin " + suffix, "ADMIN");

        customerToken = jwtService.generateToken(customer.getId(), customer.getEmail(), List.of("CUSTOMER"), 0);
        sellerToken = jwtService.generateToken(seller.getId(), seller.getEmail(), List.of("SELLER"), 0);
        adminToken = jwtService.generateToken(admin.getId(), admin.getEmail(), List.of("ADMIN"), 0);
    }

    @Test
    void adminEndpointsRequireAdminRoleAndRejectLegacyTokenWithoutVersion() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/users")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/users")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/admin/users")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true));

        // JWT without tokenVersion claim must be rejected
        SecretKey key = Keys.hmacShaKeyFor(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));
        String legacyToken = Jwts.builder()
            .subject(String.valueOf(admin.getId()))
            .claim("email", admin.getEmail())
            .claim("roles", List.of("ADMIN"))
            .issuedAt(new Date())
            .expiration(new Date(System.currentTimeMillis() + 60_000))
            .signWith(key, Jwts.SIG.HS256)
            .compact();

        mockMvc.perform(get("/api/v1/admin/users")
                .header("Authorization", "Bearer " + legacyToken))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void searchAndFilterByNameEmailIdRoleAndStatusWork() throws Exception {
        mockMvc.perform(get("/api/v1/admin/users")
                .header("Authorization", "Bearer " + adminToken)
                .param("keyword", customer.getEmail()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", hasItem(customer.getId().intValue())));

        mockMvc.perform(get("/api/v1/admin/users")
                .header("Authorization", "Bearer " + adminToken)
                .param("keyword", String.valueOf(seller.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", hasItem(seller.getId().intValue())));

        mockMvc.perform(get("/api/v1/admin/users")
                .header("Authorization", "Bearer " + adminToken)
                .param("role", "SELLER")
                .param("status", "ACTIVE")
                .param("keyword", seller.getFullName()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(seller.getId()))
            .andExpect(jsonPath("$.data.content[0].roles", hasItem("SELLER")))
            .andExpect(jsonPath("$.data.content[0].passwordHash").doesNotExist());

        mockMvc.perform(get("/api/v1/admin/users/{id}", customer.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.email").value(customer.getEmail()))
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist());
    }

    @Test
    void updateUserUpdatesNameAndEmailRejectsDuplicateEmailAndIgnoresRoles() throws Exception {
        String newEmail = "updated-" + UUID.randomUUID().toString().substring(0, 8) + "@smartshop.local";

        MvcResult result = mockMvc.perform(patch("/api/v1/admin/users/{id}", customer.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "fullName", "Updated Customer Name",
                    "email", newEmail,
                    "roles", List.of("ADMIN")
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.fullName").value("Updated Customer Name"))
            .andExpect(jsonPath("$.data.email").value(newEmail))
            .andExpect(jsonPath("$.data.roles", hasItem("CUSTOMER")))
            .andExpect(jsonPath("$.data.roles", not(hasItem("ADMIN"))))
            .andReturn();

        assertThat(result.getResponse().getContentAsString()).doesNotContain("passwordHash");

        // Duplicate email must be rejected
        mockMvc.perform(patch("/api/v1/admin/users/{id}", customer.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "fullName", "Updated Customer Name",
                    "email", seller.getEmail()
                ))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("EMAIL_ALREADY_EXISTS"));
    }

    @Test
    void resetPasswordHashesWithBcryptAndImmediatelyInvalidatesOldJwtViaTokenVersion() throws Exception {
        // Old JWT works before reset
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isOk());

        String newPassword = "NewAdminSetPassword123!";
        mockMvc.perform(patch("/api/v1/admin/users/{id}/password", customer.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "newPassword", newPassword,
                    "confirmPassword", newPassword
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true));

        User reloaded = userRepository.findById(customer.getId()).orElseThrow();
        assertThat(reloaded.getTokenVersion()).isEqualTo(1);
        assertThat(passwordEncoder.matches(newPassword, reloaded.getPasswordHash())).isTrue();

        // Old JWT (tokenVersion = 0) must be rejected immediately
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isUnauthorized());

        // Login with new password yields valid JWT with tokenVersion = 1
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", customer.getEmail(),
                    "password", newPassword
                ))))
            .andExpect(status().isOk())
            .andReturn();

        JsonNode loginJson = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String freshToken = loginJson.path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + freshToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(customer.getId()));
    }

    @Test
    void lockUnlockAndSoftDeleteAnonymizeEmailAndAllowReRegistration() throws Exception {
        // Lock customer -> increments tokenVersion to 1
        mockMvc.perform(patch("/api/v1/admin/users/{id}/lock", customer.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("LOCKED"));

        assertThat(userRepository.findById(customer.getId()).orElseThrow().getTokenVersion()).isEqualTo(1);

        // Idempotent lock must not increment tokenVersion again
        mockMvc.perform(patch("/api/v1/admin/users/{id}/lock", customer.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("LOCKED"));

        assertThat(userRepository.findById(customer.getId()).orElseThrow().getTokenVersion()).isEqualTo(1);

        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isUnauthorized());

        // Unlock customer -> old pre-lock JWT must STILL be rejected
        mockMvc.perform(patch("/api/v1/admin/users/{id}/unlock", customer.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        assertThat(userRepository.findById(customer.getId()).orElseThrow().getTokenVersion()).isEqualTo(1);

        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isUnauthorized());

        // Re-login issues a fresh JWT with current tokenVersion that works normally
        MvcResult reloginRes = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", customer.getEmail(),
                    "password", INITIAL_PASSWORD
                ))))
            .andExpect(status().isOk())
            .andReturn();
        String freshCustomerToken = objectMapper.readTree(reloginRes.getResponse().getContentAsString())
            .path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + freshCustomerToken))
            .andExpect(status().isOk());

        // Soft delete customer and verify email anonymization + re-registration
        String originalEmail = customer.getEmail();
        mockMvc.perform(delete("/api/v1/admin/users/{id}", customer.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.deleted").value(true))
            .andExpect(jsonPath("$.data.status").value("INACTIVE"));

        User deletedUser = userRepository.findById(customer.getId()).orElseThrow();
        assertThat(deletedUser.getDeletedAt()).isNotNull();
        assertThat(deletedUser.getTokenVersion()).isEqualTo(2);
        assertThat(deletedUser.getEmail()).endsWith("@deleted.smartshop.invalid");
        assertThat(deletedUser.getEmail()).doesNotContain(originalEmail);

        // Old JWT is rejected
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + freshCustomerToken))
            .andExpect(status().isUnauthorized());

        // deletedOnly=true returns only soft-deleted accounts; includeDeleted=true returns both
        mockMvc.perform(get("/api/v1/admin/users")
                .header("Authorization", "Bearer " + adminToken)
                .param("deletedOnly", "true")
                .param("keyword", String.valueOf(customer.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", hasItem(customer.getId().intValue())))
            .andExpect(jsonPath("$.data.content[0].deleted").value(true));

        mockMvc.perform(get("/api/v1/admin/users")
                .header("Authorization", "Bearer " + adminToken)
                .param("deletedOnly", "true")
                .param("keyword", String.valueOf(seller.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").isEmpty());

        mockMvc.perform(get("/api/v1/admin/users")
                .header("Authorization", "Bearer " + adminToken)
                .param("includeDeleted", "true")
                .param("keyword", String.valueOf(customer.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", hasItem(customer.getId().intValue())));

        // Original email can now be registered again
        mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", originalEmail,
                    "password", "ReRegistered123!",
                    "fullName", "New Owner"
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.email").value(originalEmail));
    }

    @Test
    void adminCannotLockOrDeleteSelfOrLastActiveAdmin() throws Exception {
        mockMvc.perform(patch("/api/v1/admin/users/{id}/lock", admin.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("CANNOT_LOCK_SELF"));

        mockMvc.perform(delete("/api/v1/admin/users/{id}", admin.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("CANNOT_DELETE_SELF"));

        // Verify last-active-admin guard by temporarily marking other active admins INACTIVE
        List<Long> otherActiveAdminIds = userRepository.findAll().stream()
            .filter(u -> !u.getId().equals(admin.getId())
                && u.getDeletedAt() == null
                && u.getStatus() == UserStatus.ACTIVE
                && userRoleRepository.findWithRoleByUserId(u.getId()).stream()
                    .anyMatch(ur -> "ADMIN".equals(ur.getRole().getName())))
            .map(User::getId)
            .toList();

        try {
            for (Long otherId : otherActiveAdminIds) {
                User other = userRepository.findById(otherId).orElseThrow();
                other.setStatus(UserStatus.INACTIVE);
                userRepository.saveAndFlush(other);
            }

            assertThatThrownBy(() -> adminUserService.lockUser(999999L, admin.getId()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("CANNOT_LOCK_LAST_ADMIN");

            assertThatThrownBy(() -> adminUserService.softDeleteUser(999999L, admin.getId()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo("CANNOT_DELETE_LAST_ADMIN");
        } finally {
            for (Long otherId : otherActiveAdminIds) {
                User other = userRepository.findById(otherId).orElseThrow();
                other.setStatus(UserStatus.ACTIVE);
                userRepository.saveAndFlush(other);
            }
        }
    }

    @Test
    void lockingAndSoftDeletingSellerSuspendsPublicStoreAndProductsWithoutMutatingTheirStatus() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("Suspend Test Shop " + suffix)
            .slug("suspend-test-shop-" + suffix)
            .status(StoreStatus.ACTIVE)
            .build());

        Category category = categoryRepository.saveAndFlush(Category.builder()
            .name("Cat " + suffix)
            .slug("cat-" + suffix)
            .status(CategoryStatus.ACTIVE)
            .build());

        Product activeProduct = createProductWithVariant(store, category, "Active Prod " + suffix, ProductStatus.ACTIVE, "SKU-ACT-" + suffix);
        Product inactiveProduct = createProductWithVariant(store, category, "Inactive Prod " + suffix, ProductStatus.INACTIVE, "SKU-INACT-" + suffix);

        // Visible before lock
        mockMvc.perform(get("/api/v1/stores/{id}", store.getId()))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/{id}", activeProduct.getId()))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/search").param("storeId", String.valueOf(store.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", hasItem(activeProduct.getId().intValue())))
            .andExpect(jsonPath("$.data.content[*].id", not(hasItem(inactiveProduct.getId().intValue()))));

        // Lock seller
        mockMvc.perform(patch("/api/v1/admin/users/{id}/lock", seller.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("LOCKED"));

        // Public endpoints must hide suspended seller's store, products, and store reviews
        mockMvc.perform(get("/api/v1/stores/{id}", store.getId()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/stores/{id}/reviews/summary", store.getId()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/products/{id}", activeProduct.getId()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/products/search").param("storeId", String.valueOf(store.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").isEmpty());

        // Store and product own statuses were NOT overwritten
        assertThat(storeRepository.findById(store.getId()).orElseThrow().getStatus()).isEqualTo(StoreStatus.ACTIVE);
        assertThat(productRepository.findById(activeProduct.getId()).orElseThrow().getStatus()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(productRepository.findById(inactiveProduct.getId()).orElseThrow().getStatus()).isEqualTo(ProductStatus.INACTIVE);

        // Unlock seller -> only activeProduct reappears; inactiveProduct stays hidden
        mockMvc.perform(patch("/api/v1/admin/users/{id}/unlock", seller.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/stores/{id}", store.getId()))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/{id}", activeProduct.getId()))
            .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/products/search").param("storeId", String.valueOf(store.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", hasItem(activeProduct.getId().intValue())))
            .andExpect(jsonPath("$.data.content[*].id", not(hasItem(inactiveProduct.getId().intValue()))));

        // Soft delete seller -> hidden again
        mockMvc.perform(delete("/api/v1/admin/users/{id}", seller.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/stores/{id}", store.getId()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/products/{id}", activeProduct.getId()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/products/search").param("storeId", String.valueOf(store.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").isEmpty());
    }

    @Test
    void softDeleteUserCleansUpR2AvatarPreservesProtectedAndOtherEntityMediaAndHandlesExternalOrEmptyAvatar() throws Exception {
        ZoneId appZone = ZoneId.of("Asia/Ho_Chi_Minh");

        // 1. User with normal R2 USER_AVATAR + an unrelated SOCIAL_POST media
        User userWithR2Avatar = createUserWithRole("avatar-r2-" + UUID.randomUUID() + "@smartshop.local", "R2 Avatar User", "CUSTOMER");
        MediaFile r2Avatar = createUserImageMedia(userWithR2Avatar, MediaPurpose.USER_AVATAR, MediaStatus.PENDING_ATTACH, false);
        mediaLinkService.attachMedia(
            userWithR2Avatar.getId(),
            MediaEntityType.USER,
            userWithR2Avatar.getId(),
            List.of(new MediaAttachItem(r2Avatar.getId(), 0))
        );
        userWithR2Avatar.setAvatarUrl("https://cdn.smartshop.test/" + r2Avatar.getStorageKey());
        userRepository.saveAndFlush(userWithR2Avatar);

        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(userWithR2Avatar)
            .content("Post whose media must remain untouched on user soft-delete")
            .status(SocialPostStatus.PUBLISHED)
            .build());
        MediaFile postMedia = createUserImageMedia(userWithR2Avatar, MediaPurpose.SOCIAL_POST, MediaStatus.PENDING_ATTACH, false);
        mediaLinkService.attachMedia(
            userWithR2Avatar.getId(),
            MediaEntityType.SOCIAL_POST,
            post.getId(),
            List.of(new MediaAttachItem(postMedia.getId(), 0))
        );

        LocalDateTime beforeDelete = LocalDateTime.now(appZone);
        mockMvc.perform(delete("/api/v1/admin/users/{id}", userWithR2Avatar.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.deleted").value(true))
            .andExpect(jsonPath("$.data.avatarUrl").isEmpty());

        User deletedR2User = userRepository.findById(userWithR2Avatar.getId()).orElseThrow();
        assertThat(deletedR2User.getAvatarUrl()).isNull();
        assertThat(deletedR2User.getDeletedAt()).isNotNull();
        assertThat(deletedR2User.getStatus()).isEqualTo(UserStatus.INACTIVE);
        assertThat(mediaLinkRepository.existsByMediaId(r2Avatar.getId())).isFalse();
        assertThat(mediaFileRepository.findById(r2Avatar.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);

        MediaDeleteOutbox outbox = outboxRepository.findByMediaId(r2Avatar.getId()).orElseThrow();
        assertThat(outbox.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
        assertThat(outbox.getNextRetryAt()).isAfter(beforeDelete.plusMinutes(55));

        // Other entity media (SOCIAL_POST) must remain untouched
        assertThat(mediaLinkRepository.existsByMediaId(postMedia.getId())).isTrue();
        assertThat(mediaFileRepository.findById(postMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(postMedia.getId())).isFalse();

        // 2. User with snapshot-protected R2 avatar -> RETAINED without outbox
        User userWithProtectedAvatar = createUserWithRole("avatar-prot-" + UUID.randomUUID() + "@smartshop.local", "Protected Avatar User", "CUSTOMER");
        MediaFile protectedAvatar = createUserImageMedia(userWithProtectedAvatar, MediaPurpose.USER_AVATAR, MediaStatus.PENDING_ATTACH, true);
        mediaLinkService.attachMedia(
            userWithProtectedAvatar.getId(),
            MediaEntityType.USER,
            userWithProtectedAvatar.getId(),
            List.of(new MediaAttachItem(protectedAvatar.getId(), 0))
        );
        userWithProtectedAvatar.setAvatarUrl("https://cdn.smartshop.test/" + protectedAvatar.getStorageKey());
        userRepository.saveAndFlush(userWithProtectedAvatar);

        mockMvc.perform(delete("/api/v1/admin/users/{id}", userWithProtectedAvatar.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.avatarUrl").isEmpty());

        assertThat(userRepository.findById(userWithProtectedAvatar.getId()).orElseThrow().getAvatarUrl()).isNull();
        assertThat(mediaLinkRepository.existsByMediaId(protectedAvatar.getId())).isFalse();
        assertThat(mediaFileRepository.findById(protectedAvatar.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.RETAINED);
        assertThat(outboxRepository.existsByMediaId(protectedAvatar.getId())).isFalse();

        // 3. User with external/Google avatar URL (no MediaFile/MediaLink) -> cleared safely without fake outbox
        User userWithExternalAvatar = createUserWithRole("avatar-ext-" + UUID.randomUUID() + "@smartshop.local", "External Avatar User", "CUSTOMER");
        userWithExternalAvatar.setAvatarUrl("https://lh3.googleusercontent.com/a/external-avatar");
        userRepository.saveAndFlush(userWithExternalAvatar);

        mockMvc.perform(delete("/api/v1/admin/users/{id}", userWithExternalAvatar.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.avatarUrl").isEmpty());

        assertThat(userRepository.findById(userWithExternalAvatar.getId()).orElseThrow().getAvatarUrl()).isNull();

        // 4. User without avatar -> normal soft-delete
        User userWithoutAvatar = createUserWithRole("avatar-none-" + UUID.randomUUID() + "@smartshop.local", "No Avatar User", "CUSTOMER");
        mockMvc.perform(delete("/api/v1/admin/users/{id}", userWithoutAvatar.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.deleted").value(true));

        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void softDeleteUserRollsBackCompletelyWhenCascadeDetachFails() {
        User target = createUserWithRole("avatar-rb-" + UUID.randomUUID() + "@smartshop.local", "Rollback User", "CUSTOMER");
        MediaFile avatar = createUserImageMedia(target, MediaPurpose.USER_AVATAR, MediaStatus.PENDING_ATTACH, false);
        mediaLinkService.attachMedia(
            target.getId(),
            MediaEntityType.USER,
            target.getId(),
            List.of(new MediaAttachItem(avatar.getId(), 0))
        );
        String avatarUrl = "https://cdn.smartshop.test/" + avatar.getStorageKey();
        target.setAvatarUrl(avatarUrl);
        userRepository.saveAndFlush(target);

        String originalEmail = target.getEmail();
        Integer originalTokenVersion = target.getTokenVersion();

        doThrow(new DataAccessResourceFailureException("Simulated cascade detach failure"))
            .when(mediaLinkService)
            .detachAllMediaForCascadeCleanup(MediaEntityType.USER, List.of(target.getId()));

        try {
            assertThatThrownBy(() -> adminUserService.softDeleteUser(admin.getId(), target.getId()))
                .isInstanceOf(DataAccessResourceFailureException.class);
        } finally {
            reset(mediaLinkService);
        }

        User reloaded = userRepository.findById(target.getId()).orElseThrow();
        assertThat(reloaded.getEmail()).isEqualTo(originalEmail);
        assertThat(reloaded.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(reloaded.getDeletedAt()).isNull();
        assertThat(reloaded.getTokenVersion()).isEqualTo(originalTokenVersion);
        assertThat(reloaded.getAvatarUrl()).isEqualTo(avatarUrl);
        assertThat(mediaLinkRepository.existsByMediaId(avatar.getId())).isTrue();
        assertThat(mediaFileRepository.findById(avatar.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(avatar.getId())).isFalse();
    }

    private MediaFile createUserImageMedia(
        User owner,
        MediaPurpose purpose,
        MediaStatus status,
        boolean snapshotProtected
    ) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(com.smartshop.modules.media.entity.MediaType.IMAGE)
            .mimeType("image/webp")
            .originalFilename("avatar.webp")
            .storageKey("public/" + purpose.name().toLowerCase().replace('_', '-') + "/" + UUID.randomUUID() + ".webp")
            .sizeBytes(1024L)
            .checksumSha256("abc123")
            .snapshotProtected(snapshotProtected)
            .status(status)
            .expiresAt(status == MediaStatus.ATTACHED ? null : LocalDateTime.now().plusHours(24))
            .build());
    }

    private User createUserWithRole(String email, String fullName, String roleName) {
        User user = userRepository.saveAndFlush(User.builder()
            .email(email)
            .passwordHash(passwordEncoder.encode(INITIAL_PASSWORD))
            .fullName(fullName)
            .status(UserStatus.ACTIVE)
            .emailVerified(Boolean.TRUE)
            .tokenVersion(0)
            .build());
        Role role = roleRepository.findByName(roleName).orElseThrow();
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private Product createProductWithVariant(
        Store store,
        Category category,
        String name,
        ProductStatus productStatus,
        String sku
    ) {
        Product product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(category)
            .name(name)
            .slug(name.toLowerCase().replace(" ", "-"))
            .status(productStatus)
            .build());
        variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .variantName("Default")
            .sku(sku)
            .price(new BigDecimal("199000.00"))
            .stockQuantity(10)
            .isDefault(Boolean.TRUE)
            .status(VariantStatus.ACTIVE)
            .build());
        return product;
    }
}
