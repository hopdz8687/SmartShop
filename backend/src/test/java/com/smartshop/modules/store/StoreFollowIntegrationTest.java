package com.smartshop.modules.store;

import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreFollowerRepository;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class StoreFollowIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private StoreFollowerRepository storeFollowerRepository;
    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;
    private final List<Long> createdStoreIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    @AfterEach
    void tearDown() {
        for (Long storeId : createdStoreIds) {
            jdbcTemplate.update("DELETE FROM store_followers WHERE store_id = ?", storeId);
            jdbcTemplate.update("DELETE FROM stores WHERE id = ?", storeId);
        }
        createdStoreIds.clear();

        for (Long userId : createdUserIds) {
            jdbcTemplate.update("DELETE FROM store_followers WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM user_roles WHERE user_id = ?", userId);
            jdbcTemplate.update("DELETE FROM users WHERE id = ?", userId);
        }
        createdUserIds.clear();
    }

    @Test
    void customerFollowUnfollowIdempotencyAndCountsAcrossMultipleUsersAndStores() throws Exception {
        User seller1 = createUser(List.of("SELLER"), UserStatus.ACTIVE);
        User seller2 = createUser(List.of("SELLER"), UserStatus.ACTIVE);
        Store store1 = createStore(seller1, StoreStatus.ACTIVE);
        Store store2 = createStore(seller2, StoreStatus.ACTIVE);

        User customer1 = createUser(List.of("CUSTOMER"), UserStatus.ACTIVE);
        User customer2 = createUser(List.of("CUSTOMER"), UserStatus.ACTIVE);
        String c1Token = "Bearer " + jwtService.generateToken(customer1.getId(), customer1.getEmail(), List.of("CUSTOMER"));
        String c2Token = "Bearer " + jwtService.generateToken(customer2.getId(), customer2.getEmail(), List.of("CUSTOMER"));

        // Guest can view initial followerCount = 0
        mockMvc.perform(get("/api/v1/stores/{storeId}/followers/count", store1.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followerCount").value(0));

        // 4. Unfollow when not following is safe & idempotent
        mockMvc.perform(delete("/api/v1/stores/{storeId}/follow", store1.getId())
                .header("Authorization", c1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.following").value(false))
            .andExpect(jsonPath("$.data.followerCount").value(0));

        // 1 & 8. Customer1 follows store1 -> count = 1
        mockMvc.perform(post("/api/v1/stores/{storeId}/follow", store1.getId())
                .header("Authorization", c1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.following").value(true))
            .andExpect(jsonPath("$.data.followerCount").value(1));

        // 2. Customer1 follows store1 again -> idempotent, no duplicate row, count stays 1
        mockMvc.perform(post("/api/v1/stores/{storeId}/follow", store1.getId())
                .header("Authorization", c1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.following").value(true))
            .andExpect(jsonPath("$.data.followerCount").value(1));
        assertThat(storeFollowerRepository.countByStoreId(store1.getId())).isEqualTo(1L);

        // 10. Customer2 also follows store1 -> count = 2
        mockMvc.perform(post("/api/v1/stores/{storeId}/follow", store1.getId())
                .header("Authorization", c2Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.following").value(true))
            .andExpect(jsonPath("$.data.followerCount").value(2));

        // 11. Customer1 follows store2 -> store2 count = 1, customer2 status on store2 = false
        mockMvc.perform(post("/api/v1/stores/{storeId}/follow", store2.getId())
                .header("Authorization", c1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.following").value(true))
            .andExpect(jsonPath("$.data.followerCount").value(1));

        mockMvc.perform(get("/api/v1/stores/{storeId}/follow/status", store2.getId())
                .header("Authorization", c2Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.following").value(false))
            .andExpect(jsonPath("$.data.followerCount").value(1));

        // 3 & 9. Customer1 unfollows store1 -> count = 1 (customer2 still follows)
        mockMvc.perform(delete("/api/v1/stores/{storeId}/follow", store1.getId())
                .header("Authorization", c1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.following").value(false))
            .andExpect(jsonPath("$.data.followerCount").value(1));

        // Store2 still followed by customer1
        mockMvc.perform(get("/api/v1/stores/{storeId}/follow/status", store2.getId())
                .header("Authorization", c1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.following").value(true))
            .andExpect(jsonPath("$.data.followerCount").value(1));
    }

    @Test
    void enforcesGuestSelfFollowAndStoreEligibilityRules() throws Exception {
        User dualOwner = createUser(List.of("CUSTOMER", "SELLER"), UserStatus.ACTIVE);
        Store ownStore = createStore(dualOwner, StoreStatus.ACTIVE);
        String dualOwnerCustomerToken = "Bearer " + jwtService.generateToken(
            dualOwner.getId(), dualOwner.getEmail(), List.of("CUSTOMER", "SELLER")
        );

        User sellerOnly = createUser(List.of("SELLER"), UserStatus.ACTIVE);
        Store suspendedStore = createStore(sellerOnly, StoreStatus.SUSPENDED);
        String sellerOnlyToken = "Bearer " + jwtService.generateToken(
            sellerOnly.getId(), sellerOnly.getEmail(), List.of("SELLER")
        );

        User customer = createUser(List.of("CUSTOMER"), UserStatus.ACTIVE);
        String customerToken = "Bearer " + jwtService.generateToken(
            customer.getId(), customer.getEmail(), List.of("CUSTOMER")
        );

        // 5. Guest cannot query status, follow, or unfollow
        mockMvc.perform(get("/api/v1/stores/{storeId}/follow/status", ownStore.getId()))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/stores/{storeId}/follow", ownStore.getId()))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/stores/{storeId}/follow", ownStore.getId()))
            .andExpect(status().isUnauthorized());

        // Seller-only cannot follow
        mockMvc.perform(post("/api/v1/stores/{storeId}/follow", ownStore.getId())
                .header("Authorization", sellerOnlyToken))
            .andExpect(status().isForbidden());

        // 6. Seller with CUSTOMER role cannot follow/unfollow their own store
        mockMvc.perform(post("/api/v1/stores/{storeId}/follow", ownStore.getId())
                .header("Authorization", dualOwnerCustomerToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("CANNOT_FOLLOW_OWN_STORE"));

        // 7. Cannot follow non-existent or suspended store
        mockMvc.perform(post("/api/v1/stores/{storeId}/follow", 9999999L)
                .header("Authorization", customerToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("STORE_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/stores/{storeId}/follow", suspendedStore.getId())
                .header("Authorization", customerToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("STORE_NOT_FOUND"));
    }

    private User createUser(List<String> roleNames, UserStatus status) {
        User user = userRepository.saveAndFlush(User.builder()
            .email("follow-" + UUID.randomUUID() + "@test.com")
            .passwordHash("encoded-pw")
            .fullName("Follow Tester")
            .status(status)
            .build());
        for (String roleName : roleNames) {
            Role role = roleRepository.findByName(roleName).orElseThrow();
            userRoleRepository.saveAndFlush(UserRole.builder()
                .id(new UserRoleId(user.getId(), role.getId()))
                .user(user)
                .role(role)
                .build());
        }
        createdUserIds.add(user.getId());
        return user;
    }

    private Store createStore(User owner, StoreStatus status) {
        String uid = UUID.randomUUID().toString().substring(0, 8);
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(owner)
            .storeName("Follow Shop " + uid)
            .slug("follow-shop-" + uid)
            .status(status)
            .build());
        createdStoreIds.add(store.getId());
        return store;
    }
}
