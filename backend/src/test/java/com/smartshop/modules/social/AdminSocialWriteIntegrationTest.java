package com.smartshop.modules.social;

import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AdminSocialWriteIntegrationTest {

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
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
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
                jdbcTemplate.update("DELETE FROM media_delete_outbox WHERE media_id = ?", mediaId);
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
            .email("admin-social01b-" + UUID.randomUUID() + "@test.com")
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

    private SocialPost createPost(User author, String content, SocialPostStatus status, LocalDateTime createdAt) {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content(content)
            .status(status)
            .createdAt(createdAt)
            .updatedAt(createdAt)
            .deletedAt(status == SocialPostStatus.DELETED ? createdAt : null)
            .build());
        createdPostIds.add(post.getId());
        return post;
    }

    private MediaFile createAndAttachMedia(
        User owner,
        MediaEntityType entityType,
        Long entityId,
        MediaPurpose purpose,
        boolean snapshotProtected
    ) {
        MediaFile media = mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(com.smartshop.modules.media.entity.MediaType.IMAGE)
            .storageKey("public/" + UUID.randomUUID() + ".jpg")
            .originalFilename("photo.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .snapshotProtected(snapshotProtected)
            .status(MediaStatus.ATTACHED)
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
    void customerAndSellerCannotCallAdminWriteEndpoints() throws Exception {
        User customer = createUser("CUSTOMER", "Customer Block");
        User seller = createUser("SELLER", "Seller Block");
        SocialPost post = createPost(customer, "Post 1", SocialPostStatus.PUBLISHED, LocalDateTime.now());

        String customerToken = tokenFor(customer, "ROLE_CUSTOMER");
        String sellerToken = tokenFor(seller, "ROLE_SELLER");

        for (String token : List.of(customerToken, sellerToken)) {
            mockMvc.perform(delete("/api/v1/admin/social/posts/" + post.getId())
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

            mockMvc.perform(put("/api/v1/admin/social/posts/" + post.getId() + "/pin")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"pinned\":true}")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

            mockMvc.perform(put("/api/v1/admin/social/posts/" + post.getId() + "/priority")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"priorityLevel\":10}")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/v1/admin/social/posts/" + post.getId() + "/priority/reset")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        }
    }

    @Test
    void adminDeletePostSoftDeletesPreservesReportsLogsAndEnqueuesSafeMediaCleanup() throws Exception {
        User admin = createUser("ADMIN", "Admin Deleter");
        User author = createUser("CUSTOMER", "Author Post");
        User reporter = createUser("CUSTOMER", "Reporter Post");

        SocialPost post = createPost(author, "Post to delete", SocialPostStatus.PUBLISHED, LocalDateTime.now());
        post.setPinned(true);
        post.setPriorityLevel(500);
        socialPostRepository.saveAndFlush(post);

        SocialComment comment = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .depth(0)
            .authorUser(author)
            .content("Comment with media")
            .status(SocialCommentStatus.VISIBLE)
            .build());

        MediaFile postMediaNormal = createAndAttachMedia(author, MediaEntityType.SOCIAL_POST, post.getId(), MediaPurpose.SOCIAL_POST, false);
        MediaFile postMediaSnapshot = createAndAttachMedia(author, MediaEntityType.SOCIAL_POST, post.getId(), MediaPurpose.SOCIAL_POST, true);
        MediaFile commentMedia = createAndAttachMedia(author, MediaEntityType.SOCIAL_COMMENT, comment.getId(), MediaPurpose.SOCIAL_COMMENT, false);

        SocialReport report = socialReportRepository.saveAndFlush(SocialReport.builder()
            .targetType(SocialTargetType.POST)
            .targetId(post.getId())
            .reporterUser(reporter)
            .reasonCode(SocialReportReasonCode.SPAM)
            .status(SocialReportStatus.PENDING)
            .build());

        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        // Non-existent post -> 404
        mockMvc.perform(delete("/api/v1/admin/social/posts/999999999")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        // Admin delete post -> 200 + ADMIN_DELETE_POST log
        mockMvc.perform(delete("/api/v1/admin/social/posts/" + post.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Violation\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.action").value("ADMIN_DELETE_POST"))
            .andExpect(jsonPath("$.data.statusBefore").value("PUBLISHED"))
            .andExpect(jsonPath("$.data.statusAfter").value("DELETED"))
            .andExpect(jsonPath("$.data.reason").value("Violation"));

        // Repeated delete -> 409 POST_ALREADY_DELETED
        mockMvc.perform(delete("/api/v1/admin/social/posts/" + post.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("POST_ALREADY_DELETED"));

        SocialPost deletedPost = socialPostRepository.findById(post.getId()).orElseThrow();
        assertThat(deletedPost.getStatus()).isEqualTo(SocialPostStatus.DELETED);
        assertThat(deletedPost.getDeletedAt()).isNotNull();
        assertThat(deletedPost.isPinned()).isFalse();
        assertThat(deletedPost.getPriorityLevel()).isZero();

        // Reports & moderation logs preserved
        assertThat(socialReportRepository.findById(report.getId())).isPresent();
        List<SocialModerationLog> logs = socialModerationLogRepository
            .findFiltered(SocialTargetType.POST, post.getId(), admin.getId(), org.springframework.data.domain.PageRequest.of(0, 10))
            .getContent();
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).getAction()).isEqualTo(SocialModerationAction.ADMIN_DELETE_POST);

        // Media links detached; normal media queued in outbox; snapshot-protected media RETAINED; R2 NOT called directly
        assertThat(mediaLinkRepository.existsByMediaId(postMediaNormal.getId())).isFalse();
        assertThat(mediaLinkRepository.existsByMediaId(postMediaSnapshot.getId())).isFalse();
        assertThat(mediaLinkRepository.existsByMediaId(commentMedia.getId())).isFalse();

        assertThat(mediaFileRepository.findById(postMediaNormal.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(mediaFileRepository.findById(commentMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(mediaFileRepository.findById(postMediaSnapshot.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.RETAINED);

        assertThat(outboxRepository.findByMediaId(postMediaNormal.getId())).isPresent()
            .get().satisfies(o -> assertThat(o.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING));
        assertThat(outboxRepository.findByMediaId(commentMedia.getId())).isPresent();
        assertThat(outboxRepository.findByMediaId(postMediaSnapshot.getId())).isEmpty();

        verify(storageProvider, never()).deleteObject(any(), anyString());
    }

    @Test
    void adminDeleteCommentHandlesSubtreeCommentCountMediaAndConcurrency() throws Exception {
        User admin1 = createUser("ADMIN", "Admin 1");
        User admin2 = createUser("ADMIN", "Admin 2");
        User author = createUser("CUSTOMER", "Comment Author");
        SocialPost post = createPost(author, "Post for comment delete", SocialPostStatus.PUBLISHED, LocalDateTime.now());
        post.setCommentCount(2); // root (VISIBLE) + visibleChild (VISIBLE); hiddenChild is already excluded
        socialPostRepository.saveAndFlush(post);

        SocialComment root = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .depth(0)
            .authorUser(author)
            .content("Root comment")
            .status(SocialCommentStatus.VISIBLE)
            .build());
        SocialComment visibleChild = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(root.getId())
            .parentCommentId(root.getId())
            .depth(1)
            .authorUser(author)
            .content("Visible child")
            .status(SocialCommentStatus.VISIBLE)
            .build());
        SocialComment hiddenChild = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(root.getId())
            .parentCommentId(root.getId())
            .depth(1)
            .authorUser(author)
            .content("Hidden child")
            .status(SocialCommentStatus.HIDDEN)
            .build());

        MediaFile childMedia = createAndAttachMedia(author, MediaEntityType.SOCIAL_COMMENT, visibleChild.getId(), MediaPurpose.SOCIAL_COMMENT, false);

        String token1 = tokenFor(admin1, "ROLE_ADMIN");
        String token2 = tokenFor(admin2, "ROLE_ADMIN");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Future<Integer> f1 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(delete("/api/v1/admin/social/comments/" + root.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reason\":\"Concurrent delete 1\"}")
                    .header("Authorization", "Bearer " + token1))
                .andReturn().getResponse().getStatus();
        });

        Future<Integer> f2 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(delete("/api/v1/admin/social/comments/" + root.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reason\":\"Concurrent delete 2\"}")
                    .header("Authorization", "Bearer " + token2))
                .andReturn().getResponse().getStatus();
        });

        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        int s1 = f1.get(15, TimeUnit.SECONDS);
        int s2 = f2.get(15, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(List.of(s1, s2)).containsExactlyInAnyOrder(200, 409);

        SocialPost reloadedPost = socialPostRepository.findById(post.getId()).orElseThrow();
        assertThat(reloadedPost.getCommentCount()).isZero();

        assertThat(socialCommentRepository.findById(root.getId()).orElseThrow().getStatus()).isEqualTo(SocialCommentStatus.DELETED);
        assertThat(socialCommentRepository.findById(visibleChild.getId()).orElseThrow().getStatus()).isEqualTo(SocialCommentStatus.DELETED);
        assertThat(socialCommentRepository.findById(hiddenChild.getId()).orElseThrow().getStatus()).isEqualTo(SocialCommentStatus.DELETED);

        assertThat(mediaLinkRepository.existsByMediaId(childMedia.getId())).isFalse();
        assertThat(mediaFileRepository.findById(childMedia.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
    }

    @Test
    void pinPriorityValidationResetAndAuditLogWorkCorrectly() throws Exception {
        User admin = createUser("ADMIN", "Admin Priority");
        User author = createUser("CUSTOMER", "Author Priority");
        SocialPost post = createPost(author, "Priority post", SocialPostStatus.PUBLISHED, LocalDateTime.now());
        SocialPost hiddenPost = createPost(author, "Hidden post", SocialPostStatus.HIDDEN, LocalDateTime.now());
        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        // Invalid priorityLevel > 1000 or < 0 -> 400
        mockMvc.perform(put("/api/v1/admin/social/posts/" + post.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"priorityLevel\":1001}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/admin/social/posts/" + post.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"priorityLevel\":-1}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isBadRequest());

        // Past priorityUntil -> 400 INVALID_PRIORITY_UNTIL
        mockMvc.perform(put("/api/v1/admin/social/posts/" + post.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"priorityLevel\":100,\"priorityUntil\":\"2020-01-01T00:00:00\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PRIORITY_UNTIL"));

        // Hidden post cannot be pinned -> 409 POST_HIDDEN_CANNOT_PRIORITIZE
        mockMvc.perform(put("/api/v1/admin/social/posts/" + hiddenPost.getId() + "/pin")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pinned\":true}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("POST_HIDDEN_CANNOT_PRIORITIZE"));

        // Pin post -> 200
        mockMvc.perform(put("/api/v1/admin/social/posts/" + post.getId() + "/pin")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pinned\":true,\"reason\":\"Featured\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.pinned").value(true))
            .andExpect(jsonPath("$.data.priorityActive").value(true));

        // Update priorityLevel=250 with priorityUntil=NULL -> 200
        mockMvc.perform(put("/api/v1/admin/social/posts/" + post.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"priorityLevel\":250,\"clearPriorityUntil\":true,\"reason\":\"Boost\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.pinned").value(true))
            .andExpect(jsonPath("$.data.priorityLevel").value(250))
            .andExpect(jsonPath("$.data.priorityUntil").isEmpty());

        // Reset -> pinned=false, priorityLevel=0, priorityUntil=null
        mockMvc.perform(post("/api/v1/admin/social/posts/" + post.getId() + "/priority/reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"End campaign\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.pinned").value(false))
            .andExpect(jsonPath("$.data.priorityLevel").value(0))
            .andExpect(jsonPath("$.data.priorityActive").value(false));

        List<SocialModerationLog> logs = socialModerationLogRepository
            .findFiltered(SocialTargetType.POST, post.getId(), admin.getId(), org.springframework.data.domain.PageRequest.of(0, 10))
            .getContent();
        assertThat(logs).extracting(SocialModerationLog::getAction)
            .contains(SocialModerationAction.PIN_POST, SocialModerationAction.UPDATE_PRIORITY, SocialModerationAction.RESET_PRIORITY);
    }

    @Test
    void rankedAndLatestFeedsRespectPinPriorityExpiryAndLeaveProfileFeedUnchanged() throws Exception {
        User author = createUser("CUSTOMER", "Feed Sorting Author");
        LocalDateTime now = LocalDateTime.now();

        // Older post, pinned + priority 50 (active)
        SocialPost pinnedLow = createPost(author, "Pinned low", SocialPostStatus.PUBLISHED, now.minusDays(5));
        pinnedLow.setPinned(true);
        pinnedLow.setPriorityLevel(50);
        socialPostRepository.saveAndFlush(pinnedLow);

        // Older post, pinned + priority 300 (active) -> MUST be #1 in RANKED & LATEST
        SocialPost pinnedHigh = createPost(author, "Pinned high", SocialPostStatus.PUBLISHED, now.minusDays(10));
        pinnedHigh.setPinned(true);
        pinnedHigh.setPriorityLevel(300);
        pinnedHigh.setPriorityUntil(now.plusDays(1));
        socialPostRepository.saveAndFlush(pinnedHigh);

        // Unpinned post with expired pin -> MUST fall back to normal unpinned order!
        SocialPost expiredPin = createPost(author, "Expired pin", SocialPostStatus.PUBLISHED, now.minusDays(8));
        expiredPin.setPinned(true);
        expiredPin.setPriorityLevel(999);
        expiredPin.setPriorityUntil(now.minusMinutes(5));
        socialPostRepository.saveAndFlush(expiredPin);

        // Newer normal post -> #3 in LATEST (after pinnedHigh, pinnedLow)
        SocialPost newestNormal = createPost(author, "Newest normal", SocialPostStatus.PUBLISHED, now.minusMinutes(1));

        // Hidden pinned post -> MUST NEVER appear in public feeds
        SocialPost hiddenPinned = createPost(author, "Hidden pinned", SocialPostStatus.HIDDEN, now);
        hiddenPinned.setPinned(true);
        hiddenPinned.setPriorityLevel(1000);
        socialPostRepository.saveAndFlush(hiddenPinned);

        // LATEST feed (page 0 size 2, page 1 size 2) -> pinnedHigh, pinnedLow, newestNormal, expiredPin
        MvcResult latestPage0 = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "LATEST")
                .param("page", "0")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode l0 = objectMapper.readTree(latestPage0.getResponse().getContentAsString()).path("data").path("content");
        assertThat(l0.get(0).path("id").asLong()).isEqualTo(pinnedHigh.getId());
        assertThat(l0.get(1).path("id").asLong()).isEqualTo(pinnedLow.getId());

        // RANKED feed -> pinnedHigh, pinnedLow come before newestNormal and expiredPin
        MvcResult rankedPage0 = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "RANKED")
                .param("page", "0")
                .param("size", "4"))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode r0 = objectMapper.readTree(rankedPage0.getResponse().getContentAsString()).path("data").path("content");
        assertThat(r0.get(0).path("id").asLong()).isEqualTo(pinnedHigh.getId());
        assertThat(r0.get(1).path("id").asLong()).isEqualTo(pinnedLow.getId());
        List<Long> rankedIds = new ArrayList<>();
        r0.forEach(n -> rankedIds.add(n.path("id").asLong()));
        assertThat(rankedIds).doesNotContain(hiddenPinned.getId());

        // Profile feed (authorUserId set) -> MUST NOT prioritize pinned posts; newestNormal comes first!
        MvcResult profileFeed = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "LATEST")
                .param("authorUserId", author.getId().toString())
                .param("page", "0")
                .param("size", "4"))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode pf = objectMapper.readTree(profileFeed.getResponse().getContentAsString()).path("data").path("content");
        assertThat(pf.get(0).path("id").asLong()).isEqualTo(newestNormal.getId());
        assertThat(pf.get(1).path("id").asLong()).isEqualTo(pinnedLow.getId());
        assertThat(pf.get(2).path("id").asLong()).isEqualTo(expiredPin.getId());
        assertThat(pf.get(3).path("id").asLong()).isEqualTo(pinnedHigh.getId());
    }

    @Test
    void latestFeedPaginationWithPinPriorityHasNoDuplicatesOrMissingPosts() throws Exception {
        long baselineTotal = objectMapper.readTree(
            mockMvc.perform(get("/api/v1/social/feed")
                    .param("sort", "LATEST")
                    .param("page", "0")
                    .param("size", "1"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()
        ).path("data").path("totalElements").asLong();

        User author = createUser("CUSTOMER", "Latest Paginator");
        LocalDateTime now = LocalDateTime.now();

        SocialPost pinnedHigh = createPost(author, "Latest pinned high", SocialPostStatus.PUBLISHED, now.minusDays(10));
        pinnedHigh.setPinned(true);
        pinnedHigh.setPriorityLevel(400);
        socialPostRepository.saveAndFlush(pinnedHigh);

        SocialPost pinnedLow = createPost(author, "Latest pinned low", SocialPostStatus.PUBLISHED, now.minusDays(2));
        pinnedLow.setPinned(true);
        pinnedLow.setPriorityLevel(100);
        socialPostRepository.saveAndFlush(pinnedLow);

        SocialPost newestNormal = createPost(author, "Latest newest normal", SocialPostStatus.PUBLISHED, now.minusMinutes(1));

        SocialPost expiredPin = createPost(author, "Latest expired pin", SocialPostStatus.PUBLISHED, now.minusDays(5));
        expiredPin.setPinned(true);
        expiredPin.setPriorityLevel(999);
        expiredPin.setPriorityUntil(now.minusMinutes(1));
        socialPostRepository.saveAndFlush(expiredPin);

        // Hidden and Deleted pinned posts must not be counted or returned
        SocialPost hiddenPinned = createPost(author, "Latest hidden pinned", SocialPostStatus.HIDDEN, now);
        hiddenPinned.setPinned(true);
        hiddenPinned.setPriorityLevel(1000);
        socialPostRepository.saveAndFlush(hiddenPinned);

        SocialPost deletedPinned = createPost(author, "Latest deleted pinned", SocialPostStatus.DELETED, now);
        deletedPinned.setPinned(true);
        deletedPinned.setPriorityLevel(1000);
        socialPostRepository.saveAndFlush(deletedPinned);

        MvcResult page0Res = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "LATEST")
                .param("page", "0")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andReturn();
        MvcResult page1Res = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "LATEST")
                .param("page", "1")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andReturn();

        JsonNode data0 = objectMapper.readTree(page0Res.getResponse().getContentAsString()).path("data");
        JsonNode data1 = objectMapper.readTree(page1Res.getResponse().getContentAsString()).path("data");

        long expectedTotal = baselineTotal + 4;
        int expectedTotalPages = (int) Math.ceil((double) expectedTotal / 2);
        assertThat(data0.path("totalElements").asLong()).isEqualTo(expectedTotal);
        assertThat(data0.path("totalPages").asInt()).isEqualTo(expectedTotalPages);
        assertThat(data1.path("totalElements").asLong()).isEqualTo(expectedTotal);
        assertThat(data1.path("totalPages").asInt()).isEqualTo(expectedTotalPages);

        List<Long> page0Ids = new ArrayList<>();
        data0.path("content").forEach(n -> page0Ids.add(n.path("id").asLong()));
        List<Long> page1Ids = new ArrayList<>();
        data1.path("content").forEach(n -> page1Ids.add(n.path("id").asLong()));

        // Page 0: pinnedHigh, pinnedLow
        assertThat(page0Ids).containsExactly(pinnedHigh.getId(), pinnedLow.getId());
        // Page 1 must not duplicate any ID from Page 0 and must not contain expiredPin ahead of unpinned newer posts
        assertThat(page1Ids).isNotEmpty();
        assertThat(page1Ids).doesNotContainAnyElementsOf(page0Ids);

        List<Long> allIds = new ArrayList<>(page0Ids);
        allIds.addAll(page1Ids);
        for (int p = 2; p < expectedTotalPages; p++) {
            JsonNode dp = objectMapper.readTree(
                mockMvc.perform(get("/api/v1/social/feed")
                        .param("sort", "LATEST")
                        .param("page", String.valueOf(p))
                        .param("size", "2"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()
            ).path("data").path("content");
            dp.forEach(n -> allIds.add(n.path("id").asLong()));
        }

        assertThat(allIds).hasSize((int) expectedTotal);
        assertThat(allIds).doesNotHaveDuplicates();
        assertThat(allIds).contains(pinnedHigh.getId(), pinnedLow.getId(), newestNormal.getId(), expiredPin.getId());
        assertThat(allIds.stream().filter(id -> id.equals(pinnedHigh.getId())).count()).isEqualTo(1);
        assertThat(allIds.stream().filter(id -> id.equals(pinnedLow.getId())).count()).isEqualTo(1);
        assertThat(allIds.stream().filter(id -> id.equals(newestNormal.getId())).count()).isEqualTo(1);
        assertThat(allIds.stream().filter(id -> id.equals(expiredPin.getId())).count()).isEqualTo(1);
        assertThat(allIds).doesNotContain(hiddenPinned.getId(), deletedPinned.getId());
        assertThat(allIds.indexOf(pinnedHigh.getId())).isLessThan(allIds.indexOf(pinnedLow.getId()));
        assertThat(allIds.indexOf(pinnedLow.getId())).isLessThan(allIds.indexOf(newestNormal.getId()));
        assertThat(allIds.indexOf(newestNormal.getId())).isLessThan(allIds.indexOf(expiredPin.getId()));
    }

    @Test
    void rankedFeedPaginationWithPinPriorityRespectsRankingTieBreakerAndCutoff() throws Exception {
        long baselineRankedTotal = objectMapper.readTree(
            mockMvc.perform(get("/api/v1/social/feed")
                    .param("sort", "RANKED")
                    .param("page", "0")
                    .param("size", "1"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()
        ).path("data").path("totalElements").asLong();

        User author = createUser("CUSTOMER", "Ranked Paginator");
        LocalDateTime now = LocalDateTime.now();

        // Group 1 (pinned, priorityLevel=300): tie-breaker by RANKED score (reactionCount=25 > reactionCount=0)
        SocialPost pinnedSameHighScore = createPost(author, "Pinned 300 high score", SocialPostStatus.PUBLISHED, now.minusDays(5));
        pinnedSameHighScore.setPinned(true);
        pinnedSameHighScore.setPriorityLevel(300);
        pinnedSameHighScore.setReactionCount(25);
        socialPostRepository.saveAndFlush(pinnedSameHighScore);

        SocialPost pinnedSameLowScore = createPost(author, "Pinned 300 low score", SocialPostStatus.PUBLISHED, now.minusDays(5));
        pinnedSameLowScore.setPinned(true);
        pinnedSameLowScore.setPriorityLevel(300);
        pinnedSameLowScore.setReactionCount(0);
        socialPostRepository.saveAndFlush(pinnedSameLowScore);

        // Group 2 (pinned, priorityLevel=100, created outside 30d window -> still included because active pin!)
        SocialPost pinnedOldLowerPriority = createPost(author, "Pinned 100 old", SocialPostStatus.PUBLISHED, now.minusDays(45));
        pinnedOldLowerPriority.setPinned(true);
        pinnedOldLowerPriority.setPriorityLevel(100);
        pinnedOldLowerPriority.setPriorityUntil(now.plusDays(2));
        socialPostRepository.saveAndFlush(pinnedOldLowerPriority);

        // Group 3 (unpinned, within 30d window, high score)
        SocialPost unpinnedWithinCutoff = createPost(author, "Unpinned within cutoff", SocialPostStatus.PUBLISHED, now.minusHours(1));
        unpinnedWithinCutoff.setReactionCount(10);
        socialPostRepository.saveAndFlush(unpinnedWithinCutoff);

        // Outside 30d cutoff and NOT pinned (expired pin) -> MUST be excluded from RANKED
        SocialPost expiredOutsideCutoff = createPost(author, "Expired outside cutoff", SocialPostStatus.PUBLISHED, now.minusDays(45));
        expiredOutsideCutoff.setPinned(true);
        expiredOutsideCutoff.setPriorityLevel(999);
        expiredOutsideCutoff.setPriorityUntil(now.minusMinutes(10));
        socialPostRepository.saveAndFlush(expiredOutsideCutoff);

        // Hidden & Deleted pinned -> MUST be excluded
        SocialPost hiddenPinned = createPost(author, "Ranked hidden pinned", SocialPostStatus.HIDDEN, now);
        hiddenPinned.setPinned(true);
        hiddenPinned.setPriorityLevel(1000);
        socialPostRepository.saveAndFlush(hiddenPinned);

        SocialPost deletedPinned = createPost(author, "Ranked deleted pinned", SocialPostStatus.DELETED, now);
        deletedPinned.setPinned(true);
        deletedPinned.setPriorityLevel(1000);
        socialPostRepository.saveAndFlush(deletedPinned);

        MvcResult page0Res = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "RANKED")
                .param("page", "0")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andReturn();
        MvcResult page1Res = mockMvc.perform(get("/api/v1/social/feed")
                .param("sort", "RANKED")
                .param("page", "1")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andReturn();

        JsonNode data0 = objectMapper.readTree(page0Res.getResponse().getContentAsString()).path("data");
        JsonNode data1 = objectMapper.readTree(page1Res.getResponse().getContentAsString()).path("data");

        long expectedTotal = baselineRankedTotal + 4;
        int expectedTotalPages = (int) Math.ceil((double) expectedTotal / 2);
        assertThat(data0.path("totalElements").asLong()).isEqualTo(expectedTotal);
        assertThat(data0.path("totalPages").asInt()).isEqualTo(expectedTotalPages);
        assertThat(data1.path("totalElements").asLong()).isEqualTo(expectedTotal);
        assertThat(data1.path("totalPages").asInt()).isEqualTo(expectedTotalPages);

        List<Long> page0Ids = new ArrayList<>();
        data0.path("content").forEach(n -> page0Ids.add(n.path("id").asLong()));
        List<Long> page1Ids = new ArrayList<>();
        data1.path("content").forEach(n -> page1Ids.add(n.path("id").asLong()));

        // Page 0: pinnedSameHighScore (#1 by RANKED tie-breaker), pinnedSameLowScore (#2)
        assertThat(page0Ids).containsExactly(pinnedSameHighScore.getId(), pinnedSameLowScore.getId());
        // Page 1: starts with pinnedOldLowerPriority (#3), then unpinnedWithinCutoff (#4)
        assertThat(page1Ids).doesNotContainAnyElementsOf(page0Ids);
        assertThat(page1Ids.get(0)).isEqualTo(pinnedOldLowerPriority.getId());
        assertThat(page1Ids.get(1)).isEqualTo(unpinnedWithinCutoff.getId());

        // Traverse all remaining pages up to expectedTotalPages - 1
        List<Long> allIds = new ArrayList<>(page0Ids);
        allIds.addAll(page1Ids);
        for (int p = 2; p < expectedTotalPages; p++) {
            JsonNode dp = objectMapper.readTree(
                mockMvc.perform(get("/api/v1/social/feed")
                        .param("sort", "RANKED")
                        .param("page", String.valueOf(p))
                        .param("size", "2"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString()
            ).path("data").path("content");
            dp.forEach(n -> allIds.add(n.path("id").asLong()));
        }

        assertThat(allIds).hasSize((int) expectedTotal);
        assertThat(allIds).doesNotHaveDuplicates();
        assertThat(allIds).contains(
            pinnedSameHighScore.getId(),
            pinnedSameLowScore.getId(),
            pinnedOldLowerPriority.getId(),
            unpinnedWithinCutoff.getId()
        );
        assertThat(allIds.stream().filter(id -> id.equals(pinnedSameHighScore.getId())).count()).isEqualTo(1);
        assertThat(allIds.stream().filter(id -> id.equals(pinnedSameLowScore.getId())).count()).isEqualTo(1);
        assertThat(allIds.stream().filter(id -> id.equals(pinnedOldLowerPriority.getId())).count()).isEqualTo(1);
        assertThat(allIds.stream().filter(id -> id.equals(unpinnedWithinCutoff.getId())).count()).isEqualTo(1);
        assertThat(allIds).doesNotContain(expiredOutsideCutoff.getId(), hiddenPinned.getId(), deletedPinned.getId());
        assertThat(allIds.indexOf(pinnedSameHighScore.getId())).isLessThan(allIds.indexOf(pinnedSameLowScore.getId()));
        assertThat(allIds.indexOf(pinnedSameLowScore.getId())).isLessThan(allIds.indexOf(pinnedOldLowerPriority.getId()));
        assertThat(allIds.indexOf(pinnedOldLowerPriority.getId())).isLessThan(allIds.indexOf(unpinnedWithinCutoff.getId()));
    }
}
