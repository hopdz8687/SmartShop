package com.smartshop.modules.profile;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class PublicProfileStoreIntegrationTest {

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

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    private User createUser(String suffix, String roleName, UserStatus status, LocalDateTime deletedAt) {
        String uid = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        User user = userRepository.save(User.builder()
            .email("prof_store_" + suffix + "_" + uid + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvalue123456789012345678901234567890123456")
            .fullName("Store Owner " + suffix)
            .username("ps_" + suffix + "_" + uid)
            .status(status)
            .emailVerified(Boolean.TRUE)
            .deletedAt(deletedAt)
            .build());

        Role role = roleRepository.findByName(roleName)
            .orElseThrow(() -> new IllegalStateException(roleName + " role not seeded"));
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private Store createStore(User owner, StoreStatus status, LocalDateTime deletedAt) {
        String uid = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        return storeRepository.save(Store.builder()
            .user(owner)
            .storeName("SmartShop Official " + uid)
            .slug("smartshop-official-" + uid)
            .description("Chính hãng giá tốt")
            .logoUrl("https://cdn.smartshop.local/store-logo-" + uid + ".jpg")
            .contactEmail("private-seller@smartshop.local")
            .contactPhone("0909000111")
            .status(status)
            .deletedAt(deletedAt)
            .build());
    }

    private String tokenFor(User user, String roleName) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roleName), user.getTokenVersion());
    }

    @Test
    void activeStoreIsVisibleToGuestCustomerAndSellerWithoutPrivateContactFields() throws Exception {
        User seller = createUser("seller_active", "SELLER", UserStatus.ACTIVE, null);
        User customer = createUser("cust_viewer", "CUSTOMER", UserStatus.ACTIVE, null);
        Store store = createStore(seller, StoreStatus.ACTIVE, null);

        // Guest
        mockMvc.perform(get("/api/v1/users/{userId}/profile", seller.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.store.storeId").value(store.getId()))
            .andExpect(jsonPath("$.data.store.storeName").value(store.getStoreName()))
            .andExpect(jsonPath("$.data.store.slug").value(store.getSlug()))
            .andExpect(jsonPath("$.data.store.description").value(store.getDescription()))
            .andExpect(jsonPath("$.data.store.logoUrl").value(store.getLogoUrl()))
            .andExpect(jsonPath("$.data.store.status").value("ACTIVE"))
            .andExpect(jsonPath("$.data.store.contactEmail").doesNotExist())
            .andExpect(jsonPath("$.data.store.contactPhone").doesNotExist())
            .andExpect(jsonPath("$.data.store.userId").doesNotExist());

        // Customer viewer
        mockMvc.perform(get("/api/v1/users/{userId}/profile", seller.getId())
                .header("Authorization", "Bearer " + tokenFor(customer, "CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.store.storeId").value(store.getId()));

        // Seller viewing own profile
        mockMvc.perform(get("/api/v1/users/{userId}/profile", seller.getId())
                .header("Authorization", "Bearer " + tokenFor(seller, "SELLER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.isOwnProfile").value(true))
            .andExpect(jsonPath("$.data.store.storeId").value(store.getId()));
    }

    @Test
    void userWithoutStoreOrWithInactiveSuspendedDeletedStoreReturnsNullStore() throws Exception {
        User noStoreUser = createUser("no_store", "CUSTOMER", UserStatus.ACTIVE, null);
        User inactiveStoreOwner = createUser("inactive_s", "SELLER", UserStatus.ACTIVE, null);
        User suspendedStoreOwner = createUser("susp_s", "SELLER", UserStatus.ACTIVE, null);
        User deletedStoreOwner = createUser("del_s", "SELLER", UserStatus.ACTIVE, null);

        createStore(inactiveStoreOwner, StoreStatus.INACTIVE, null);
        createStore(suspendedStoreOwner, StoreStatus.SUSPENDED, null);
        createStore(deletedStoreOwner, StoreStatus.ACTIVE, LocalDateTime.now());

        mockMvc.perform(get("/api/v1/users/{userId}/profile", noStoreUser.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.store").doesNotExist());

        mockMvc.perform(get("/api/v1/users/{userId}/profile", inactiveStoreOwner.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.store").doesNotExist());

        mockMvc.perform(get("/api/v1/users/{userId}/profile", suspendedStoreOwner.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.store").doesNotExist());

        mockMvc.perform(get("/api/v1/users/{userId}/profile", deletedStoreOwner.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.store").doesNotExist());
    }

    @Test
    void lockedOrDeletedOwnerReturns404EvenIfStoreWasActive() throws Exception {
        User lockedOwner = createUser("locked_owner", "SELLER", UserStatus.LOCKED, null);
        User deletedOwner = createUser("del_owner", "SELLER", UserStatus.ACTIVE, LocalDateTime.now());

        createStore(lockedOwner, StoreStatus.ACTIVE, null);
        createStore(deletedOwner, StoreStatus.ACTIVE, null);

        mockMvc.perform(get("/api/v1/users/{userId}/profile", lockedOwner.getId()))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/users/{userId}/profile", deletedOwner.getId()))
            .andExpect(status().isNotFound());
    }
}
