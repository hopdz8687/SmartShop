package com.smartshop.modules.social;

import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostReaction;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReactionType;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SocialRankedFeedIntegrationTest {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private SocialPostRepository socialPostRepository;
    @Autowired private SocialPostReactionRepository socialPostReactionRepository;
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
                jdbcTemplate.update("DELETE FROM social_post_reactions WHERE post_id = ?", postId);
                jdbcTemplate.update("DELETE FROM social_posts WHERE id = ?", postId);
            }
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
            .email("social08-" + UUID.randomUUID() + "@test.com")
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

    private SocialPost createControlledPost(
        User author,
        SocialPostStatus status,
        LocalDateTime createdAt,
        LocalDateTime deletedAt,
        int reactionCount,
        int commentCount,
        int shareCount
    ) {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content("Ranked test post " + UUID.randomUUID())
            .status(status)
            .reactionCount(reactionCount)
            .commentCount(commentCount)
            .shareCount(shareCount)
            .deletedAt(deletedAt)
            .build());
        jdbcTemplate.update(
            "UPDATE social_posts SET created_at = ? WHERE id = ?",
            Timestamp.valueOf(createdAt),
            post.getId()
        );
        createdPostIds.add(post.getId());
        return post;
    }

    private List<Long> extractIds(MvcResult result) throws Exception {
        JsonNode content = objectMapper.readTree(result.getResponse().getContentAsString())
            .path("data").path("content");
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : content) {
            ids.add(item.path("id").asLong());
        }
        return ids;
    }

    @Test
    void rankedFormulaTieBreakerWindowAndStatusFiltering() throws Exception {
        User author = createUser("SELLER", "Ranked Author");
        User viewer = createUser("CUSTOMER", "Viewer");
        String viewerToken = tokenFor(viewer, "CUSTOMER");

        LocalDateTime baseNow = LocalDateTime.now(APP_ZONE);

        // Post A: 10 hours old, high interaction: (1 + 10*1 + 5*2 + 4*1.5) / (10+2)^1.5 = 27 / 41.569 = 0.6495
        SocialPost highInteractionOlder = createControlledPost(
            author, SocialPostStatus.PUBLISHED, baseNow.minusHours(10), null, 10, 5, 4
        );

        // Post B: 1 hour old, 1 reaction: (1 + 1) / (1+2)^1.5 = 2 / 5.196 = 0.3849
        SocialPost newerLowInteraction = createControlledPost(
            author, SocialPostStatus.PUBLISHED, baseNow.minusHours(1), null, 1, 0, 0
        );

        // Post C: 20 hours old, 1 reaction: (1 + 1) / (20+2)^1.5 = 2 / 103.19 = 0.0194
        SocialPost olderLowInteraction = createControlledPost(
            author, SocialPostStatus.PUBLISHED, baseNow.minusHours(20), null, 1, 0, 0
        );

        // Tie-breaker pair at exact same timestamp and counters: higher id must rank first
        LocalDateTime tieTime = baseNow.minusHours(5);
        SocialPost tieLowerId = createControlledPost(
            author, SocialPostStatus.PUBLISHED, tieTime, null, 2, 0, 0
        );
        SocialPost tieHigherId = createControlledPost(
            author, SocialPostStatus.PUBLISHED, tieTime, null, 2, 0, 0
        );

        // Inside 30-day window (29 days old) vs outside 30-day window (31 days old, very high interactions)
        SocialPost insideWindow = createControlledPost(
            author, SocialPostStatus.PUBLISHED, baseNow.minusDays(29), null, 0, 0, 0
        );
        SocialPost outsideWindow = createControlledPost(
            author, SocialPostStatus.PUBLISHED, baseNow.minusDays(31), null, 500, 200, 100
        );

        // Non-eligible statuses (HIDDEN, DELETED, PUBLISHED with deletedAt != null)
        SocialPost hiddenPost = createControlledPost(
            author, SocialPostStatus.HIDDEN, baseNow.minusMinutes(5), null, 100, 100, 100
        );
        SocialPost deletedPost = createControlledPost(
            author, SocialPostStatus.DELETED, baseNow.minusMinutes(5), baseNow, 100, 100, 100
        );
        SocialPost softDeletedPublished = createControlledPost(
            author, SocialPostStatus.PUBLISHED, baseNow.minusMinutes(5), baseNow, 100, 100, 100
        );

        // Add viewer reaction on highInteractionOlder to verify myReaction hydration
        socialPostReactionRepository.saveAndFlush(SocialPostReaction.builder()
            .post(highInteractionOlder)
            .user(viewer)
            .reactionType(SocialReactionType.LOVE)
            .build());

        // Default sort (omitted) -> RANKED, scoped to authorUserId
        MvcResult defaultRankedRes = mockMvc.perform(get("/api/v1/social/feed")
                .header("Authorization", viewerToken)
                .param("authorUserId", author.getId().toString())
                .param("size", "20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(6))
            .andExpect(jsonPath("$.data.content[0].id").value(highInteractionOlder.getId()))
            .andExpect(jsonPath("$.data.content[0].myReaction").value("LOVE"))
            .andReturn();

        List<Long> rankedIds = extractIds(defaultRankedRes);
        assertThat(rankedIds).containsExactly(
            highInteractionOlder.getId(),
            newerLowInteraction.getId(),
            tieHigherId.getId(),
            tieLowerId.getId(),
            olderLowInteraction.getId(),
            insideWindow.getId()
        );
        assertThat(rankedIds).doesNotContain(
            outsideWindow.getId(),
            hiddenPost.getId(),
            deletedPost.getId(),
            softDeletedPublished.getId()
        );

        // Explicit sort=LATEST includes outsideWindow (31 days old) and orders strictly by created_at DESC, id DESC
        MvcResult latestRes = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "LATEST")
                .param("authorUserId", author.getId().toString())
                .param("size", "20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(7))
            .andReturn();

        List<Long> latestIds = extractIds(latestRes);
        assertThat(latestIds).containsExactly(
            newerLowInteraction.getId(),
            tieHigherId.getId(),
            tieLowerId.getId(),
            highInteractionOlder.getId(),
            olderLowInteraction.getId(),
            insideWindow.getId(),
            outsideWindow.getId()
        );
    }

    @Test
    void paginationAuthorFilterValidationAndGuestAccess() throws Exception {
        User authorA = createUser("CUSTOMER", "Author A");
        User authorB = createUser("SELLER", "Author B");
        LocalDateTime now = LocalDateTime.now(APP_ZONE);

        List<SocialPost> authorAPosts = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            authorAPosts.add(createControlledPost(
                authorA, SocialPostStatus.PUBLISHED, now.minusHours(i + 1), null, 5 - i, 0, 0
            ));
        }
        SocialPost authorBPost = createControlledPost(
            authorB, SocialPostStatus.PUBLISHED, now.minusMinutes(10), null, 50, 0, 0
        );

        // Pagination across page 0 and page 1 (size=2) for authorA -> no duplicates, totalElements=5
        MvcResult page0 = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "RANKED")
                .param("authorUserId", authorA.getId().toString())
                .param("page", "0")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(5))
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andExpect(jsonPath("$.data.content[0].myReaction").isEmpty())
            .andReturn();

        MvcResult page1 = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "RANKED")
                .param("authorUserId", authorA.getId().toString())
                .param("page", "1")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(5))
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andReturn();

        List<Long> p0Ids = extractIds(page0);
        List<Long> p1Ids = extractIds(page1);
        assertThat(p0Ids).doesNotContainAnyElementsOf(p1Ids);
        assertThat(p0Ids).doesNotContain(authorBPost.getId());
        assertThat(p1Ids).doesNotContain(authorBPost.getId());

        // Without authorUserId, authorBPost appears in public feed
        MvcResult publicRes = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "RANKED")
                .param("size", "20"))
            .andExpect(status().isOk())
            .andReturn();
        assertThat(extractIds(publicRes)).contains(authorBPost.getId());

        // Validation errors
        mockMvc.perform(get("/api/v1/social/feed").param("sort", "POPULAR"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_FEED_SORT"));

        mockMvc.perform(get("/api/v1/social/feed").param("page", "-1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE"));

        mockMvc.perform(get("/api/v1/social/feed").param("size", "0"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));

        mockMvc.perform(get("/api/v1/social/feed").param("size", "21"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));
    }
}
