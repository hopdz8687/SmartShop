package com.smartshop.modules.social;

import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.social.repository.SocialPostShareRepository;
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
import org.springframework.test.web.servlet.MockMvc;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SocialShareIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private SocialPostRepository socialPostRepository;
    @Autowired private SocialPostShareRepository socialPostShareRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;
    private final List<Long> createdPostIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    @AfterEach
    void tearDown() {
        if (!createdPostIds.isEmpty()) {
            for (Long postId : createdPostIds) {
                jdbcTemplate.update("DELETE FROM social_post_shares WHERE post_id = ?", postId);
            }
            socialPostRepository.deleteAllById(createdPostIds);
            createdPostIds.clear();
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

    private User createUser(String roleName, String fullName, UserStatus status, LocalDateTime deletedAt) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email("social05-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .status(status)
            .deletedAt(deletedAt)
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

    private SocialPost createPost(User author, SocialPostStatus status, LocalDateTime deletedAt) {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content("Social 05 post " + UUID.randomUUID())
            .status(status)
            .deletedAt(deletedAt)
            .build());
        createdPostIds.add(post.getId());
        return post;
    }

    @Test
    void happyPathRepeatAndMultiUserShares() throws Exception {
        User author = createUser("SELLER", "Post Author", UserStatus.ACTIVE, null);
        User customer = createUser("CUSTOMER", "Customer Sharer", UserStatus.ACTIVE, null);
        User admin = createUser("ADMIN", "Admin Sharer", UserStatus.ACTIVE, null);

        String customerToken = tokenFor(customer, "CUSTOMER");
        String authorToken = tokenFor(author, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED, null);
        String expectedSharePath = "/feed/posts/" + post.getId();

        // 1. Explicit INTERNAL_LINK
        mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", post.getId())
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"channel\":\"INTERNAL_LINK\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.postId").value(post.getId()))
            .andExpect(jsonPath("$.data.shareCount").value(1))
            .andExpect(jsonPath("$.data.sharePath").value(expectedSharePath));

        // 2. Same user shares same post a second time without request body -> default INTERNAL_LINK, no dedup
        mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", post.getId())
                .header("Authorization", customerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.shareCount").value(2))
            .andExpect(jsonPath("$.data.sharePath").value(expectedSharePath));

        // 3. Empty JSON object & null channel -> default INTERNAL_LINK
        mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.shareCount").value(3));

        mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", post.getId())
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"channel\":null}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.shareCount").value(4));

        assertThat(socialPostShareRepository.countByPostId(post.getId())).isEqualTo(4L);
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getShareCount)
            .isEqualTo(4);
        List<String> channels = jdbcTemplate.queryForList(
            "SELECT share_channel FROM social_post_shares WHERE post_id = ?",
            String.class,
            post.getId()
        );
        assertThat(channels).hasSize(4).containsOnly("INTERNAL_LINK");
    }

    @Test
    void validationAuthAndFailureRollback() throws Exception {
        User author = createUser("CUSTOMER", "Author", UserStatus.ACTIVE, null);
        User activeCustomer = createUser("CUSTOMER", "Active Customer", UserStatus.ACTIVE, null);
        User inactiveUser = createUser("CUSTOMER", "Inactive User", UserStatus.INACTIVE, null);
        User deletedUser = createUser("CUSTOMER", "Deleted User", UserStatus.ACTIVE, LocalDateTime.now());

        String activeToken = tokenFor(activeCustomer, "CUSTOMER");
        String inactiveToken = tokenFor(inactiveUser, "CUSTOMER");
        String deletedUserToken = tokenFor(deletedUser, "CUSTOMER");

        SocialPost publishedPost = createPost(author, SocialPostStatus.PUBLISHED, null);
        SocialPost hiddenPost = createPost(author, SocialPostStatus.HIDDEN, null);
        SocialPost deletedPost = createPost(author, SocialPostStatus.DELETED, LocalDateTime.now());
        SocialPost publishedButSoftDeleted = createPost(author, SocialPostStatus.PUBLISHED, LocalDateTime.now());

        // Guest -> 401
        mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", publishedPost.getId()))
            .andExpect(status().isUnauthorized());

        // Non-existent post -> 404 POST_NOT_FOUND
        mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", 999999999L)
                .header("Authorization", activeToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        // HIDDEN, DELETED, PUBLISHED+deletedAt != null -> 404 POST_NOT_FOUND
        for (SocialPost blockedPost : List.of(hiddenPost, deletedPost, publishedButSoftDeleted)) {
            mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", blockedPost.getId())
                    .header("Authorization", activeToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));
            assertThat(socialPostShareRepository.countByPostId(blockedPost.getId())).isZero();
            assertThat(socialPostRepository.findById(blockedPost.getId())).get()
                .extracting(SocialPost::getShareCount)
                .isEqualTo(0);
        }

        // Unsupported / blank channels -> 400 INVALID_SHARE_CHANNEL
        for (String badBody : List.of("{\"channel\":\"FACEBOOK\"}", "{\"channel\":\"\"}", "{\"channel\":\"   \"}")) {
            mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", publishedPost.getId())
                    .header("Authorization", activeToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(badBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_SHARE_CHANNEL"));
        }

        // Inactive or soft-deleted user cannot share
        mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", publishedPost.getId())
                .header("Authorization", inactiveToken))
            .andExpect(status().is4xxClientError());

        mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", publishedPost.getId())
                .header("Authorization", deletedUserToken))
            .andExpect(status().is4xxClientError());

        // Counter and share rows must remain 0 after all failed attempts
        assertThat(socialPostShareRepository.countByPostId(publishedPost.getId())).isZero();
        assertThat(socialPostRepository.findById(publishedPost.getId())).get()
            .extracting(SocialPost::getShareCount)
            .isEqualTo(0);
    }

    @Test
    void concurrentSharesSerializeWithoutLostUpdates() throws Exception {
        User author = createUser("SELLER", "Concurrent Author", UserStatus.ACTIVE, null);
        User sharer1 = createUser("CUSTOMER", "Sharer 1", UserStatus.ACTIVE, null);
        User sharer2 = createUser("CUSTOMER", "Sharer 2", UserStatus.ACTIVE, null);
        String token1 = tokenFor(sharer1, "CUSTOMER");
        String token2 = tokenFor(sharer2, "CUSTOMER");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED, null);

        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                String token = (i % 2 == 0) ? token1 : token2;
                tasks.add(() -> {
                    startLatch.await();
                    return mockMvc.perform(post("/api/v1/social/posts/{postId}/shares", post.getId())
                            .header("Authorization", token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"channel\":\"INTERNAL_LINK\"}"))
                        .andReturn().getResponse().getStatus();
                });
            }

            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                futures.add(pool.submit(task));
            }
            startLatch.countDown();

            int successCount = 0;
            for (Future<Integer> future : futures) {
                int status = future.get();
                assertThat(status).isEqualTo(200);
                successCount++;
            }

            assertThat(successCount).isEqualTo(threads);
        } finally {
            pool.shutdownNow();
        }

        assertThat(socialPostShareRepository.countByPostId(post.getId())).isEqualTo(threads);
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getShareCount)
            .isEqualTo(threads);
    }
}
