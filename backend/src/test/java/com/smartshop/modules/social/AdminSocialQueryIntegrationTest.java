package com.smartshop.modules.social;

import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialModerationAction;
import com.smartshop.modules.social.entity.SocialModerationLog;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReport;
import com.smartshop.modules.social.entity.SocialReportReasonCode;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AdminSocialQueryIntegrationTest {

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
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;
    private final List<Long> createdPostIds = new ArrayList<>();
    private final List<Long> createdMediaIds = new ArrayList<>();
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
        for (Long postId : createdPostIds) {
            jdbcTemplate.update(
                "UPDATE social_comments SET root_comment_id = NULL, parent_comment_id = NULL, hidden_by_log_id = NULL WHERE post_id = ?",
                postId
            );
            jdbcTemplate.update(
                "DELETE ml FROM media_links ml JOIN social_comments c ON ml.entity_type = 'SOCIAL_COMMENT' AND ml.entity_id = c.id WHERE c.post_id = ?",
                postId
            );
            jdbcTemplate.update(
                "DELETE FROM media_links WHERE entity_type = 'SOCIAL_POST' AND entity_id = ?",
                postId
            );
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

        if (!createdMediaIds.isEmpty()) {
            for (Long mediaId : createdMediaIds) {
                jdbcTemplate.update("DELETE FROM media_links WHERE media_id = ?", mediaId);
                jdbcTemplate.update("DELETE FROM media_files WHERE id = ?", mediaId);
            }
            createdMediaIds.clear();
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
            .email("admin-social01a-" + UUID.randomUUID() + "@test.com")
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
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roleName));
    }

    private SocialPost createPost(User author, String content, SocialPostStatus status) {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content(content)
            .status(status)
            .reactionCount(2)
            .commentCount(1)
            .shareCount(1)
            .deletedAt(status == SocialPostStatus.DELETED ? LocalDateTime.now() : null)
            .build());
        createdPostIds.add(post.getId());
        return post;
    }

    private MediaFile createAndAttachMedia(User owner, MediaEntityType entityType, Long entityId, MediaPurpose purpose) {
        return createAndAttachMedia(owner, entityType, entityId, purpose, MediaVisibility.PUBLIC, MediaStatus.ATTACHED);
    }

    private MediaFile createAndAttachMedia(
        User owner,
        MediaEntityType entityType,
        Long entityId,
        MediaPurpose purpose,
        MediaVisibility visibility,
        MediaStatus status
    ) {
        MediaFile media = mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(visibility)
            .purpose(purpose)
            .mediaType(MediaType.IMAGE)
            .storageKey("public/" + UUID.randomUUID() + ".jpg")
            .originalFilename("photo.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .snapshotProtected(false)
            .status(status)
            .uploadToken("secret-upload-token-" + UUID.randomUUID())
            .build());
        createdMediaIds.add(media.getId());

        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(media)
            .entityType(entityType)
            .entityId(entityId)
            .displayOrder(0)
            .build());
        return media;
    }

    @Test
    void customerAndSellerCannotAccessAdminSocialReadEndpoints() throws Exception {
        User customer = createUser("CUSTOMER", "Customer Read Block");
        User seller = createUser("SELLER", "Seller Read Block");
        SocialPost post = createPost(customer, "Some post", SocialPostStatus.PUBLISHED);

        String customerToken = tokenFor(customer, "ROLE_CUSTOMER");
        String sellerToken = tokenFor(seller, "ROLE_SELLER");

        for (String token : List.of(customerToken, sellerToken)) {
            mockMvc.perform(get("/api/v1/admin/social/posts")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/v1/admin/social/posts/" + post.getId())
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

            mockMvc.perform(get("/api/v1/admin/social/posts/" + post.getId() + "/comments")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        }
    }

    @Test
    void adminListPostsIncludesAllStatusesAndFiltersAccurately() throws Exception {
        User admin = createUser("ADMIN", "Admin Reviewer");
        User authorA = createUser("CUSTOMER", "Alpha Author " + UUID.randomUUID().toString().substring(0, 6));
        User authorB = createUser("CUSTOMER", "Beta Author " + UUID.randomUUID().toString().substring(0, 6));
        String uniqueToken = "kw-" + UUID.randomUUID().toString().substring(0, 8);

        SocialPost pubPost = createPost(authorA, "Published " + uniqueToken, SocialPostStatus.PUBLISHED);
        SocialPost hiddenPost = createPost(authorA, "Hidden " + uniqueToken, SocialPostStatus.HIDDEN);
        SocialPost deletedPost = createPost(authorB, "Deleted other", SocialPostStatus.DELETED);

        createAndAttachMedia(authorA, MediaEntityType.SOCIAL_POST, pubPost.getId(), MediaPurpose.SOCIAL_POST);

        socialReportRepository.saveAndFlush(SocialReport.builder()
            .targetType(SocialTargetType.POST)
            .targetId(pubPost.getId())
            .reporterUser(authorB)
            .reasonCode(SocialReportReasonCode.SPAM)
            .status(SocialReportStatus.PENDING)
            .build());

        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        // Default list includes PUBLISHED, HIDDEN, and DELETED
        mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("authorUserId", authorA.getId().toString())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", hasItem(pubPost.getId().intValue())))
            .andExpect(jsonPath("$.data.content[*].id", hasItem(hiddenPost.getId().intValue())))
            .andExpect(jsonPath("$.data.totalElements").value(2));

        // Status filter DELETED returns deletedPost
        mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("status", "DELETED")
                .param("authorUserId", authorB.getId().toString())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(deletedPost.getId()))
            .andExpect(jsonPath("$.data.content[0].status").value("DELETED"));

        // Keyword filter matches post content without losing HIDDEN posts
        mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("keyword", uniqueToken)
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(2))
            .andExpect(jsonPath("$.data.content[*].id", hasItem(pubPost.getId().intValue())))
            .andExpect(jsonPath("$.data.content[*].id", hasItem(hiddenPost.getId().intValue())));

        // hasMedia=true returns only pubPost for authorA
        mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("authorUserId", authorA.getId().toString())
                .param("hasMedia", "true")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(pubPost.getId()))
            .andExpect(jsonPath("$.data.content[0].mediaCount").value(1))
            .andExpect(jsonPath("$.data.content[0].pendingReportCount").value(1));

        // hasMedia=false returns only hiddenPost for authorA
        mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("authorUserId", authorA.getId().toString())
                .param("hasMedia", "false")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(hiddenPost.getId()));
    }

    @Test
    void paginationIsStableAndRejectsOversizedPage() throws Exception {
        User admin = createUser("ADMIN", "Admin Paginator");
        User author = createUser("CUSTOMER", "Author Paginator");

        SocialPost p1 = createPost(author, "Post 1", SocialPostStatus.PUBLISHED);
        SocialPost p2 = createPost(author, "Post 2", SocialPostStatus.HIDDEN);
        SocialPost p3 = createPost(author, "Post 3", SocialPostStatus.DELETED);

        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        MvcResult page0Res = mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("authorUserId", author.getId().toString())
                .param("page", "0")
                .param("size", "2")
                .param("sort", "oldest")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andReturn();

        MvcResult page1Res = mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("authorUserId", author.getId().toString())
                .param("page", "1")
                .param("size", "2")
                .param("sort", "oldest")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andReturn();

        JsonNode p0 = objectMapper.readTree(page0Res.getResponse().getContentAsString()).path("data").path("content");
        JsonNode p1Node = objectMapper.readTree(page1Res.getResponse().getContentAsString()).path("data").path("content");

        Set<Long> seenIds = new HashSet<>();
        seenIds.add(p0.get(0).path("id").asLong());
        seenIds.add(p0.get(1).path("id").asLong());
        seenIds.add(p1Node.get(0).path("id").asLong());
        assertThat(seenIds).containsExactlyInAnyOrder(p1.getId(), p2.getId(), p3.getId());

        mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("size", "51")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));
    }

    @Test
    void nonExistentPostReturns404AndDetailExposesSafeMetadataOnly() throws Exception {
        User admin = createUser("ADMIN", "Admin Detail");
        User author = createUser("CUSTOMER", "Author Detail");
        SocialPost hiddenPost = createPost(author, "Hidden detail content", SocialPostStatus.HIDDEN);
        createAndAttachMedia(author, MediaEntityType.SOCIAL_POST, hiddenPost.getId(), MediaPurpose.SOCIAL_POST);

        socialReportRepository.saveAndFlush(SocialReport.builder()
            .targetType(SocialTargetType.POST)
            .targetId(hiddenPost.getId())
            .reporterUser(admin)
            .reasonCode(SocialReportReasonCode.OFFENSIVE)
            .status(SocialReportStatus.PENDING)
            .build());

        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        mockMvc.perform(get("/api/v1/admin/social/posts/999999999")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/admin/social/posts/999999999/comments")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        MvcResult detailRes = mockMvc.perform(get("/api/v1/admin/social/posts/" + hiddenPost.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(hiddenPost.getId()))
            .andExpect(jsonPath("$.data.status").value("HIDDEN"))
            .andExpect(jsonPath("$.data.author.fullName").value("Author Detail"))
            .andExpect(jsonPath("$.data.pendingReportCount").value(1))
            .andExpect(jsonPath("$.data.totalReportCount").value(1))
            .andExpect(jsonPath("$.data.media.length()").value(1))
            .andReturn();

        String body = detailRes.getResponse().getContentAsString();
        assertThat(body).doesNotContain("uploadToken");
        assertThat(body).doesNotContain("claimToken");
        assertThat(body).doesNotContain("signedUrl");
        assertThat(body).doesNotContain("secret-upload-token");
    }

    @Test
    void adminCommentsReturnFullTreeIncludingHiddenAndDeletedWithoutMutatingCommentCount() throws Exception {
        User admin = createUser("ADMIN", "Admin Comment Tree");
        User author = createUser("CUSTOMER", "Comment Author");
        SocialPost post = createPost(author, "Post with comments", SocialPostStatus.HIDDEN);

        SocialComment root = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .depth(0)
            .authorUser(author)
            .content("Root visible")
            .status(SocialCommentStatus.VISIBLE)
            .build());
        SocialComment hiddenReply = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(root.getId())
            .parentCommentId(root.getId())
            .depth(1)
            .authorUser(author)
            .content("Hidden reply")
            .status(SocialCommentStatus.HIDDEN)
            .build());
        SocialComment deletedGrandReply = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(root.getId())
            .parentCommentId(hiddenReply.getId())
            .depth(2)
            .authorUser(author)
            .content("Deleted grand reply")
            .status(SocialCommentStatus.DELETED)
            .deletedAt(LocalDateTime.now())
            .build());

        createAndAttachMedia(author, MediaEntityType.SOCIAL_COMMENT, root.getId(), MediaPurpose.SOCIAL_COMMENT);

        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        MvcResult res = mockMvc.perform(get("/api/v1/admin/social/posts/" + post.getId() + "/comments")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(root.getId()))
            .andExpect(jsonPath("$.data.content[0].status").value("VISIBLE"))
            .andExpect(jsonPath("$.data.content[0].media.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].replies.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].replies[0].id").value(hiddenReply.getId()))
            .andExpect(jsonPath("$.data.content[0].replies[0].status").value("HIDDEN"))
            .andExpect(jsonPath("$.data.content[0].replies[0].replies.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].replies[0].replies[0].id").value(deletedGrandReply.getId()))
            .andExpect(jsonPath("$.data.content[0].replies[0].replies[0].status").value("DELETED"))
            .andReturn();

        assertThat(res.getResponse().getContentAsString()).doesNotContain("secret-upload-token");

        SocialPost reloaded = socialPostRepository.findById(post.getId()).orElseThrow();
        assertThat(reloaded.getCommentCount()).isEqualTo(1);
    }

    @Test
    void moderationLogsIncludeActorNameAndTargetAuthorName() throws Exception {
        User admin = createUser("ADMIN", "Moderator Name");
        User author = createUser("CUSTOMER", "Target Author Name");
        SocialPost post = createPost(author, "Moderated post", SocialPostStatus.HIDDEN);

        socialModerationLogRepository.saveAndFlush(SocialModerationLog.builder()
            .targetType(SocialTargetType.POST)
            .targetId(post.getId())
            .targetAuthorUser(author)
            .actorUser(admin)
            .action(SocialModerationAction.HIDE)
            .statusBefore("PUBLISHED")
            .statusAfter("HIDDEN")
            .reason("Test log names")
            .build());

        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        mockMvc.perform(get("/api/v1/admin/social/moderation-logs")
                .param("targetType", "POST")
                .param("targetId", post.getId().toString())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].actorUserId").value(admin.getId()))
            .andExpect(jsonPath("$.data.content[0].actorName").value("Moderator Name"))
            .andExpect(jsonPath("$.data.content[0].targetAuthorUserId").value(author.getId()))
            .andExpect(jsonPath("$.data.content[0].targetAuthorName").value("Target Author Name"));
    }

    @Test
    void hasMediaFilterIsConsistentWithMediaCountAndDetailWhenMediaIsNotValid() throws Exception {
        User admin = createUser("ADMIN", "Admin Media Consistency");
        User author = createUser("CUSTOMER", "Author Media Consistency");

        SocialPost validMediaPost = createPost(author, "Valid media post", SocialPostStatus.PUBLISHED);
        createAndAttachMedia(
            author,
            MediaEntityType.SOCIAL_POST,
            validMediaPost.getId(),
            MediaPurpose.SOCIAL_POST,
            MediaVisibility.PUBLIC,
            MediaStatus.ATTACHED
        );

        SocialPost pendingDeletePost = createPost(author, "Pending delete media post", SocialPostStatus.PUBLISHED);
        createAndAttachMedia(
            author,
            MediaEntityType.SOCIAL_POST,
            pendingDeletePost.getId(),
            MediaPurpose.SOCIAL_POST,
            MediaVisibility.PUBLIC,
            MediaStatus.PENDING_DELETE
        );

        SocialPost privateMediaPost = createPost(author, "Private media post", SocialPostStatus.PUBLISHED);
        createAndAttachMedia(
            author,
            MediaEntityType.SOCIAL_POST,
            privateMediaPost.getId(),
            MediaPurpose.SOCIAL_POST,
            MediaVisibility.PRIVATE,
            MediaStatus.ATTACHED
        );

        SocialPost wrongPurposePost = createPost(author, "Wrong purpose media post", SocialPostStatus.PUBLISHED);
        createAndAttachMedia(
            author,
            MediaEntityType.SOCIAL_POST,
            wrongPurposePost.getId(),
            MediaPurpose.PRODUCT_IMAGE,
            MediaVisibility.PUBLIC,
            MediaStatus.ATTACHED
        );

        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        // hasMedia=true must only return validMediaPost
        mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("authorUserId", author.getId().toString())
                .param("hasMedia", "true")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(validMediaPost.getId()))
            .andExpect(jsonPath("$.data.content[0].mediaCount").value(1));

        // hasMedia=false must return the 3 posts with non-eligible MediaLinks, each with mediaCount=0
        mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("authorUserId", author.getId().toString())
                .param("hasMedia", "false")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(3))
            .andExpect(jsonPath("$.data.content[*].id", hasItem(pendingDeletePost.getId().intValue())))
            .andExpect(jsonPath("$.data.content[*].id", hasItem(privateMediaPost.getId().intValue())))
            .andExpect(jsonPath("$.data.content[*].id", hasItem(wrongPurposePost.getId().intValue())))
            .andExpect(jsonPath("$.data.content[0].mediaCount").value(0))
            .andExpect(jsonPath("$.data.content[1].mediaCount").value(0))
            .andExpect(jsonPath("$.data.content[2].mediaCount").value(0));

        // Detail endpoint for each non-eligible post must also return empty media list
        for (SocialPost nonEligiblePost : List.of(pendingDeletePost, privateMediaPost, wrongPurposePost)) {
            mockMvc.perform(get("/api/v1/admin/social/posts/" + nonEligiblePost.getId())
                    .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.media.length()").value(0));
        }
    }

    @Test
    void listPostsReturnsOrderedMediaPreviewsCappedAtFourWithTrueMediaCount() throws Exception {
        User admin = createUser("ADMIN", "Preview Admin");
        User author = createUser("CUSTOMER", "Preview Author");

        SocialPost noMediaPost = createPost(author, "Post without media", SocialPostStatus.PUBLISHED);
        SocialPost fiveMediaPost = createPost(author, "Post with five media", SocialPostStatus.PUBLISHED);

        List<Long> expectedOrder = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            MediaType mType = (i == 1) ? MediaType.VIDEO : MediaType.IMAGE;
            String mime = (i == 1) ? "video/mp4" : "image/jpeg";
            String ext = (i == 1) ? ".mp4" : ".jpg";
            MediaFile media = mediaFileRepository.saveAndFlush(MediaFile.builder()
                .owner(author)
                .storageProvider(StorageProviderType.CLOUDFLARE_R2)
                .visibility(MediaVisibility.PUBLIC)
                .purpose(MediaPurpose.SOCIAL_POST)
                .mediaType(mType)
                .storageKey("public/preview-" + i + "-" + UUID.randomUUID() + ext)
                .originalFilename("file-" + i + ext)
                .mimeType(mime)
                .sizeBytes(1024L)
                .snapshotProtected(false)
                .status(MediaStatus.ATTACHED)
                .uploadToken("secret-upload-" + UUID.randomUUID())
                .build());
            createdMediaIds.add(media.getId());
            mediaLinkRepository.saveAndFlush(MediaLink.builder()
                .media(media)
                .entityType(MediaEntityType.SOCIAL_POST)
                .entityId(fiveMediaPost.getId())
                .displayOrder(i)
                .build());
            if (i < 4) {
                expectedOrder.add(media.getId());
            }
        }

        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        String responseBody = mockMvc.perform(get("/api/v1/admin/social/posts")
                .param("authorUserId", author.getId().toString())
                .param("size", "10")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(2))
            .andExpect(jsonPath("$.data.content[?(@.id == " + noMediaPost.getId() + ")].mediaCount", hasItem(0)))
            .andExpect(jsonPath("$.data.content[?(@.id == " + fiveMediaPost.getId() + ")].mediaCount", hasItem(5)))
            .andReturn()
            .getResponse()
            .getContentAsString();

        assertThat(responseBody).doesNotContain("uploadToken", "secret-upload-", "storageKey", "claimToken");

        JsonNode content = objectMapper.readTree(responseBody).path("data").path("content");
        JsonNode fiveNode = null;
        JsonNode zeroNode = null;
        for (JsonNode node : content) {
            if (node.path("id").asLong() == fiveMediaPost.getId()) {
                fiveNode = node;
            } else if (node.path("id").asLong() == noMediaPost.getId()) {
                zeroNode = node;
            }
        }
        assertThat(zeroNode).isNotNull();
        assertThat(zeroNode.path("mediaPreviews")).isEmpty();

        assertThat(fiveNode).isNotNull();
        JsonNode previews = fiveNode.path("mediaPreviews");
        assertThat(previews).hasSize(4);
        assertThat(previews.get(0).path("mediaId").asLong()).isEqualTo(expectedOrder.get(0));
        assertThat(previews.get(0).path("displayOrder").asInt()).isEqualTo(0);
        assertThat(previews.get(0).path("mediaType").asText()).isEqualTo("IMAGE");
        assertThat(previews.get(0).path("url").asText()).isNotBlank();
        assertThat(previews.get(1).path("mediaId").asLong()).isEqualTo(expectedOrder.get(1));
        assertThat(previews.get(1).path("mediaType").asText()).isEqualTo("VIDEO");
        assertThat(previews.get(1).path("mimeType").asText()).isEqualTo("video/mp4");
        assertThat(previews.get(2).path("mediaId").asLong()).isEqualTo(expectedOrder.get(2));
        assertThat(previews.get(3).path("mediaId").asLong()).isEqualTo(expectedOrder.get(3));
    }
}
