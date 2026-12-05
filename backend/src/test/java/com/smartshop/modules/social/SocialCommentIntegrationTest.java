package com.smartshop.modules.social;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.repository.SocialCommentRepository;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SocialCommentIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper();
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private SocialPostRepository socialPostRepository;
    @Autowired private SocialCommentRepository socialCommentRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @MockitoBean private StorageProvider storageProvider;

    private MockMvc mockMvc;
    private final List<Long> createdPostIds = new ArrayList<>();
    private final List<Long> createdModLogIds = new ArrayList<>();
    private final List<Long> createdMediaIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.test.smartshop/" + inv.getArgument(0));
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    @AfterEach
    void tearDown() {
        if (!createdPostIds.isEmpty()) {
            for (Long postId : createdPostIds) {
                jdbcTemplate.update(
                    "DELETE r FROM social_comment_reactions r INNER JOIN social_comments c ON r.comment_id = c.id WHERE c.post_id = ?",
                    postId
                );
                jdbcTemplate.update(
                    "UPDATE social_comments SET root_comment_id = NULL, parent_comment_id = NULL WHERE post_id = ?",
                    postId
                );
                jdbcTemplate.update("DELETE FROM social_comments WHERE post_id = ?", postId);
            }
            for (Long modLogId : createdModLogIds) {
                jdbcTemplate.update("DELETE FROM social_moderation_logs WHERE id = ?", modLogId);
            }
            createdModLogIds.clear();
            socialPostRepository.deleteAllById(createdPostIds);
            createdPostIds.clear();
        }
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
            .email("social04-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .avatarUrl("https://cdn.example.com/" + roleName.toLowerCase() + ".png")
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
            .content("Social 04 post " + UUID.randomUUID())
            .status(status)
            .deletedAt(status == SocialPostStatus.DELETED ? LocalDateTime.now() : null)
            .build());
        createdPostIds.add(post.getId());
        return post;
    }

    private Long createModerationLog(Long targetCommentId, Long targetAuthorId, Long actorUserId) {
        jdbcTemplate.update(
            "INSERT INTO social_moderation_logs (target_type, target_id, target_author_user_id, actor_user_id, action, status_before, status_after, reason) " +
                "VALUES ('COMMENT', ?, ?, ?, 'HIDE', 'VISIBLE', 'HIDDEN', 'Test moderation hide')",
            targetCommentId,
            targetAuthorId,
            actorUserId
        );
        Long id = jdbcTemplate.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
        createdModLogIds.add(id);
        return id;
    }

    private Long extractCommentId(MvcResult result) throws Exception {
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("id").asLong();
    }

    @Test
    void createAndReadNestedCommentTree() throws Exception {
        User author = createUser("SELLER", "Post Owner");
        User commenter = createUser("CUSTOMER", "Commenter One");
        User replier = createUser("CUSTOMER", "Replier Two");
        String commenterToken = tokenFor(commenter, "CUSTOMER");
        String replierToken = tokenFor(replier, "CUSTOMER");

        SocialPost publishedPost = createPost(author, SocialPostStatus.PUBLISHED);
        SocialPost otherPost = createPost(author, SocialPostStatus.PUBLISHED);
        SocialPost hiddenPost = createPost(author, SocialPostStatus.HIDDEN);
        SocialPost deletedPost = createPost(author, SocialPostStatus.DELETED);

        // Guest cannot create comment
        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Guest comment\"}"))
            .andExpect(status().isUnauthorized());

        // Validation: null, empty, blank, > 2000 chars
        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .header("Authorization", commenterToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_EMPTY"));

        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .header("Authorization", commenterToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"   \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_EMPTY"));

        String tooLong = "a".repeat(2001);
        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .header("Authorization", commenterToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"" + tooLong + "\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_TOO_LONG"));

        // Non-PUBLISHED posts reject comments
        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", hiddenPost.getId())
                .header("Authorization", commenterToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Hidden post\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", deletedPost.getId())
                .header("Authorization", commenterToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Deleted post\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        // Create root comment
        MvcResult rootRes = mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .header("Authorization", commenterToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Root comment\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.depth").value(0))
            .andExpect(jsonPath("$.data.parentCommentId").isEmpty())
            .andExpect(jsonPath("$.data.author.id").value(commenter.getId()))
            .andExpect(jsonPath("$.data.author.fullName").value("Commenter One"))
            .andReturn();
        Long rootId = extractCommentId(rootRes);

        assertThat(socialCommentRepository.findById(rootId)).get()
            .extracting(SocialComment::getRootCommentId)
            .isNull();

        // Create 3 direct replies (depth 1) + depth 2 + depth 3
        Long reply1Id = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .header("Authorization", replierToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Reply 1\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.depth").value(1))
            .andExpect(jsonPath("$.data.rootCommentId").value(rootId))
            .andExpect(jsonPath("$.data.parentCommentId").value(rootId))
            .andReturn());

        extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .header("Authorization", replierToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Reply 2\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .header("Authorization", replierToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Reply 3\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        Long depth2Id = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .header("Authorization", commenterToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + reply1Id + ",\"content\":\"Depth 2 reply\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.depth").value(2))
            .andExpect(jsonPath("$.data.rootCommentId").value(rootId))
            .andExpect(jsonPath("$.data.parentCommentId").value(reply1Id))
            .andReturn());

        extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .header("Authorization", replierToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + depth2Id + ",\"content\":\"Depth 3 reply\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.depth").value(3))
            .andExpect(jsonPath("$.data.rootCommentId").value(rootId))
            .andExpect(jsonPath("$.data.parentCommentId").value(depth2Id))
            .andReturn());

        // Cross-post reply rejected
        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", otherPost.getId())
                .header("Authorization", commenterToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Cross post\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));

        // Insert a HIDDEN reply under rootId to verify it is excluded from counts and trees, and cannot be replied to
        SocialComment hiddenReply = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(publishedPost)
            .rootCommentId(rootId)
            .parentCommentId(rootId)
            .depth(1)
            .authorUser(replier)
            .content("Hidden reply")
            .status(SocialCommentStatus.HIDDEN)
            .build());

        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .header("Authorization", commenterToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + hiddenReply.getId() + ",\"content\":\"To hidden\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));

        assertThat(socialPostRepository.findById(publishedPost.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(6);

        // Guest reads root comments with default replyLimit=2
        mockMvc.perform(get("/api/v1/social/posts/{postId}/comments", publishedPost.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(rootId))
            .andExpect(jsonPath("$.data.content[0].directReplyCount").value(3))
            .andExpect(jsonPath("$.data.content[0].hasMoreReplies").value(true))
            .andExpect(jsonPath("$.data.content[0].replies.length()").value(2))
            .andExpect(jsonPath("$.data.content[0].replies[0].content").value("Reply 1"))
            .andExpect(jsonPath("$.data.content[0].replies[1].content").value("Reply 2"));

        // replyLimit=0 returns empty replies preview but accurate directReplyCount & hasMoreReplies
        mockMvc.perform(get("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .param("replyLimit", "0"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].directReplyCount").value(3))
            .andExpect(jsonPath("$.data.content[0].hasMoreReplies").value(true))
            .andExpect(jsonPath("$.data.content[0].replies.length()").value(0));

        // Bounded size & replyLimit validation
        mockMvc.perform(get("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .param("size", "21"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));

        mockMvc.perform(get("/api/v1/social/posts/{postId}/comments", publishedPost.getId())
                .param("replyLimit", "6"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REPLY_LIMIT"));

        // Non-PUBLISHED post comments return 404
        mockMvc.perform(get("/api/v1/social/posts/{postId}/comments", hiddenPost.getId()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        // Paginated replies at depth 0 (rootId) and depth 1 (reply1Id) and depth 2 (depth2Id)
        mockMvc.perform(get("/api/v1/social/comments/{commentId}/replies", rootId)
                .param("page", "1")
                .param("size", "2"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].content").value("Reply 3"))
            .andExpect(jsonPath("$.data.content[0].directReplyCount").value(0))
            .andExpect(jsonPath("$.data.content[0].replies.length()").value(0));

        mockMvc.perform(get("/api/v1/social/comments/{commentId}/replies", reply1Id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(depth2Id))
            .andExpect(jsonPath("$.data.content[0].directReplyCount").value(1))
            .andExpect(jsonPath("$.data.content[0].hasMoreReplies").value(true));

        mockMvc.perform(get("/api/v1/social/comments/{commentId}/replies", depth2Id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].content").value("Depth 3 reply"))
            .andExpect(jsonPath("$.data.content[0].depth").value(3));
    }

    @Test
    void updateAndDeleteCommentTree() throws Exception {
        User author = createUser("CUSTOMER", "Author");
        User other = createUser("CUSTOMER", "Other");
        User admin = createUser("ADMIN", "Admin");
        String authorToken = tokenFor(author, "CUSTOMER");
        String otherToken = tokenFor(other, "CUSTOMER");
        String adminToken = tokenFor(admin, "ADMIN");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED);

        Long rootId = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Root\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        Long childId = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Child\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        Long grandChildId = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", otherToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + childId + ",\"content\":\"GrandChild\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        // Pre-existing HIDDEN node under childId must NOT be double-counted when childId is deleted
        socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(rootId)
            .parentCommentId(childId)
            .depth(2)
            .authorUser(other)
            .content("Pre-hidden")
            .status(SocialCommentStatus.HIDDEN)
            .build());

        // Non-author & ADMIN cannot update
        mockMvc.perform(put("/api/v1/social/comments/{commentId}", childId)
                .header("Authorization", otherToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Hacked\"}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        mockMvc.perform(put("/api/v1/social/comments/{commentId}", childId)
                .header("Authorization", adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Admin edit\"}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        // Author updates childId; editedAt set, commentCount unchanged (3)
        mockMvc.perform(put("/api/v1/social/comments/{commentId}", childId)
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Child edited\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("Child edited"))
            .andExpect(jsonPath("$.data.editedAt").isNotEmpty());

        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(3);

        // Non-author cannot delete
        mockMvc.perform(delete("/api/v1/social/comments/{commentId}", childId)
                .header("Authorization", otherToken))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        // Delete mid-tree childId: childId + grandChildId transition VISIBLE -> DELETED (count -= 2 -> 1)
        mockMvc.perform(delete("/api/v1/social/comments/{commentId}", childId)
                .header("Authorization", authorToken))
            .andExpect(status().isOk());

        assertThat(socialCommentRepository.findById(childId)).get()
            .extracting(SocialComment::getStatus)
            .isEqualTo(SocialCommentStatus.DELETED);
        assertThat(socialCommentRepository.findById(grandChildId)).get()
            .extracting(SocialComment::getStatus)
            .isEqualTo(SocialCommentStatus.DELETED);
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(1);

        // Repeated delete returns 404 without changing commentCount
        mockMvc.perform(delete("/api/v1/social/comments/{commentId}", childId)
                .header("Authorization", authorToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));

        // Update on DELETED comment returns 404
        mockMvc.perform(put("/api/v1/social/comments/{commentId}", childId)
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"After delete\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));

        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(1);

        // Delete rootId -> commentCount becomes 0
        mockMvc.perform(delete("/api/v1/social/comments/{commentId}", rootId)
                .header("Authorization", authorToken))
            .andExpect(status().isOk());

        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(0);
    }

    @Test
    void concurrentReplyCreationAndParentDeletionRemainConsistent() throws Exception {
        User owner = createUser("CUSTOMER", "Owner");
        User u1 = createUser("CUSTOMER", "User 1");
        User u2 = createUser("CUSTOMER", "User 2");
        String ownerToken = tokenFor(owner, "CUSTOMER");
        String u1Token = tokenFor(u1, "CUSTOMER");
        String u2Token = tokenFor(u2, "CUSTOMER");

        SocialPost post = createPost(owner, SocialPostStatus.PUBLISHED);
        Long rootId = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Concurrent root\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        // Part 1: Two concurrent replies to the same parent
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch startReplies = new CountDownLatch(1);
        try {
            Callable<Integer> r1 = () -> {
                startReplies.await();
                return mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                        .header("Authorization", u1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Concurrent reply 1\"}"))
                    .andReturn().getResponse().getStatus();
            };
            Callable<Integer> r2 = () -> {
                startReplies.await();
                return mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                        .header("Authorization", u2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Concurrent reply 2\"}"))
                    .andReturn().getResponse().getStatus();
            };
            Future<Integer> f1 = pool.submit(r1);
            Future<Integer> f2 = pool.submit(r2);
            startReplies.countDown();
            assertThat(f1.get()).isEqualTo(201);
            assertThat(f2.get()).isEqualTo(201);
        } finally {
            pool.shutdownNow();
        }

        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(3);

        // Part 2: Concurrent reply creation vs parent deletion
        ExecutorService racePool = Executors.newFixedThreadPool(2);
        CountDownLatch startRace = new CountDownLatch(1);
        try {
            Future<Integer> deleteFuture = racePool.submit(() -> {
                startRace.await();
                return mockMvc.perform(delete("/api/v1/social/comments/{commentId}", rootId)
                        .header("Authorization", ownerToken))
                    .andReturn().getResponse().getStatus();
            });
            Future<Integer> replyFuture = racePool.submit(() -> {
                startRace.await();
                return mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                        .header("Authorization", u1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Race reply\"}"))
                    .andReturn().getResponse().getStatus();
            });
            startRace.countDown();

            int deleteStatus = deleteFuture.get();
            int replyStatus = replyFuture.get();
            assertThat(deleteStatus).isEqualTo(200);
            assertThat(replyStatus).isIn(201, 404);
        } finally {
            racePool.shutdownNow();
        }

        // Regardless of ordering, root is DELETED, zero VISIBLE comments remain, and commentCount == 0
        long visibleCount = socialCommentRepository.findByRootCommentIdAndStatusOrderByIdAsc(
            rootId, SocialCommentStatus.VISIBLE
        ).size();
        assertThat(visibleCount).isZero();
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(0);
    }

    @Test
    void deleteSubtreeThroughHiddenIntermediateNodes() throws Exception {
        User author = createUser("CUSTOMER", "Tree Owner");
        User other = createUser("CUSTOMER", "Descendant Author");
        String authorToken = tokenFor(author, "CUSTOMER");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED);

        // Scenario 1: Delete root containing HIDDEN intermediate node, VISIBLE descendants, and already-DELETED node
        Long rootId = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Root visible\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        Long modLog1 = createModerationLog(rootId, other.getId(), author.getId());
        SocialComment hiddenMid = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(rootId)
            .parentCommentId(rootId)
            .depth(1)
            .authorUser(other)
            .content("Hidden intermediate")
            .status(SocialCommentStatus.HIDDEN)
            .hiddenByLogId(modLog1)
            .build());

        SocialComment visibleLeaf1 = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(rootId)
            .parentCommentId(hiddenMid.getId())
            .depth(2)
            .authorUser(other)
            .content("Visible under hidden")
            .status(SocialCommentStatus.VISIBLE)
            .build());

        SocialComment visibleLeaf2 = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(rootId)
            .parentCommentId(visibleLeaf1.getId())
            .depth(3)
            .authorUser(author)
            .content("Deep visible under hidden")
            .status(SocialCommentStatus.VISIBLE)
            .build());

        LocalDateTime priorDeletedAt = LocalDateTime.now().minusDays(1);
        SocialComment alreadyDeleted = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(rootId)
            .parentCommentId(hiddenMid.getId())
            .depth(2)
            .authorUser(other)
            .content("Already deleted")
            .status(SocialCommentStatus.DELETED)
            .deletedAt(priorDeletedAt)
            .build());

        // Reflect the 3 VISIBLE nodes in post.commentCount (root + visibleLeaf1 + visibleLeaf2)
        SocialPost postReloaded = socialPostRepository.findById(post.getId()).orElseThrow();
        postReloaded.setCommentCount(3);
        socialPostRepository.saveAndFlush(postReloaded);

        mockMvc.perform(delete("/api/v1/social/comments/{commentId}", rootId)
                .header("Authorization", authorToken))
            .andExpect(status().isOk());

        for (Long id : List.of(rootId, hiddenMid.getId(), visibleLeaf1.getId(), visibleLeaf2.getId())) {
            SocialComment node = socialCommentRepository.findById(id).orElseThrow();
            assertThat(node.getStatus()).isEqualTo(SocialCommentStatus.DELETED);
            assertThat(node.getHiddenByLogId()).isNull();
            assertThat(node.getDeletedAt()).isNotNull();
        }
        SocialComment alreadyDeletedReloaded = socialCommentRepository.findById(alreadyDeleted.getId()).orElseThrow();
        assertThat(alreadyDeletedReloaded.getStatus()).isEqualTo(SocialCommentStatus.DELETED);
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(0);

        // Repeated deletion does not decrement again
        mockMvc.perform(delete("/api/v1/social/comments/{commentId}", rootId)
                .header("Authorization", authorToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(0);

        // Scenario 2: Delete middle-level comment whose subtree has HIDDEN intermediate node & VISIBLE descendants
        Long root2Id = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Root 2\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        Long midTargetId = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + root2Id + ",\"content\":\"Mid target\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        Long siblingId = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + root2Id + ",\"content\":\"Sibling\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        Long modLog2 = createModerationLog(midTargetId, other.getId(), author.getId());
        SocialComment hiddenMid2 = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(root2Id)
            .parentCommentId(midTargetId)
            .depth(2)
            .authorUser(other)
            .content("Mid hidden")
            .status(SocialCommentStatus.HIDDEN)
            .hiddenByLogId(modLog2)
            .build());

        SocialComment deepVisible = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(root2Id)
            .parentCommentId(hiddenMid2.getId())
            .depth(3)
            .authorUser(other)
            .content("Deep visible")
            .status(SocialCommentStatus.VISIBLE)
            .build());

        SocialComment deeperVisible = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(root2Id)
            .parentCommentId(deepVisible.getId())
            .depth(4)
            .authorUser(author)
            .content("Deeper visible")
            .status(SocialCommentStatus.VISIBLE)
            .build());

        socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .rootCommentId(root2Id)
            .parentCommentId(hiddenMid2.getId())
            .depth(3)
            .authorUser(other)
            .content("Already deleted 2")
            .status(SocialCommentStatus.DELETED)
            .deletedAt(priorDeletedAt)
            .build());

        // 5 VISIBLE nodes: root2, midTarget, sibling, deepVisible, deeperVisible
        SocialPost postReloaded2 = socialPostRepository.findById(post.getId()).orElseThrow();
        postReloaded2.setCommentCount(5);
        socialPostRepository.saveAndFlush(postReloaded2);

        mockMvc.perform(delete("/api/v1/social/comments/{commentId}", midTargetId)
                .header("Authorization", authorToken))
            .andExpect(status().isOk());

        for (Long id : List.of(midTargetId, hiddenMid2.getId(), deepVisible.getId(), deeperVisible.getId())) {
            SocialComment node = socialCommentRepository.findById(id).orElseThrow();
            assertThat(node.getStatus()).isEqualTo(SocialCommentStatus.DELETED);
            assertThat(node.getHiddenByLogId()).isNull();
            assertThat(node.getDeletedAt()).isNotNull();
        }
        assertThat(socialCommentRepository.findById(root2Id)).get()
            .extracting(SocialComment::getStatus)
            .isEqualTo(SocialCommentStatus.VISIBLE);
        assertThat(socialCommentRepository.findById(siblingId)).get()
            .extracting(SocialComment::getStatus)
            .isEqualTo(SocialCommentStatus.VISIBLE);
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(2);

        // Repeated delete on midTargetId does not decrement again
        mockMvc.perform(delete("/api/v1/social/comments/{commentId}", midTargetId)
                .header("Authorization", authorToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));
        assertThat(socialPostRepository.findById(post.getId())).get()
            .extracting(SocialPost::getCommentCount)
            .isEqualTo(2);
    }

    @Test
    void hydratesReactionsForAuthenticatedViewerAndGuestOnRootAndReplies() throws Exception {
        User author = createUser("CUSTOMER", "Reaction Post Author");
        User reactor1 = createUser("CUSTOMER", "Reactor One");
        User reactor2 = createUser("CUSTOMER", "Reactor Two");
        String authorToken = tokenFor(author, "CUSTOMER");
        String reactor1Token = tokenFor(reactor1, "CUSTOMER");
        String reactor2Token = tokenFor(reactor2, "CUSTOMER");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED);

        Long rootId = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Root comment for reactions\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        Long replyId = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Reply for reactions\"}"))
            .andExpect(status().isCreated())
            .andReturn());

        // Reactor1 puts LIKE on root, LOVE on reply; Reactor2 puts WOW on root
        mockMvc.perform(put("/api/v1/social/comments/{commentId}/reaction", rootId)
                .header("Authorization", reactor1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/social/comments/{commentId}/reaction", rootId)
                .header("Authorization", reactor2Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"WOW\"}"))
            .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/social/comments/{commentId}/reaction", replyId)
                .header("Authorization", reactor1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LOVE\"}"))
            .andExpect(status().isOk());

        // Authenticated viewer sees myReaction + breakdown on root and preview reply
        mockMvc.perform(get("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", reactor1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].myReaction").value("LIKE"))
            .andExpect(jsonPath("$.data.content[0].reactionCount").value(2))
            .andExpect(jsonPath("$.data.content[0].reactionBreakdown.LIKE").value(1))
            .andExpect(jsonPath("$.data.content[0].reactionBreakdown.WOW").value(1))
            .andExpect(jsonPath("$.data.content[0].replies[0].myReaction").value("LOVE"))
            .andExpect(jsonPath("$.data.content[0].replies[0].reactionCount").value(1))
            .andExpect(jsonPath("$.data.content[0].replies[0].reactionBreakdown.LOVE").value(1));

        // Paginated replies endpoint also hydrates reactions for viewer
        mockMvc.perform(get("/api/v1/social/comments/{commentId}/replies", rootId)
                .header("Authorization", reactor1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].myReaction").value("LOVE"))
            .andExpect(jsonPath("$.data.content[0].reactionCount").value(1));

        // Guest sees counts & breakdown, but myReaction is null
        mockMvc.perform(get("/api/v1/social/posts/{postId}/comments", post.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].myReaction").isEmpty())
            .andExpect(jsonPath("$.data.content[0].reactionCount").value(2))
            .andExpect(jsonPath("$.data.content[0].replies[0].myReaction").isEmpty())
            .andExpect(jsonPath("$.data.content[0].replies[0].reactionCount").value(1));

        // Switch reaction LIKE -> HAHA and remove reaction from reply
        mockMvc.perform(put("/api/v1/social/comments/{commentId}/reaction", rootId)
                .header("Authorization", reactor1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"HAHA\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.reactionCount").value(2));

        mockMvc.perform(delete("/api/v1/social/comments/{commentId}/reaction", replyId)
                .header("Authorization", reactor1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.reactionCount").value(0));

        mockMvc.perform(get("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", reactor1Token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].myReaction").value("HAHA"))
            .andExpect(jsonPath("$.data.content[0].reactionCount").value(2))
            .andExpect(jsonPath("$.data.content[0].reactionBreakdown.HAHA").value(1))
            .andExpect(jsonPath("$.data.content[0].replies[0].myReaction").isEmpty())
            .andExpect(jsonPath("$.data.content[0].replies[0].reactionCount").value(0));
    }

    @Test
    void supportsCommentAndReplyMediaAttachHydrationEditPreservationAndDeleteCleanup() throws Exception {
        User author = createUser("CUSTOMER", "Media Commenter");
        User otherUser = createUser("CUSTOMER", "Other Media User");
        String authorToken = tokenFor(author, "CUSTOMER");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED);

        MediaFile rootImage = createCommentMedia(author, MediaPurpose.SOCIAL_COMMENT, com.smartshop.modules.media.entity.MediaType.IMAGE, "image/jpeg");
        MediaFile rootVideo = createCommentMedia(author, MediaPurpose.SOCIAL_COMMENT, com.smartshop.modules.media.entity.MediaType.VIDEO, "video/mp4");
        MediaFile replyImage = createCommentMedia(author, MediaPurpose.SOCIAL_COMMENT, com.smartshop.modules.media.entity.MediaType.IMAGE, "image/png");
        MediaFile extraImage = createCommentMedia(author, MediaPurpose.SOCIAL_COMMENT, com.smartshop.modules.media.entity.MediaType.IMAGE, "image/webp");
        MediaFile otherUserImage = createCommentMedia(otherUser, MediaPurpose.SOCIAL_COMMENT, com.smartshop.modules.media.entity.MediaType.IMAGE, "image/jpeg");
        MediaFile wrongPurposeImage = createCommentMedia(author, MediaPurpose.SOCIAL_POST, com.smartshop.modules.media.entity.MediaType.IMAGE, "image/jpeg");

        // Reject 2 images on same comment
        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Two images\",\"mediaIds\":[" + replyImage.getId() + "," + extraImage.getId() + "]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_ATTACHMENT_LIMIT_EXCEEDED"));

        // Reject other user's media
        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Stolen media\",\"mediaIds\":[" + otherUserImage.getId() + "]}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        // Reject wrong purpose
        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Wrong purpose\",\"mediaIds\":[" + wrongPurposeImage.getId() + "]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_PURPOSE_ENTITY_MISMATCH"));

        // Media-only root comment with 1 image + 1 video succeeds
        Long rootId = extractCommentId(mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"\",\"mediaIds\":[" + rootImage.getId() + "," + rootVideo.getId() + "]}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.media.length()").value(2))
            .andExpect(jsonPath("$.data.media[0].mediaId").value(rootImage.getId()))
            .andExpect(jsonPath("$.data.media[1].mediaId").value(rootVideo.getId()))
            .andReturn());

        // Reply with 1 image + text succeeds
        mockMvc.perform(post("/api/v1/social/posts/{postId}/comments", post.getId())
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"parentCommentId\":" + rootId + ",\"content\":\"Reply with image\",\"mediaIds\":[" + replyImage.getId() + "]}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.media.length()").value(1))
            .andExpect(jsonPath("$.data.media[0].mediaId").value(replyImage.getId()));

        // GET comments & replies hydrate media
        mockMvc.perform(get("/api/v1/social/posts/{postId}/comments", post.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].media.length()").value(2))
            .andExpect(jsonPath("$.data.content[0].replies[0].media.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].replies[0].media[0].mediaId").value(replyImage.getId()));

        // Editing text preserves attached media
        mockMvc.perform(put("/api/v1/social/comments/{commentId}", rootId)
                .header("Authorization", authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Updated caption\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("Updated caption"))
            .andExpect(jsonPath("$.data.media.length()").value(2));

        // Deleting root comment detaches media links from both root & reply and enqueues outbox delete
        mockMvc.perform(delete("/api/v1/social/comments/{commentId}", rootId)
                .header("Authorization", authorToken))
            .andExpect(status().isOk());

        for (Long mediaId : List.of(rootImage.getId(), rootVideo.getId(), replyImage.getId())) {
            assertThat(mediaLinkRepository.existsByMediaId(mediaId)).isFalse();
            assertThat(mediaFileRepository.findById(mediaId).orElseThrow().getStatus())
                .isEqualTo(MediaStatus.PENDING_DELETE);
            assertThat(outboxRepository.findByMediaId(mediaId))
                .isPresent()
                .get()
                .extracting(o -> o.getStatus())
                .isEqualTo(MediaDeleteOutboxStatus.PENDING);
        }
    }

    private MediaFile createCommentMedia(
        User owner,
        MediaPurpose purpose,
        com.smartshop.modules.media.entity.MediaType mediaType,
        String mimeType
    ) {
        String key = "social-comment-test/" + UUID.randomUUID()
            + (mediaType == com.smartshop.modules.media.entity.MediaType.VIDEO ? ".mp4" : ".jpg");
        MediaFile file = mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(mediaType)
            .mimeType(mimeType)
            .originalFilename("comment-media")
            .storageKey(key)
            .sizeBytes(2048L)
            .checksumSha256(UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", ""))
            .status(MediaStatus.PENDING_ATTACH)
            .build());
        createdMediaIds.add(file.getId());
        return file;
    }
}
