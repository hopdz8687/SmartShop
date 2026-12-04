package com.smartshop.modules.social;

import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.repository.SocialPostReactionRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SocialReactionIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private SocialPostRepository socialPostRepository;
    @Autowired private SocialPostReactionRepository reactionRepository;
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
            reactionRepository.deleteAllInBatch(
                reactionRepository.findAll().stream()
                    .filter(r -> createdPostIds.contains(r.getPost().getId()))
                    .toList()
            );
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

    private User createUser(String roleName, String fullName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email("social03-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .phone("096" + String.valueOf(System.nanoTime()).substring(0, 7))
            .status(UserStatus.ACTIVE)
            .emailVerified(true)
            .build());
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        createdUserIds.add(user.getId());
        return user;
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    private SocialPost createPost(User author, SocialPostStatus status, String content) {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content(content)
            .status(status)
            .build());
        createdPostIds.add(post.getId());
        return post;
    }

    @Test
    void createChangeIdempotencyAndDeleteReaction() throws Exception {
        User author = createUser("CUSTOMER", "Author");
        User u1 = createUser("CUSTOMER", "Reactor 1");
        User u2 = createUser("SELLER", "Reactor 2");
        String t1 = tokenFor(u1, "CUSTOMER");
        String t2 = tokenFor(u2, "SELLER");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED, "Reaction test post");

        // A. u1 creates LIKE -> 1 row, reactionCount = 1
        mockMvc.perform(put("/api/v1/social/posts/" + post.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.postId").value(post.getId()))
            .andExpect(jsonPath("$.data.myReaction").value("LIKE"))
            .andExpect(jsonPath("$.data.reactionCount").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.LIKE").value(1));

        // C. PUT same LIKE again -> idempotent, reactionCount stays 1
        mockMvc.perform(put("/api/v1/social/posts/" + post.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.reactionCount").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.LIKE").value(1));

        // B. Change LIKE -> LOVE -> HAHA: still 1 row, reactionCount = 1
        mockMvc.perform(put("/api/v1/social/posts/" + post.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LOVE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.myReaction").value("LOVE"))
            .andExpect(jsonPath("$.data.reactionCount").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.LOVE").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.LIKE").doesNotExist());

        mockMvc.perform(put("/api/v1/social/posts/" + post.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"HAHA\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.myReaction").value("HAHA"))
            .andExpect(jsonPath("$.data.reactionCount").value(1));

        // D. Multiple users: u2 creates LOVE -> 2 rows, reactionCount = 2
        mockMvc.perform(put("/api/v1/social/posts/" + post.getId() + "/reaction")
                .header("Authorization", "Bearer " + t2)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LOVE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.myReaction").value("LOVE"))
            .andExpect(jsonPath("$.data.reactionCount").value(2))
            .andExpect(jsonPath("$.data.reactionBreakdown.HAHA").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.LOVE").value(1));

        // C. DELETE u1 reaction twice -> idempotent, reactionCount drops 2 -> 1 -> 1
        mockMvc.perform(delete("/api/v1/social/posts/" + post.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.myReaction").doesNotExist())
            .andExpect(jsonPath("$.data.reactionCount").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.LOVE").value(1));

        mockMvc.perform(delete("/api/v1/social/posts/" + post.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.myReaction").doesNotExist())
            .andExpect(jsonPath("$.data.reactionCount").value(1));
    }

    @Test
    void authPostStatusValidationAndHydrationAcrossEndpoints() throws Exception {
        User author = createUser("CUSTOMER", "Post Author");
        User seller = createUser("SELLER", "Seller Reactor");
        User admin = createUser("ADMIN", "Admin Reactor");
        User bystander = createUser("CUSTOMER", "Bystander");

        String tAuthor = tokenFor(author, "CUSTOMER");
        String tSeller = tokenFor(seller, "SELLER");
        String tAdmin = tokenFor(admin, "ADMIN");
        String tBystander = tokenFor(bystander, "CUSTOMER");

        SocialPost published = createPost(author, SocialPostStatus.PUBLISHED, "Public post");
        SocialPost hidden = createPost(author, SocialPostStatus.HIDDEN, "Hidden post");
        SocialPost deleted = createPost(author, SocialPostStatus.DELETED, "Deleted post");

        // E. Guest -> 401
        mockMvc.perform(put("/api/v1/social/posts/" + published.getId() + "/reaction")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/social/posts/" + published.getId() + "/reaction"))
            .andExpect(status().isUnauthorized());

        // E. HIDDEN, DELETED, missing -> 404 POST_NOT_FOUND
        for (Long badPostId : List.of(hidden.getId(), deleted.getId(), 999999999L)) {
            mockMvc.perform(put("/api/v1/social/posts/" + badPostId + "/reaction")
                    .header("Authorization", "Bearer " + tSeller)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reactionType\":\"LIKE\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));
        }

        // F. Validation: missing & invalid reactionType -> 400, no row/counter change
        mockMvc.perform(put("/api/v1/social/posts/" + published.getId() + "/reaction")
                .header("Authorization", "Bearer " + tSeller)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REACTION_TYPE"));

        mockMvc.perform(put("/api/v1/social/posts/" + published.getId() + "/reaction")
                .header("Authorization", "Bearer " + tSeller)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"UNKNOWN_EMOJI\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REACTION_TYPE"));

        assertThat(socialPostRepository.findById(published.getId()).orElseThrow().getReactionCount()).isZero();

        // SELLER (WOW) and ADMIN (SAD) react
        mockMvc.perform(put("/api/v1/social/posts/" + published.getId() + "/reaction")
                .header("Authorization", "Bearer " + tSeller)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"WOW\"}"))
            .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/social/posts/" + published.getId() + "/reaction")
                .header("Authorization", "Bearer " + tAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"SAD\"}"))
            .andExpect(status().isOk());

        // H. Hydration: Guest -> myReaction = null
        mockMvc.perform(get("/api/v1/social/posts/" + published.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.reactionCount").value(2))
            .andExpect(jsonPath("$.data.reactionBreakdown.WOW").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.SAD").value(1))
            .andExpect(jsonPath("$.data.myReaction").doesNotExist());

        // Bystander -> myReaction = null
        mockMvc.perform(get("/api/v1/social/feed?page=0&size=10")
                .header("Authorization", "Bearer " + tBystander))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[?(@.id==" + published.getId() + ")].myReaction").value(org.hamcrest.Matchers.contains((Object) null)));

        // Seller -> myReaction = WOW on Detail & Feed
        mockMvc.perform(get("/api/v1/social/posts/" + published.getId())
                .header("Authorization", "Bearer " + tSeller))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.myReaction").value("WOW"))
            .andExpect(jsonPath("$.data.reactionCount").value(2));

        mockMvc.perform(get("/api/v1/social/feed?page=0&size=10")
                .header("Authorization", "Bearer " + tSeller))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[?(@.id==" + published.getId() + ")].myReaction").value("WOW"));

        // Author reacted ANGRY -> visible on /posts/me
        mockMvc.perform(put("/api/v1/social/posts/" + published.getId() + "/reaction")
                .header("Authorization", "Bearer " + tAuthor)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"ANGRY\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/social/posts/me?page=0&size=10")
                .header("Authorization", "Bearer " + tAuthor))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[?(@.id==" + published.getId() + ")].myReaction").value("ANGRY"))
            .andExpect(jsonPath("$.data.content[?(@.id==" + published.getId() + ")].reactionCount").value(3));
    }

    @Test
    void concurrentPutReactionSameUserSamePostProducesSingleRowAndAccurateCounter() throws Exception {
        User author = createUser("CUSTOMER", "Conc Author");
        User reactor = createUser("CUSTOMER", "Conc Reactor");
        String token = tokenFor(reactor, "CUSTOMER");
        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED, "Concurrency reaction post");

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);

        Callable<MvcResult> task = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(put("/api/v1/social/posts/" + post.getId() + "/reaction")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reactionType\":\"LIKE\"}"))
                .andReturn();
        };

        Future<MvcResult> f1 = pool.submit(task);
        Future<MvcResult> f2 = pool.submit(task);
        ready.await();
        start.countDown();

        MvcResult r1 = f1.get();
        MvcResult r2 = f2.get();
        pool.shutdown();

        assertThat(r1.getResponse().getStatus()).isEqualTo(200);
        assertThat(r2.getResponse().getStatus()).isEqualTo(200);

        Integer rowCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_post_reactions WHERE post_id = ? AND user_id = ?",
            Integer.class,
            post.getId(),
            reactor.getId()
        );
        assertThat(rowCount).isEqualTo(1);
        assertThat(socialPostRepository.findById(post.getId()).orElseThrow().getReactionCount()).isEqualTo(1);
    }
}
