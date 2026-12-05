package com.smartshop.modules.social;

import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialModerationAction;
import com.smartshop.modules.social.entity.SocialModerationLog;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReport;
import com.smartshop.modules.social.entity.SocialReportStatus;
import com.smartshop.modules.social.entity.SocialTargetType;
import com.smartshop.modules.social.repository.SocialCommentRepository;
import com.smartshop.modules.social.repository.SocialModerationLogRepository;
import com.smartshop.modules.social.repository.SocialPostRepository;
import com.smartshop.modules.social.repository.SocialReportRepository;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SocialModerationIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private SocialPostRepository socialPostRepository;
    @Autowired private SocialCommentRepository socialCommentRepository;
    @Autowired private SocialReportRepository socialReportRepository;
    @Autowired private SocialModerationLogRepository socialModerationLogRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;
    private final List<Long> createdPostIds = new ArrayList<>();
    private final List<Long> createdCommentIds = new ArrayList<>();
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
            for (Long postId : createdPostIds) {
                jdbcTemplate.update(
                    "UPDATE social_comments SET root_comment_id = NULL, parent_comment_id = NULL, hidden_by_log_id = NULL WHERE post_id = ?",
                    postId
                );
            }
        }
        createdCommentIds.clear();
        if (!createdPostIds.isEmpty()) {
            for (Long postId : createdPostIds) {
                jdbcTemplate.update(
                    "DELETE l FROM social_moderation_logs l JOIN social_comments c ON l.target_type = 'COMMENT' AND l.target_id = c.id WHERE c.post_id = ?",
                    postId
                );
                jdbcTemplate.update(
                    "DELETE r FROM social_reports r JOIN social_comments c ON r.target_type = 'COMMENT' AND r.target_id = c.id WHERE c.post_id = ?",
                    postId
                );
                jdbcTemplate.update(
                    "DELETE FROM social_moderation_logs WHERE target_type = 'POST' AND target_id = ?",
                    postId
                );
                jdbcTemplate.update(
                    "DELETE FROM social_reports WHERE target_type = 'POST' AND target_id = ?",
                    postId
                );
                jdbcTemplate.update("DELETE FROM social_comments WHERE post_id = ?", postId);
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
            .email("social07-" + UUID.randomUUID() + "@test.com")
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

    private SocialPost createPost(User author, SocialPostStatus status) {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content("Social 07 post " + UUID.randomUUID())
            .status(status)
            .deletedAt(status == SocialPostStatus.DELETED ? LocalDateTime.now() : null)
            .build());
        createdPostIds.add(post.getId());
        return post;
    }

    private Long createCommentViaApi(String token, Long postId, Long parentCommentId, String content) throws Exception {
        String body = parentCommentId == null
            ? "{\"content\":\"" + content + "\"}"
            : "{\"parentCommentId\":" + parentCommentId + ",\"content\":\"" + content + "\"}";
        MvcResult res = mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", postId)
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andReturn();
        JsonNode root = objectMapper.readTree(res.getResponse().getContentAsString());
        Long id = root.path("data").path("id").asLong();
        createdCommentIds.add(id);
        return id;
    }

    private Long extractId(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("id").asLong();
    }

    @Test
    void createReportAndAdminListValidation() throws Exception {
        User postAuthor = createUser("CUSTOMER", "Post Author");
        User commentAuthor = createUser("CUSTOMER", "Comment Author");
        User reporterCustomer = createUser("CUSTOMER", "Reporter Customer");
        User reporterSeller = createUser("SELLER", "Reporter Seller");
        User admin = createUser("ADMIN", "Admin User");

        String postAuthorToken = tokenFor(postAuthor, "CUSTOMER");
        String commentAuthorToken = tokenFor(commentAuthor, "CUSTOMER");
        String customerToken = tokenFor(reporterCustomer, "CUSTOMER");
        String sellerToken = tokenFor(reporterSeller, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        SocialPost publishedPost = createPost(postAuthor, SocialPostStatus.PUBLISHED);
        SocialPost hiddenPost = createPost(postAuthor, SocialPostStatus.HIDDEN);
        SocialPost deletedPost = createPost(postAuthor, SocialPostStatus.DELETED);

        Long visibleCommentId = createCommentViaApi(commentAuthorToken, publishedPost.getId(), null, "Visible comment");
        Long commentUnderHiddenPost = createCommentViaApi(commentAuthorToken, hiddenPost.getId() != null ? publishedPost.getId() : publishedPost.getId(), null, "Temp");
        // Create comment directly under hiddenPost to test reporting comment under non-PUBLISHED post
        SocialComment hiddenPostComment = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(hiddenPost)
            .authorUser(commentAuthor)
            .content("Under hidden post")
            .status(SocialCommentStatus.VISIBLE)
            .build());
        createdCommentIds.add(hiddenPostComment.getId());

        SocialComment hiddenComment = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(publishedPost)
            .authorUser(commentAuthor)
            .content("Hidden comment")
            .status(SocialCommentStatus.HIDDEN)
            .build());
        createdCommentIds.add(hiddenComment.getId());

        // Guest cannot report
        mockMvc.perform(post("/api/v1/social/reports")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + publishedPost.getId() + ",\"reasonCode\":\"SPAM\"}"))
            .andExpect(status().isUnauthorized());

        // Self-report POST & COMMENT rejected
        mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", postAuthorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + publishedPost.getId() + ",\"reasonCode\":\"SPAM\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("CANNOT_REPORT_OWN_CONTENT"));

        mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", commentAuthorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"COMMENT\",\"targetId\":" + visibleCommentId + ",\"reasonCode\":\"OFFENSIVE\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("CANNOT_REPORT_OWN_CONTENT"));

        // Non-public / non-existent targets -> 404
        mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + hiddenPost.getId() + ",\"reasonCode\":\"SPAM\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + deletedPost.getId() + ",\"reasonCode\":\"SPAM\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"COMMENT\",\"targetId\":" + hiddenComment.getId() + ",\"reasonCode\":\"SPAM\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"COMMENT\",\"targetId\":" + hiddenPostComment.getId() + ",\"reasonCode\":\"SPAM\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));

        // ReasonDetail > 1000 chars -> 400 REPORT_REASON_DETAIL_TOO_LONG
        mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + publishedPost.getId() + ",\"reasonCode\":\"OTHER\",\"reasonDetail\":\"" + "x".repeat(1001) + "\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("REPORT_REASON_DETAIL_TOO_LONG"));

        // Happy path: CUSTOMER reports POST (trimmed detail), SELLER reports COMMENT (blank -> null), ADMIN reports POST
        Long report1Id = extractId(mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + publishedPost.getId() + ",\"reasonCode\":\"SPAM\",\"reasonDetail\":\"  Spam content  \"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.status").value("PENDING"))
            .andExpect(jsonPath("$.data.reasonDetail").value("Spam content"))
            .andExpect(jsonPath("$.data.reporterUserId").value(reporterCustomer.getId()))
            .andReturn());

        // Duplicate same user + target -> 409 DUPLICATE_REPORT
        mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + publishedPost.getId() + ",\"reasonCode\":\"SCAM\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("DUPLICATE_REPORT"));

        // Another user (ADMIN) can report same POST
        extractId(mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + publishedPost.getId() + ",\"reasonCode\":\"SCAM\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        // SELLER reports COMMENT
        extractId(mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"COMMENT\",\"targetId\":" + visibleCommentId + ",\"reasonCode\":\"OFFENSIVE\",\"reasonDetail\":\"   \"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.reasonDetail").isEmpty())
            .andReturn());

        assertThat(socialReportRepository.findById(report1Id)).isPresent();

        // Non-admin -> 403 on admin endpoints
        mockMvc.perform(get("/api/v1/admin/social/reports").header("Authorization", customerToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/social/reports").header("Authorization", sellerToken))
            .andExpect(status().isForbidden());

        // Admin list + status filter + invalid pagination
        mockMvc.perform(get("/api/v1/admin/social/reports")
                .header("Authorization", adminToken)
                .param("status", "PENDING")
                .param("page", "0")
                .param("size", "20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", hasItem(report1Id.intValue())));

        mockMvc.perform(get("/api/v1/admin/social/reports")
                .header("Authorization", adminToken)
                .param("size", "51"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));

        // Clean up unused comment
        createdCommentIds.remove(commentUnderHiddenPost);
        jdbcTemplate.update("DELETE FROM social_comments WHERE id = ?", commentUnderHiddenPost);
    }

    @Test
    void handleReportsResolveHideDismissAndDeletedTargetConflict() throws Exception {
        User author = createUser("CUSTOMER", "Author");
        User reporter1 = createUser("CUSTOMER", "Reporter 1");
        User reporter2 = createUser("SELLER", "Reporter 2");
        User admin = createUser("ADMIN", "Admin");

        String authorToken = tokenFor(author, "CUSTOMER");
        String r1Token = tokenFor(reporter1, "CUSTOMER");
        String r2Token = tokenFor(reporter2, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        SocialPost post1 = createPost(author, SocialPostStatus.PUBLISHED);
        SocialPost post2 = createPost(author, SocialPostStatus.PUBLISHED);

        // Two reports on post1
        Long post1Report1 = extractId(mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", r1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + post1.getId() + ",\"reasonCode\":\"SPAM\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        Long post1Report2 = extractId(mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", r2Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + post1.getId() + ",\"reasonCode\":\"SCAM\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        // Handle report1 with RESOLVE_HIDE -> post1 becomes HIDDEN, report2 stays PENDING
        mockMvc.perform(post("/api/v1/admin/social/reports/{reportId}/handle", post1Report1)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"RESOLVE_HIDE\",\"note\":\"Spam violation\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("RESOLVED_HIDDEN"))
            .andExpect(jsonPath("$.data.handledByUserId").value(admin.getId()))
            .andExpect(jsonPath("$.data.resolutionNote").value("Spam violation"));

        assertThat(socialPostRepository.findById(post1.getId())).get()
            .extracting(SocialPost::getStatus)
            .isEqualTo(SocialPostStatus.HIDDEN);
        assertThat(socialReportRepository.findById(post1Report2)).get()
            .extracting(SocialReport::getStatus)
            .isEqualTo(SocialReportStatus.PENDING);

        // Re-handling report1 -> 409 REPORT_ALREADY_HANDLED
        mockMvc.perform(post("/api/v1/admin/social/reports/{reportId}/handle", post1Report1)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"DISMISS\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("REPORT_ALREADY_HANDLED"));

        // Handle report2 on already-HIDDEN post1 with DISMISS -> stays HIDDEN, report2 DISMISSED
        mockMvc.perform(post("/api/v1/admin/social/reports/{reportId}/handle", post1Report2)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"DISMISS\",\"note\":\"Already handled via another report\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("DISMISSED"));

        // Report on post2, then author deletes post2 -> RESOLVE_HIDE fails with 409, report remains PENDING
        Long post2Report = extractId(mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", r1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"POST\",\"targetId\":" + post2.getId() + ",\"reasonCode\":\"OFFENSIVE\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        mockMvc.perform(delete("/api/v1/social/posts/{postId}", post2.getId())
                .header("Authorization", authorToken))
            .andExpect(status().isOk());

        long logCountBefore = socialModerationLogRepository.count();
        mockMvc.perform(post("/api/v1/admin/social/reports/{reportId}/handle", post2Report)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"RESOLVE_HIDE\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("POST_ALREADY_DELETED"));

        assertThat(socialReportRepository.findById(post2Report)).get()
            .extracting(SocialReport::getStatus)
            .isEqualTo(SocialReportStatus.PENDING);
        assertThat(socialModerationLogRepository.count()).isEqualTo(logCountBefore);
    }

    @Test
    void directPostAndFourLevelCommentModerationAndBatchRestore() throws Exception {
        User postAuthor = createUser("SELLER", "Post Author");
        User cAuthor = createUser("CUSTOMER", "Comment Author");
        User admin = createUser("ADMIN", "Admin");

        String postAuthorToken = tokenFor(postAuthor, "SELLER");
        String cAuthorToken = tokenFor(cAuthor, "CUSTOMER");
        String adminToken = tokenFor(admin, "ADMIN");

        SocialPost post = createPost(postAuthor, SocialPostStatus.PUBLISHED);

        // Direct HIDE post -> hidden from public feed/detail, visible in My Posts, RESTORE restores it
        mockMvc.perform(post("/api/v1/admin/social/posts/{postId}/moderate", post.getId())
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIDE\",\"reason\":\"Policy review\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.action").value("HIDE"))
            .andExpect(jsonPath("$.data.statusBefore").value("PUBLISHED"))
            .andExpect(jsonPath("$.data.statusAfter").value("HIDDEN"));

        mockMvc.perform(get("/api/v1/social/posts/{postId}", post.getId()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/social/feed").param("size", "20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", not(hasItem(post.getId().intValue()))));
        mockMvc.perform(get("/api/v1/social/posts/me").header("Authorization", postAuthorToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", hasItem(post.getId().intValue())));

        mockMvc.perform(post("/api/v1/admin/social/posts/{postId}/moderate", post.getId())
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIDE\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("POST_ALREADY_HIDDEN"));

        mockMvc.perform(post("/api/v1/admin/social/posts/{postId}/moderate", post.getId())
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"RESTORE\",\"reason\":\"Cleared\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.action").value("RESTORE"))
            .andExpect(jsonPath("$.data.statusBefore").value("HIDDEN"))
            .andExpect(jsonPath("$.data.statusAfter").value("PUBLISHED"));

        // 4-level comment tree: root -> child -> grandchild -> greatGrandchild + siblingBranch
        Long rootId = createCommentViaApi(cAuthorToken, post.getId(), null, "Root");
        Long childId = createCommentViaApi(cAuthorToken, post.getId(), rootId, "Child");
        Long siblingId = createCommentViaApi(cAuthorToken, post.getId(), rootId, "Sibling");
        Long grandChildId = createCommentViaApi(cAuthorToken, post.getId(), childId, "GrandChild");
        Long greatGrandChildId = createCommentViaApi(cAuthorToken, post.getId(), grandChildId, "GreatGrandChild");
        // Total 5 VISIBLE comments
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(5);

        // Step 1: Independently HIDE greatGrandChildId (batch log1, count -= 1 -> 4)
        Long independentLogId = extractId(mockMvc.perform(post("/api/v1/admin/social/comments/{commentId}/moderate", greatGrandChildId)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIDE\",\"reason\":\"Independent hide\"}"))
            .andExpect(status().isOk())
            .andReturn());

        // Step 2: Author deletes siblingId (count -= 1 -> 3)
        mockMvc.perform(delete("/api/v1/social/comments/{commentId}", siblingId)
                .header("Authorization", cAuthorToken))
            .andExpect(status().isOk());

        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(3);

        // Step 3: HIDE rootId (batch log2) -> hides rootId, childId, grandChildId (count -= 3 -> 0);
        // greatGrandChildId keeps independentLogId, siblingId keeps DELETED!
        Long rootHideLogId = extractId(mockMvc.perform(post("/api/v1/admin/social/comments/{commentId}/moderate", rootId)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIDE\",\"reason\":\"Root hide\"}"))
            .andExpect(status().isOk())
            .andReturn());

        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(0);
        assertThat(socialCommentRepository.findById(greatGrandChildId)).get()
            .extracting(SocialComment::getHiddenByLogId)
            .isEqualTo(independentLogId);
        assertThat(socialCommentRepository.findById(siblingId)).get()
            .extracting(SocialComment::getStatus)
            .isEqualTo(SocialCommentStatus.DELETED);

        // Reply to HIDDEN comment rejected
        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", cAuthorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Reply to hidden\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));

        // RESTORE childId while rootId is still HIDDEN -> 409 ANCESTOR_COMMENT_NOT_VISIBLE
        mockMvc.perform(post("/api/v1/admin/social/comments/{commentId}/moderate", childId)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"RESTORE\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("ANCESTOR_COMMENT_NOT_VISIBLE"));

        // Step 4: RESTORE rootId -> restores ONLY rootId, childId, grandChildId (count += 3 -> 3);
        // greatGrandChildId stays HIDDEN with independentLogId, siblingId stays DELETED!
        mockMvc.perform(post("/api/v1/admin/social/comments/{commentId}/moderate", rootId)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"RESTORE\",\"reason\":\"Restore root\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.action").value("RESTORE"));

        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(3);
        assertThat(socialCommentRepository.findById(rootId)).get()
            .extracting(SocialComment::getStatus)
            .isEqualTo(SocialCommentStatus.VISIBLE);
        assertThat(socialCommentRepository.findById(childId)).get()
            .extracting(SocialComment::getStatus)
            .isEqualTo(SocialCommentStatus.VISIBLE);
        assertThat(socialCommentRepository.findById(grandChildId)).get()
            .extracting(SocialComment::getStatus)
            .isEqualTo(SocialCommentStatus.VISIBLE);
        assertThat(socialCommentRepository.findById(greatGrandChildId)).get()
            .extracting(SocialComment::getStatus)
            .isEqualTo(SocialCommentStatus.HIDDEN);
        assertThat(socialCommentRepository.findById(siblingId)).get()
            .extracting(SocialComment::getStatus)
            .isEqualTo(SocialCommentStatus.DELETED);

        // Moderation logs query & filtering
        mockMvc.perform(get("/api/v1/admin/social/moderation-logs")
                .header("Authorization", adminToken)
                .param("targetType", "COMMENT")
                .param("targetId", rootId.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andExpect(jsonPath("$.data.content[0].id").isNotEmpty())
            .andExpect(jsonPath("$.data.content[1].id").value(rootHideLogId));

        mockMvc.perform(get("/api/v1/admin/social/moderation-logs").header("Authorization", cAuthorToken))
            .andExpect(status().isForbidden());
    }

    @Test
    void concurrentModerationAndCommentLifecycleRemainConsistent() throws Exception {
        User author = createUser("CUSTOMER", "Author");
        User reporter = createUser("CUSTOMER", "Reporter");
        User admin1 = createUser("ADMIN", "Admin 1");
        User admin2 = createUser("ADMIN", "Admin 2");

        String authorToken = tokenFor(author, "CUSTOMER");
        String reporterToken = tokenFor(reporter, "CUSTOMER");
        String admin1Token = tokenFor(admin1, "ADMIN");
        String admin2Token = tokenFor(admin2, "ADMIN");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED);
        Long rootId = createCommentViaApi(authorToken, post.getId(), null, "Root");
        Long childId = createCommentViaApi(authorToken, post.getId(), rootId, "Child");

        Long reportId = extractId(mockMvc.perform(post("/api/v1/social/reports")
                .header("Authorization", reporterToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetType\":\"COMMENT\",\"targetId\":" + rootId + ",\"reasonCode\":\"SPAM\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        // Race 1: RESOLVE_REPORT_HIDE vs direct HIDE on rootId -> no double decrement (comment_count becomes 0)
        ExecutorService pool1 = Executors.newFixedThreadPool(2);
        CountDownLatch latch1 = new CountDownLatch(1);
        try {
            Future<Integer> fReport = pool1.submit(() -> {
                latch1.await();
                return mockMvc.perform(post("/api/v1/admin/social/reports/{reportId}/handle", reportId)
                        .header("Authorization", admin1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"RESOLVE_HIDE\"}"))
                    .andReturn().getResponse().getStatus();
            });
            Future<Integer> fDirect = pool1.submit(() -> {
                latch1.await();
                return mockMvc.perform(post("/api/v1/admin/social/comments/{commentId}/moderate", rootId)
                        .header("Authorization", admin2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"HIDE\"}"))
                    .andReturn().getResponse().getStatus();
            });
            latch1.countDown();
            int s1 = fReport.get();
            int s2 = fDirect.get();
            assertThat(s1).isEqualTo(200);
            assertThat(s2).isIn(200, 409);
        } finally {
            pool1.shutdownNow();
        }

        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(0);

        // Restore rootId back to VISIBLE (count = 2)
        mockMvc.perform(post("/api/v1/admin/social/comments/{commentId}/moderate", rootId)
                .header("Authorization", admin1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"RESTORE\"}"))
            .andExpect(status().isOk());
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(2);

        // Race 2: HIDE childId concurrently with creating a reply to childId
        ExecutorService pool2 = Executors.newFixedThreadPool(2);
        CountDownLatch latch2 = new CountDownLatch(1);
        try {
            Future<Integer> fHide = pool2.submit(() -> {
                latch2.await();
                return mockMvc.perform(post("/api/v1/admin/social/comments/{commentId}/moderate", childId)
                        .header("Authorization", admin1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"HIDE\"}"))
                    .andReturn().getResponse().getStatus();
            });
            Future<Integer> fReply = pool2.submit(() -> {
                latch2.await();
                return mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                        .header("Authorization", reporterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentCommentId\":" + childId + ",\"content\":\"Race reply\"}"))
                    .andReturn().getResponse().getStatus();
            });
            latch2.countDown();
            assertThat(fHide.get()).isEqualTo(200);
            assertThat(fReply.get()).isIn(201, 404);
        } finally {
            pool2.shutdownNow();
        }

        // Regardless of ordering, zero VISIBLE comments exist under hidden childId, and commentCount == 1 (only rootId)
        long visibleUnderChild = socialCommentRepository
            .findByRootCommentIdAndStatusOrderByIdAsc(rootId, SocialCommentStatus.VISIBLE).stream()
            .filter(c -> childId.equals(c.getParentCommentId()))
            .count();
        assertThat(visibleUnderChild).isZero();
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(1);
    }

    @Test
    void concurrentReportCreationAndAdminTargetPreview() throws Exception {
        User postAuthor = createUser("SELLER", "Target Author");
        User reporter1 = createUser("CUSTOMER", "Reporter One");
        User reporter2 = createUser("CUSTOMER", "Reporter Two");
        User admin = createUser("ADMIN", "Admin Reviewer");

        String authorToken = tokenFor(postAuthor, "SELLER");
        String r1Token = tokenFor(reporter1, "CUSTOMER");
        String r2Token = tokenFor(reporter2, "CUSTOMER");
        String adminToken = tokenFor(admin, "ADMIN");

        // Long content (> 200 chars) to verify targetPreview truncation
        String longPostContent = "P".repeat(250);
        SocialPost post1 = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(postAuthor)
            .content(longPostContent)
            .status(SocialPostStatus.PUBLISHED)
            .build());
        createdPostIds.add(post1.getId());

        // 1. Two concurrent reports by SAME reporter on SAME post -> one 201, one 409 DUPLICATE_REPORT
        ExecutorService dupPool = Executors.newFixedThreadPool(2);
        CountDownLatch dupLatch = new CountDownLatch(1);
        try {
            Future<MvcResult> f1 = dupPool.submit(() -> {
                dupLatch.await();
                return mockMvc.perform(post("/api/v1/social/reports")
                        .header("Authorization", r1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"POST\",\"targetId\":" + post1.getId() + ",\"reasonCode\":\"SPAM\"}"))
                    .andReturn();
            });
            Future<MvcResult> f2 = dupPool.submit(() -> {
                dupLatch.await();
                return mockMvc.perform(post("/api/v1/social/reports")
                        .header("Authorization", r1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"POST\",\"targetId\":" + post1.getId() + ",\"reasonCode\":\"SPAM\"}"))
                    .andReturn();
            });
            dupLatch.countDown();

            MvcResult res1 = f1.get(15, TimeUnit.SECONDS);
            MvcResult res2 = f2.get(15, TimeUnit.SECONDS);
            List<Integer> statuses = List.of(res1.getResponse().getStatus(), res2.getResponse().getStatus());
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);

            MvcResult conflictRes = res1.getResponse().getStatus() == 409 ? res1 : res2;
            JsonNode errJson = objectMapper.readTree(conflictRes.getResponse().getContentAsString());
            assertThat(errJson.path("errorCode").asText()).isEqualTo("DUPLICATE_REPORT");
        } finally {
            dupPool.shutdownNow();
        }

        // 2. Two DIFFERENT reporters concurrently report same post2 -> both 201
        SocialPost post2 = createPost(postAuthor, SocialPostStatus.PUBLISHED);
        ExecutorService multiPool = Executors.newFixedThreadPool(2);
        CountDownLatch multiLatch = new CountDownLatch(1);
        try {
            Future<Integer> m1 = multiPool.submit(() -> {
                multiLatch.await();
                return mockMvc.perform(post("/api/v1/social/reports")
                        .header("Authorization", r1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"POST\",\"targetId\":" + post2.getId() + ",\"reasonCode\":\"SPAM\"}"))
                    .andReturn().getResponse().getStatus();
            });
            Future<Integer> m2 = multiPool.submit(() -> {
                multiLatch.await();
                return mockMvc.perform(post("/api/v1/social/reports")
                        .header("Authorization", r2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"POST\",\"targetId\":" + post2.getId() + ",\"reasonCode\":\"SCAM\"}"))
                    .andReturn().getResponse().getStatus();
            });
            multiLatch.countDown();
            assertThat(m1.get(15, TimeUnit.SECONDS)).isEqualTo(201);
            assertThat(m2.get(15, TimeUnit.SECONDS)).isEqualTo(201);
        } finally {
            multiPool.shutdownNow();
        }
        Long post2PendingCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_reports WHERE target_type = 'POST' AND target_id = ? AND status = 'PENDING'",
            Long.class,
            post2.getId()
        );
        assertThat(post2PendingCount).isEqualTo(2L);

        // 3. Concurrent report vs ADMIN HIDE on post3
        SocialPost post3 = createPost(postAuthor, SocialPostStatus.PUBLISHED);
        ExecutorService racePostPool = Executors.newFixedThreadPool(2);
        CountDownLatch racePostLatch = new CountDownLatch(1);
        int postReportStatus;
        try {
            Future<Integer> fReport = racePostPool.submit(() -> {
                racePostLatch.await();
                return mockMvc.perform(post("/api/v1/social/reports")
                        .header("Authorization", r1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"POST\",\"targetId\":" + post3.getId() + ",\"reasonCode\":\"SPAM\"}"))
                    .andReturn().getResponse().getStatus();
            });
            Future<Integer> fHide = racePostPool.submit(() -> {
                racePostLatch.await();
                return mockMvc.perform(post("/api/v1/admin/social/posts/{postId}/moderate", post3.getId())
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"HIDE\"}"))
                    .andReturn().getResponse().getStatus();
            });
            racePostLatch.countDown();
            postReportStatus = fReport.get(15, TimeUnit.SECONDS);
            assertThat(fHide.get(15, TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(postReportStatus).isIn(201, 404);
        } finally {
            racePostPool.shutdownNow();
        }
        Long post3ReportCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_reports WHERE target_type = 'POST' AND target_id = ?",
            Long.class,
            post3.getId()
        );
        assertThat(post3ReportCount).isEqualTo(postReportStatus == 201 ? 1L : 0L);

        // 4. Concurrent report vs ADMIN HIDE on comment
        SocialPost post4 = createPost(postAuthor, SocialPostStatus.PUBLISHED);
        Long commentId = createCommentViaApi(authorToken, post4.getId(), null, "Target comment text");
        ExecutorService raceCommentPool = Executors.newFixedThreadPool(2);
        CountDownLatch raceCommentLatch = new CountDownLatch(1);
        int commentReportStatus;
        try {
            Future<Integer> fReport = raceCommentPool.submit(() -> {
                raceCommentLatch.await();
                return mockMvc.perform(post("/api/v1/social/reports")
                        .header("Authorization", r1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetType\":\"COMMENT\",\"targetId\":" + commentId + ",\"reasonCode\":\"OFFENSIVE\"}"))
                    .andReturn().getResponse().getStatus();
            });
            Future<Integer> fHide = raceCommentPool.submit(() -> {
                raceCommentLatch.await();
                return mockMvc.perform(post("/api/v1/admin/social/comments/{commentId}/moderate", commentId)
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"HIDE\"}"))
                    .andReturn().getResponse().getStatus();
            });
            raceCommentLatch.countDown();
            commentReportStatus = fReport.get(15, TimeUnit.SECONDS);
            assertThat(fHide.get(15, TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(commentReportStatus).isIn(201, 404);
        } finally {
            raceCommentPool.shutdownNow();
        }
        Long commentReportCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_reports WHERE target_type = 'COMMENT' AND target_id = ?",
            Long.class,
            commentId
        );
        assertThat(commentReportCount).isEqualTo(commentReportStatus == 201 ? 1L : 0L);

        // 5. Verify targetPreview on GET /api/v1/admin/social/reports (including truncated content & deleted target)
        mockMvc.perform(delete("/api/v1/social/posts/{postId}", post1.getId())
                .header("Authorization", authorToken))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/admin/social/reports")
                .header("Authorization", adminToken)
                .param("page", "0")
                .param("size", "20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[?(@.targetId==" + post1.getId() + ")].targetPreview.authorUserId").value(postAuthor.getId().intValue()))
            .andExpect(jsonPath("$.data.content[?(@.targetId==" + post1.getId() + ")].targetPreview.authorName").value("Target Author"))
            .andExpect(jsonPath("$.data.content[?(@.targetId==" + post1.getId() + ")].targetPreview.contentPreview").value("P".repeat(200)))
            .andExpect(jsonPath("$.data.content[?(@.targetId==" + post1.getId() + ")].targetPreview.targetStatus").value("DELETED"))
            .andExpect(jsonPath("$.data.content[?(@.targetId==" + post1.getId() + ")].targetPreview.deleted").value(true))
            .andExpect(jsonPath("$.data.content[?(@.targetId==" + post2.getId() + ")].targetPreview.targetStatus", everyItem(is("PUBLISHED"))))
            .andExpect(jsonPath("$.data.content[?(@.targetId==" + post2.getId() + ")].targetPreview.deleted", everyItem(is(false))));
    }
}
