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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class UserFollowListIntegrationTest {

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

    private User createCustomer(String suffix, UserStatus status, LocalDateTime deletedAt) {
        String uid = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        User user = userRepository.save(User.builder()
            .email("flist_" + suffix + "_" + uid + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvalue123456789012345678901234567890123456")
            .fullName("List User " + suffix)
            .username("lu_" + suffix + "_" + uid)
            .phone("0909998887")
            .avatarUrl("https://cdn.smartshop.local/list-" + suffix + ".jpg")
            .status(status)
            .emailVerified(Boolean.TRUE)
            .deletedAt(deletedAt)
            .build());

        Role customerRole = roleRepository.findByName("CUSTOMER")
            .orElseThrow(() -> new IllegalStateException("CUSTOMER role not seeded"));
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(user.getId(), customerRole.getId()))
            .user(user)
            .role(customerRole)
            .build());
        return user;
    }

    private void linkFollow(User follower, User following, LocalDateTime createdAt) {
        userFollowRepository.save(UserFollow.builder()
            .followerUser(follower)
            .followingUser(following)
            .createdAt(createdAt)
            .build());
    }

    private String tokenFor(User user) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of("CUSTOMER"), user.getTokenVersion());
    }

    @Test
    void guestAndViewerSeeOrderedActiveFollowersAndFollowingWithAccurateViewerFlagsAndNoPii() throws Exception {
        User target = createCustomer("target", UserStatus.ACTIVE, null);
        User followerOld = createCustomer("f_old", UserStatus.ACTIVE, null);
        User followerNew = createCustomer("f_new", UserStatus.ACTIVE, null);
        User followerLocked = createCustomer("f_locked", UserStatus.LOCKED, null);
        User followerDeleted = createCustomer("f_deleted", UserStatus.ACTIVE, LocalDateTime.now());
        User followingTarget = createCustomer("following1", UserStatus.ACTIVE, null);
        User viewer = createCustomer("viewer", UserStatus.ACTIVE, null);

        LocalDateTime now = LocalDateTime.now();
        // Followers of target (followerOld, viewer, followerNew, plus locked & deleted which must be excluded)
        linkFollow(followerOld, target, now.minusMinutes(30));
        linkFollow(viewer, target, now.minusMinutes(20));
        linkFollow(followerNew, target, now.minusMinutes(10));
        linkFollow(followerLocked, target, now.minusMinutes(5));
        linkFollow(followerDeleted, target, now.minusMinutes(1));

        // Target is following followingTarget (and followerLocked which must be excluded)
        linkFollow(target, followingTarget, now.minusMinutes(15));
        linkFollow(target, followerLocked, now.minusMinutes(5));

        // Viewer follows followerNew (so followingByMe=true for followerNew, false for followerOld, isOwnProfile=true for viewer)
        linkFollow(viewer, followerNew, now.minusMinutes(2));

        // 1. Guest views followers -> newest active first, followingByMe=false, no PII
        mockMvc.perform(get("/api/v1/users/{userId}/followers", target.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.totalElements").value(3))
            .andExpect(jsonPath("$.data.content", hasSize(3)))
            .andExpect(jsonPath("$.data.content[0].id").value(followerNew.getId()))
            .andExpect(jsonPath("$.data.content[0].username").value(followerNew.getUsername()))
            .andExpect(jsonPath("$.data.content[0].followingByMe").value(false))
            .andExpect(jsonPath("$.data.content[0].isOwnProfile").value(false))
            .andExpect(jsonPath("$.data.content[0].email").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].phone").doesNotExist())
            .andExpect(jsonPath("$.data.content[1].id").value(viewer.getId()))
            .andExpect(jsonPath("$.data.content[2].id").value(followerOld.getId()));

        // 2. Authenticated viewer views followers -> followingByMe & isOwnProfile accurate per item
        mockMvc.perform(get("/api/v1/users/{userId}/followers", target.getId())
                .header("Authorization", "Bearer " + tokenFor(viewer)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(followerNew.getId()))
            .andExpect(jsonPath("$.data.content[0].followingByMe").value(true))
            .andExpect(jsonPath("$.data.content[0].isOwnProfile").value(false))
            .andExpect(jsonPath("$.data.content[1].id").value(viewer.getId()))
            .andExpect(jsonPath("$.data.content[1].followingByMe").value(false))
            .andExpect(jsonPath("$.data.content[1].isOwnProfile").value(true))
            .andExpect(jsonPath("$.data.content[2].id").value(followerOld.getId()))
            .andExpect(jsonPath("$.data.content[2].followingByMe").value(false));

        // 3. Guest views following -> distinct from followers, excludes locked user
        mockMvc.perform(get("/api/v1/users/{userId}/following", target.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content", hasSize(1)))
            .andExpect(jsonPath("$.data.content[0].id").value(followingTarget.getId()))
            .andExpect(jsonPath("$.data.content[0].followingByMe").value(false));

        // 4. Pagination & max size cap (size=2 on 3 followers)
        mockMvc.perform(get("/api/v1/users/{userId}/followers", target.getId())
                .param("page", "0")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content", hasSize(2)))
            .andExpect(jsonPath("$.data.last").value(false));

        mockMvc.perform(get("/api/v1/users/{userId}/followers", target.getId())
                .param("page", "1")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content", hasSize(1)))
            .andExpect(jsonPath("$.data.last").value(true));

        // Size > 50 is capped to 50
        mockMvc.perform(get("/api/v1/users/{userId}/followers", target.getId())
                .param("size", "100"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.size").value(50));
    }

    @Test
    void invalidTargetAndInvalidPaginationAndInvalidJwtBehaveCorrectly() throws Exception {
        User active = createCustomer("act", UserStatus.ACTIVE, null);
        User locked = createCustomer("lck", UserStatus.LOCKED, null);
        User deleted = createCustomer("del", UserStatus.ACTIVE, LocalDateTime.now());

        mockMvc.perform(get("/api/v1/users/{userId}/followers", 999999999L))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/users/{userId}/following", locked.getId()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/users/{userId}/followers", deleted.getId()))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/users/{userId}/followers", active.getId())
                .param("page", "-1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE"));

        mockMvc.perform(get("/api/v1/users/{userId}/following", active.getId())
                .param("size", "0"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));

        // Invalid JWT still allows public read as guest
        mockMvc.perform(get("/api/v1/users/{userId}/followers", active.getId())
                .header("Authorization", "Bearer invalid.jwt.token"))
            .andExpect(status().isOk());
    }
}
