package com.smartshop.modules.social;

import com.smartshop.modules.media.storage.StorageProvider;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SocialPostIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private SocialPostRepository socialPostRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;
    private final List<Long> createdPostIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0, String.class));
    }

    @AfterEach
    void tearDown() {
        if (!createdPostIds.isEmpty()) {
            socialPostRepository.deleteAllById(createdPostIds);
            createdPostIds.clear();
        }
        if (!createdUserIds.isEmpty()) {
            socialPostRepository.deleteAll(
                socialPostRepository.findAll().stream()
                    .filter(p -> createdUserIds.contains(p.getAuthorUser().getId()))
                    .toList()
            );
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
            .email("social01-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .phone("094" + String.valueOf(System.nanoTime()).substring(0, 7))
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

    @Test
    void flywayV14CreatesAllSevenSocialTables() {
        List<String> expectedTables = List.of(
            "social_posts",
            "social_post_products",
            "social_post_reactions",
            "social_comments",
            "social_post_shares",
            "social_reports",
            "social_moderation_logs"
        );
        for (String tableName : expectedTables) {
            Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class,
                tableName
            );
            assertThat(count).as("Table %s should exist", tableName).isEqualTo(1);
        }
    }

    @Test
    void createUpdateAndSoftDeletePostWithOwnershipAndValidation() throws Exception {
        User customer = createUser("CUSTOMER", "Customer Social");
        User seller = createUser("SELLER", "Seller Social");
        User admin = createUser("ADMIN", "Admin Social");
        String tCustomer = tokenFor(customer, "CUSTOMER");
        String tSeller = tokenFor(seller, "SELLER");
        String tAdmin = tokenFor(admin, "ADMIN");

        // Guest cannot create post
        mockMvc.perform(post("/api/v1/social/posts")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Guest post\"}"))
            .andExpect(status().isUnauthorized());

        // Blank / whitespace content rejected
        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + tCustomer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"   \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("POST_EMPTY_CONTENT"));

        // > 5000 chars rejected
        String tooLong = "a".repeat(5001);
        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + tCustomer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(java.util.Map.of("content", tooLong))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("POST_CONTENT_TOO_LONG"));

        // Customer creates post (ignores client-supplied authorUserId/status if sent)
        MvcResult createRes = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + tCustomer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"  Hello SmartShop!  \",\"authorUserId\":999999,\"status\":\"HIDDEN\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.content").value("Hello SmartShop!"))
            .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
            .andExpect(jsonPath("$.data.author.id").value(customer.getId()))
            .andExpect(jsonPath("$.data.reactionCount").value(0))
            .andExpect(jsonPath("$.data.commentCount").value(0))
            .andExpect(jsonPath("$.data.shareCount").value(0))
            .andReturn();
        Long customerPostId = objectMapper.readTree(createRes.getResponse().getContentAsString())
            .path("data").path("id").asLong();
        createdPostIds.add(customerPostId);

        // Seller & Admin can also create posts using their own USER identity
        MvcResult sellerRes = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + tSeller)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Seller personal post\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.author.id").value(seller.getId()))
            .andReturn();
        createdPostIds.add(objectMapper.readTree(sellerRes.getResponse().getContentAsString()).path("data").path("id").asLong());

        MvcResult adminRes = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + tAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Admin announcement\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.author.id").value(admin.getId()))
            .andReturn();
        createdPostIds.add(objectMapper.readTree(adminRes.getResponse().getContentAsString()).path("data").path("id").asLong());

        // Another user (seller) cannot update customer's post
        mockMvc.perform(put("/api/v1/social/posts/" + customerPostId)
                .header("Authorization", "Bearer " + tSeller)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Hacked\"}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        // ADMIN cannot update another user's post via author endpoint
        mockMvc.perform(put("/api/v1/social/posts/" + customerPostId)
                .header("Authorization", "Bearer " + tAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Admin override\"}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        // Author updates own post
        mockMvc.perform(put("/api/v1/social/posts/" + customerPostId)
                .header("Authorization", "Bearer " + tCustomer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"  Updated SmartShop!  \"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("Updated SmartShop!"))
            .andExpect(jsonPath("$.data.editedAt").isNotEmpty());

        // Other user & Admin cannot delete customer's post via author endpoint
        mockMvc.perform(delete("/api/v1/social/posts/" + customerPostId)
                .header("Authorization", "Bearer " + tSeller))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/social/posts/" + customerPostId)
                .header("Authorization", "Bearer " + tAdmin))
            .andExpect(status().isForbidden());

        // Author soft deletes own post
        mockMvc.perform(delete("/api/v1/social/posts/" + customerPostId)
                .header("Authorization", "Bearer " + tCustomer))
            .andExpect(status().isOk());

        SocialPost deletedPost = socialPostRepository.findById(customerPostId).orElseThrow();
        assertThat(deletedPost.getStatus()).isEqualTo(SocialPostStatus.DELETED);
        assertThat(deletedPost.getDeletedAt()).isNotNull();

        // Cannot update or delete DELETED post
        mockMvc.perform(put("/api/v1/social/posts/" + customerPostId)
                .header("Authorization", "Bearer " + tCustomer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"After delete\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        mockMvc.perform(delete("/api/v1/social/posts/" + customerPostId)
                .header("Authorization", "Bearer " + tCustomer))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));
    }

    @Test
    void feedOrderingVisibilityAndMyPostsAccessControl() throws Exception {
        User u1 = createUser("CUSTOMER", "Feed User 1");
        User u2 = createUser("CUSTOMER", "Feed User 2");
        String t1 = tokenFor(u1, "CUSTOMER");

        LocalDateTime now = LocalDateTime.now();
        SocialPost pOld = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(u1)
            .content("Published Old")
            .status(SocialPostStatus.PUBLISHED)
            .createdAt(now.minusMinutes(10))
            .updatedAt(now.minusMinutes(10))
            .build());
        SocialPost pHidden = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(u1)
            .content("Hidden By Admin")
            .status(SocialPostStatus.HIDDEN)
            .createdAt(now.minusMinutes(5))
            .updatedAt(now.minusMinutes(5))
            .build());
        SocialPost pDeleted = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(u1)
            .content("Deleted By Author")
            .status(SocialPostStatus.DELETED)
            .deletedAt(now.minusMinutes(2))
            .createdAt(now.minusMinutes(4))
            .updatedAt(now.minusMinutes(2))
            .build());
        SocialPost pNew = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(u2)
            .content("Published New")
            .status(SocialPostStatus.PUBLISHED)
            .createdAt(now.minusMinutes(1))
            .updatedAt(now.minusMinutes(1))
            .build());
        createdPostIds.addAll(List.of(pOld.getId(), pHidden.getId(), pDeleted.getId(), pNew.getId()));

        // Guest can view public feed (only PUBLISHED, ordered created_at DESC, id DESC)
        MvcResult feedRes = mockMvc.perform(get("/api/v1/social/feed?page=0&size=10&sort=LATEST"))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode feedItems = objectMapper.readTree(feedRes.getResponse().getContentAsString())
            .path("data").path("content");
        List<Long> returnedIds = new ArrayList<>();
        for (JsonNode item : feedItems) {
            returnedIds.add(item.path("id").asLong());
        }
        assertThat(returnedIds).contains(pNew.getId(), pOld.getId());
        assertThat(returnedIds).doesNotContain(pHidden.getId(), pDeleted.getId());
        assertThat(returnedIds.indexOf(pNew.getId())).isLessThan(returnedIds.indexOf(pOld.getId()));

        // Invalid sort rejected with 400 INVALID_FEED_SORT; RANKED accepted
        mockMvc.perform(get("/api/v1/social/feed?sort=INVALID"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_FEED_SORT"));
        mockMvc.perform(get("/api/v1/social/feed?sort=RANKED"))
            .andExpect(status().isOk());

        // Guest can view PUBLISHED post detail, gets 404 for HIDDEN or DELETED
        mockMvc.perform(get("/api/v1/social/posts/" + pNew.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("Published New"));

        mockMvc.perform(get("/api/v1/social/posts/" + pHidden.getId()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/social/posts/" + pDeleted.getId()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        // Guest cannot access /posts/me
        mockMvc.perform(get("/api/v1/social/posts/me"))
            .andExpect(status().isUnauthorized());

        // u1 /posts/me returns PUBLISHED and HIDDEN of u1 only, excluding DELETED and u2's posts
        MvcResult myRes = mockMvc.perform(get("/api/v1/social/posts/me?page=0&size=10")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode myItems = objectMapper.readTree(myRes.getResponse().getContentAsString())
            .path("data").path("content");
        List<Long> myIds = new ArrayList<>();
        for (JsonNode item : myItems) {
            myIds.add(item.path("id").asLong());
        }
        assertThat(myIds).containsExactly(pHidden.getId(), pOld.getId());
    }

    @Test
    void feedAndMyPostsValidatePageSizeBoundsDefaultAndTieBreakByIdDesc() throws Exception {
        User u = createUser("CUSTOMER", "Page Bounds User");
        String token = tokenFor(u, "CUSTOMER");

        LocalDateTime sameCreatedAt = LocalDateTime.now().withNano(0).minusMinutes(3);
        List<Long> sameTimePostIds = new ArrayList<>();
        for (int i = 1; i <= 11; i++) {
            SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
                .authorUser(u)
                .content("Same timestamp post " + i)
                .status(SocialPostStatus.PUBLISHED)
                .createdAt(sameCreatedAt)
                .updatedAt(sameCreatedAt)
                .build());
            createdPostIds.add(post.getId());
            sameTimePostIds.add(post.getId());
        }

        // size=0, size=-1, size=21 rejected with 400 INVALID_PAGE_SIZE
        mockMvc.perform(get("/api/v1/social/feed?size=0"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get("/api/v1/social/feed?size=-1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get("/api/v1/social/feed?size=21"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));
        mockMvc.perform(get("/api/v1/social/posts/me?size=21")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));

        // Omit size -> default 10, and same created_at ordered by id DESC
        MvcResult defaultRes = mockMvc.perform(get("/api/v1/social/feed?page=0"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.size").value(10))
            .andExpect(jsonPath("$.data.content.length()").value(10))
            .andReturn();

        JsonNode content = objectMapper.readTree(defaultRes.getResponse().getContentAsString())
            .path("data").path("content");
        List<Long> returnedIds = new ArrayList<>();
        for (JsonNode item : content) {
            returnedIds.add(item.path("id").asLong());
        }
        Long newestSameTimeId = sameTimePostIds.get(sameTimePostIds.size() - 1);
        Long secondNewestSameTimeId = sameTimePostIds.get(sameTimePostIds.size() - 2);
        assertThat(returnedIds).contains(newestSameTimeId, secondNewestSameTimeId);
        assertThat(returnedIds.indexOf(newestSameTimeId))
            .isLessThan(returnedIds.indexOf(secondNewestSameTimeId));

        // size=20 accepted
        mockMvc.perform(get("/api/v1/social/feed?page=0&size=20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.size").value(20));
    }
}
