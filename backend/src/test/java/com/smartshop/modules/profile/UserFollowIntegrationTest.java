package com.smartshop.modules.profile;

import com.smartshop.modules.profile.entity.UserFollow;
import com.smartshop.modules.profile.repository.UserFollowRepository;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class UserFollowIntegrationTest {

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
    private UserFollowRepository userFollowRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    private User createUserWithRole(String suffix, String roleName, UserStatus status, LocalDateTime deletedAt) {
        String uid = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        User user = userRepository.save(User.builder()
            .email("follow_" + suffix + "_" + uid + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvalue123456789012345678901234567890123456")
            .fullName("Follow User " + suffix)
            .username("fl_" + suffix + "_" + uid)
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

    private String tokenFor(User user, String roleName) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roleName), user.getTokenVersion());
    }

    @Test
    void customerSellerAndAdminCanFollowAndUnfollowIdempotentlyWithoutDuplicates() throws Exception {
        User target = createUserWithRole("target", "CUSTOMER", UserStatus.ACTIVE, null);
        User customer = createUserWithRole("cust", "CUSTOMER", UserStatus.ACTIVE, null);
        User seller = createUserWithRole("seller", "SELLER", UserStatus.ACTIVE, null);
        User admin = createUserWithRole("admin", "ADMIN", UserStatus.ACTIVE, null);

        // Customer follows target
        mockMvc.perform(post("/api/v1/users/{userId}/follow", target.getId())
                .header("Authorization", "Bearer " + tokenFor(customer, "CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.targetUserId").value(target.getId()))
            .andExpect(jsonPath("$.data.followingByMe").value(true))
            .andExpect(jsonPath("$.data.followerCount").value(1));

        // Repeat follow is idempotent and creates no duplicate row
        mockMvc.perform(post("/api/v1/users/{userId}/follow", target.getId())
                .header("Authorization", "Bearer " + tokenFor(customer, "CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followingByMe").value(true))
            .andExpect(jsonPath("$.data.followerCount").value(1));

        assertThat(userFollowRepository.countByFollowingUserId(target.getId())).isEqualTo(1L);

        // Seller and Admin can also follow
        mockMvc.perform(post("/api/v1/users/{userId}/follow", target.getId())
                .header("Authorization", "Bearer " + tokenFor(seller, "SELLER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followingByMe").value(true))
            .andExpect(jsonPath("$.data.followerCount").value(2));

        mockMvc.perform(post("/api/v1/users/{userId}/follow", target.getId())
                .header("Authorization", "Bearer " + tokenFor(admin, "ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followingByMe").value(true))
            .andExpect(jsonPath("$.data.followerCount").value(3));

        // Public Profile reflects followingByMe & followerCount
        mockMvc.perform(get("/api/v1/users/{userId}/profile", target.getId())
                .header("Authorization", "Bearer " + tokenFor(customer, "CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followingByMe").value(true))
            .andExpect(jsonPath("$.data.followerCount").value(3));

        // Customer unfollows -> only customer's relation is removed; seller & admin remain
        mockMvc.perform(delete("/api/v1/users/{userId}/follow", target.getId())
                .header("Authorization", "Bearer " + tokenFor(customer, "CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followingByMe").value(false))
            .andExpect(jsonPath("$.data.followerCount").value(2));

        assertThat(userFollowRepository.existsByFollowerUserIdAndFollowingUserId(customer.getId(), target.getId()))
            .isFalse();
        assertThat(userFollowRepository.existsByFollowerUserIdAndFollowingUserId(seller.getId(), target.getId()))
            .isTrue();
        assertThat(userFollowRepository.existsByFollowerUserIdAndFollowingUserId(admin.getId(), target.getId()))
            .isTrue();

        // Repeat unfollow is idempotent
        mockMvc.perform(delete("/api/v1/users/{userId}/follow", target.getId())
                .header("Authorization", "Bearer " + tokenFor(customer, "CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followingByMe").value(false))
            .andExpect(jsonPath("$.data.followerCount").value(2));

        // Public Profile reflects unfollowed state
        mockMvc.perform(get("/api/v1/users/{userId}/profile", target.getId())
                .header("Authorization", "Bearer " + tokenFor(customer, "CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followingByMe").value(false))
            .andExpect(jsonPath("$.data.followerCount").value(2));
    }

    @Test
    void guestSelfAndInvalidTargetRulesAreEnforced() throws Exception {
        User actor = createUserWithRole("actor", "CUSTOMER", UserStatus.ACTIVE, null);
        User other = createUserWithRole("other", "CUSTOMER", UserStatus.ACTIVE, null);
        User locked = createUserWithRole("locked", "CUSTOMER", UserStatus.LOCKED, null);
        User inactive = createUserWithRole("inactive", "CUSTOMER", UserStatus.INACTIVE, null);
        User deleted = createUserWithRole("deleted", "CUSTOMER", UserStatus.ACTIVE, LocalDateTime.now());

        userFollowRepository.save(UserFollow.builder()
            .followerUser(other)
            .followingUser(actor)
            .build());

        // Guest 401
        mockMvc.perform(post("/api/v1/users/{userId}/follow", other.getId()))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/users/{userId}/follow", other.getId()))
            .andExpect(status().isUnauthorized());

        // Self-follow & self-unfollow -> 409 CANNOT_FOLLOW_SELF
        mockMvc.perform(post("/api/v1/users/{userId}/follow", actor.getId())
                .header("Authorization", "Bearer " + tokenFor(actor, "CUSTOMER")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("CANNOT_FOLLOW_SELF"));

        mockMvc.perform(delete("/api/v1/users/{userId}/follow", actor.getId())
                .header("Authorization", "Bearer " + tokenFor(actor, "CUSTOMER")))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("CANNOT_FOLLOW_SELF"));

        // Unfollowing someone actor does not follow does not affect other's follow
        mockMvc.perform(delete("/api/v1/users/{userId}/follow", other.getId())
                .header("Authorization", "Bearer " + tokenFor(actor, "CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followingByMe").value(false));
        assertThat(userFollowRepository.existsByFollowerUserIdAndFollowingUserId(other.getId(), actor.getId()))
            .isTrue();

        // Missing / locked / inactive / deleted targets -> 404
        for (Long badTargetId : List.of(999999999L, locked.getId(), inactive.getId(), deleted.getId())) {
            mockMvc.perform(post("/api/v1/users/{userId}/follow", badTargetId)
                    .header("Authorization", "Bearer " + tokenFor(actor, "CUSTOMER")))
                .andExpect(status().isNotFound());
            mockMvc.perform(delete("/api/v1/users/{userId}/follow", badTargetId)
                    .header("Authorization", "Bearer " + tokenFor(actor, "CUSTOMER")))
                .andExpect(status().isNotFound());
        }
    }

    @Test
    void concurrentFollowRequestsDoNotFailOrCreateDuplicates() throws Exception {
        User actor = createUserWithRole("conc_actor", "CUSTOMER", UserStatus.ACTIVE, null);
        User target = createUserWithRole("conc_target", "CUSTOMER", UserStatus.ACTIVE, null);
        String token = tokenFor(actor, "CUSTOMER");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> tasks = List.of(0, 1).stream()
                .map(i -> (Callable<Integer>) () -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    MvcResult result = mockMvc.perform(post("/api/v1/users/{userId}/follow", target.getId())
                            .header("Authorization", "Bearer " + token))
                        .andReturn();
                    return result.getResponse().getStatus();
                })
                .toList();

            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                futures.add(pool.submit(task));
            }
            ready.await(5, TimeUnit.SECONDS);
            start.countDown();

            for (Future<Integer> future : futures) {
                assertThat(future.get(15, TimeUnit.SECONDS)).isEqualTo(200);
            }

            assertThat(userFollowRepository.countByFollowingUserId(target.getId())).isEqualTo(1L);
        } finally {
            pool.shutdownNow();
        }
    }
}
