package com.smartshop.modules.profile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartshop.modules.profile.entity.UserFollow;
import com.smartshop.modules.profile.repository.UserFollowRepository;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import com.smartshop.modules.video.entity.Video;
import com.smartshop.modules.video.repository.VideoRepository;
import com.smartshop.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class PublicProfileIntegrationTest {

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
    private SocialPostRepository socialPostRepository;

    @Autowired
    private VideoRepository videoRepository;

    @Autowired
    private UserFollowRepository userFollowRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    private User createCustomer(String suffix, UserStatus status, LocalDateTime deletedAt) {
        User user = userRepository.save(User.builder()
            .email("profile_" + suffix + "_" + UUID.randomUUID().toString().substring(0, 6) + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvalue123456789012345678901234567890123456")
            .fullName("User " + suffix)
            .username("u_" + suffix + "_" + UUID.randomUUID().toString().substring(0, 6))
            .phone("0901234567")
            .avatarUrl("https://cdn.smartshop.local/avatar-" + suffix + ".jpg")
            .bio("Bio for " + suffix)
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

    private String tokenFor(User user) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of("CUSTOMER"), user.getTokenVersion());
    }

    @Test
    void guestCanViewPublicProfileWithAccurateCountsAndNoPii() throws Exception {
        User target = createCustomer("target", UserStatus.ACTIVE, null);
        User follower = createCustomer("follower", UserStatus.ACTIVE, null);
        User followed = createCustomer("followed", UserStatus.ACTIVE, null);

        socialPostRepository.save(SocialPost.builder()
            .authorUser(target)
            .content("Published post")
            .status(SocialPostStatus.PUBLISHED)
            .build());
        socialPostRepository.save(SocialPost.builder()
            .authorUser(target)
            .content("Hidden post")
            .status(SocialPostStatus.HIDDEN)
            .build());
        socialPostRepository.save(SocialPost.builder()
            .authorUser(target)
            .content("Deleted post")
            .status(SocialPostStatus.DELETED)
            .deletedAt(LocalDateTime.now())
            .build());

        videoRepository.save(Video.builder()
            .user(target)
            .caption("First video")
            .build());

        userFollowRepository.save(UserFollow.builder()
            .followerUser(follower)
            .followingUser(target)
            .build());
        userFollowRepository.save(UserFollow.builder()
            .followerUser(target)
            .followingUser(followed)
            .build());

        mockMvc.perform(get("/api/v1/users/{userId}/profile", target.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.id").value(target.getId()))
            .andExpect(jsonPath("$.data.fullName").value(target.getFullName()))
            .andExpect(jsonPath("$.data.username").value(target.getUsername()))
            .andExpect(jsonPath("$.data.avatarUrl").value(target.getAvatarUrl()))
            .andExpect(jsonPath("$.data.bio").value(target.getBio()))
            .andExpect(jsonPath("$.data.postCount").value(1))
            .andExpect(jsonPath("$.data.videoCount").value(1))
            .andExpect(jsonPath("$.data.followerCount").value(1))
            .andExpect(jsonPath("$.data.followingCount").value(1))
            .andExpect(jsonPath("$.data.followingByMe").value(false))
            .andExpect(jsonPath("$.data.isOwnProfile").value(false))
            .andExpect(jsonPath("$.data.canMessage").value(false))
            .andExpect(jsonPath("$.data.email").doesNotExist())
            .andExpect(jsonPath("$.data.phone").doesNotExist())
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.data.tokenVersion").doesNotExist())
            .andExpect(jsonPath("$.data.emailVerified").doesNotExist());
    }

    @Test
    void authenticatedViewerSeesFollowingAndOwnProfileFlagsAndMeStillWorks() throws Exception {
        User target = createCustomer("target2", UserStatus.ACTIVE, null);
        User viewer = createCustomer("viewer2", UserStatus.ACTIVE, null);

        userFollowRepository.save(UserFollow.builder()
            .followerUser(viewer)
            .followingUser(target)
            .build());

        // Viewing another user's profile when following
        mockMvc.perform(get("/api/v1/users/{userId}/profile", target.getId())
                .header("Authorization", "Bearer " + tokenFor(viewer)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followingByMe").value(true))
            .andExpect(jsonPath("$.data.isOwnProfile").value(false))
            .andExpect(jsonPath("$.data.canMessage").value(true));

        // Viewing own profile
        mockMvc.perform(get("/api/v1/users/{userId}/profile", viewer.getId())
                .header("Authorization", "Bearer " + tokenFor(viewer)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.followingByMe").value(false))
            .andExpect(jsonPath("$.data.isOwnProfile").value(true))
            .andExpect(jsonPath("$.data.canMessage").value(false));

        // /api/v1/users/me remains unaffected
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenFor(viewer)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(viewer.getId()))
            .andExpect(jsonPath("$.data.email").value(viewer.getEmail()))
            .andExpect(jsonPath("$.data.username").value(viewer.getUsername()));
    }

    @Test
    void nonExistentLockedInactiveAndSoftDeletedUsersReturnNotFound() throws Exception {
        User lockedUser = createCustomer("locked", UserStatus.LOCKED, null);
        User inactiveUser = createCustomer("inactive", UserStatus.INACTIVE, null);
        User deletedUser = createCustomer("deleted", UserStatus.ACTIVE, LocalDateTime.now());

        mockMvc.perform(get("/api/v1/users/{userId}/profile", 999999999L))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/users/{userId}/profile", lockedUser.getId()))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/users/{userId}/profile", inactiveUser.getId()))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/users/{userId}/profile", deletedUser.getId()))
            .andExpect(status().isNotFound());
    }

    @Test
    void invalidOrRevokedJwtDoesNotBlockPublicProfileAccess() throws Exception {
        User target = createCustomer("public_jwt", UserStatus.ACTIVE, null);
        User viewer = createCustomer("revoked_jwt", UserStatus.ACTIVE, null);
        String staleToken = jwtService.generateToken(
            viewer.getId(),
            viewer.getEmail(),
            List.of("CUSTOMER"),
            viewer.getTokenVersion() + 1
        );

        // Malformed JWT
        mockMvc.perform(get("/api/v1/users/{userId}/profile", target.getId())
                .header("Authorization", "Bearer not-a-valid-jwt"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(target.getId()))
            .andExpect(jsonPath("$.data.followingByMe").value(false))
            .andExpect(jsonPath("$.data.isOwnProfile").value(false))
            .andExpect(jsonPath("$.data.canMessage").value(false));

        // Revoked / mismatched tokenVersion JWT
        mockMvc.perform(get("/api/v1/users/{userId}/profile", target.getId())
                .header("Authorization", "Bearer " + staleToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(target.getId()))
            .andExpect(jsonPath("$.data.followingByMe").value(false))
            .andExpect(jsonPath("$.data.isOwnProfile").value(false))
            .andExpect(jsonPath("$.data.canMessage").value(false));
    }

    @Test
    void registerAssignsUniqueNonEmailDefaultUsernames() throws Exception {
        String email1 = "reg_prof1_" + UUID.randomUUID().toString().substring(0, 6) + "@smartshop.local";
        String email2 = "reg_prof2_" + UUID.randomUUID().toString().substring(0, 6) + "@smartshop.local";

        MvcResult res1 = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", email1,
                    "password", "Password123!",
                    "fullName", "Register One"
                ))))
            .andExpect(status().isCreated())
            .andReturn();

        MvcResult res2 = mockMvc.perform(post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", email2,
                    "password", "Password123!",
                    "fullName", "Register Two"
                ))))
            .andExpect(status().isCreated())
            .andReturn();

        JsonNode data1 = objectMapper.readTree(res1.getResponse().getContentAsString()).path("data");
        JsonNode data2 = objectMapper.readTree(res2.getResponse().getContentAsString()).path("data");

        String username1 = data1.path("username").asText();
        String username2 = data2.path("username").asText();

        assertThat(username1).matches("^user_[a-f0-9]{10}$");
        assertThat(username2).matches("^user_[a-f0-9]{10}$");
        assertThat(username1).isNotEqualTo(username2);
        assertThat(username1).doesNotContain("reg_prof1");
        assertThat(username2).doesNotContain("reg_prof2");
    }
}
