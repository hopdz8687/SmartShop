package com.smartshop.modules.social;

import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import com.smartshop.modules.social.entity.SocialReactionType;
import com.smartshop.modules.social.repository.SocialCommentReactionRepository;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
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
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SocialCommentReactionIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private SocialPostRepository socialPostRepository;
    @Autowired private SocialCommentRepository socialCommentRepository;
    @Autowired private SocialCommentReactionRepository reactionRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private TransactionTemplate transactionTemplate;

    private MockMvc mockMvc;
    private final List<Long> createdCommentIds = new ArrayList<>();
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
        transactionTemplate.executeWithoutResult(status -> {
            if (!createdCommentIds.isEmpty()) {
                reactionRepository.deleteByCommentIdIn(createdCommentIds);
                List<Long> replyIds = socialCommentRepository.findAllById(createdCommentIds).stream()
                    .filter(c -> c.getParentCommentId() != null)
                    .map(SocialComment::getId)
                    .toList();
                if (!replyIds.isEmpty()) {
                    socialCommentRepository.deleteAllByIdInBatch(replyIds);
                }
                List<Long> rootIds = createdCommentIds.stream()
                    .filter(id -> !replyIds.contains(id))
                    .toList();
                if (!rootIds.isEmpty()) {
                    socialCommentRepository.deleteAllByIdInBatch(rootIds);
                }
                createdCommentIds.clear();
            }
            if (!createdPostIds.isEmpty()) {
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
        });
    }

    private User createUser(String roleName, String fullName, UserStatus status, LocalDateTime deletedAt) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email("social-cr-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .phone("095" + String.valueOf(System.nanoTime()).substring(0, 7))
            .status(status)
            .deletedAt(deletedAt)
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

    private SocialPost createPost(User author, SocialPostStatus status) {
        SocialPost post = socialPostRepository.saveAndFlush(SocialPost.builder()
            .authorUser(author)
            .content("Post for comment reaction " + UUID.randomUUID())
            .status(status)
            .build());
        createdPostIds.add(post.getId());
        return post;
    }

    private SocialComment createComment(SocialPost post, User author, SocialComment parent, SocialCommentStatus status) {
        SocialComment comment = socialCommentRepository.saveAndFlush(SocialComment.builder()
            .post(post)
            .authorUser(author)
            .parentCommentId(parent != null ? parent.getId() : null)
            .rootCommentId(parent != null ? (parent.getRootCommentId() != null ? parent.getRootCommentId() : parent.getId()) : null)
            .depth(parent != null ? parent.getDepth() + 1 : 0)
            .content("Comment " + UUID.randomUUID())
            .status(status)
            .deletedAt(status == SocialCommentStatus.DELETED ? LocalDateTime.now() : null)
            .build());
        createdCommentIds.add(comment.getId());
        return comment;
    }

    @Test
    void createChangeIdempotencyMultiUserBreakdownAndDeleteReaction() throws Exception {
        User author = createUser("CUSTOMER", "Author", UserStatus.ACTIVE, null);
        User u1 = createUser("CUSTOMER", "Reactor 1", UserStatus.ACTIVE, null);
        User u2 = createUser("SELLER", "Reactor 2", UserStatus.ACTIVE, null);
        String t1 = tokenFor(u1, "CUSTOMER");
        String t2 = tokenFor(u2, "SELLER");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED);
        SocialComment root = createComment(post, author, null, SocialCommentStatus.VISIBLE);
        SocialComment reply = createComment(post, u1, root, SocialCommentStatus.VISIBLE);

        // 1. u1 puts LIKE on root comment -> 1 row, reactionCount = 1
        mockMvc.perform(put("/api/v1/social/comments/" + root.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.commentId").value(root.getId()))
            .andExpect(jsonPath("$.data.myReaction").value("LIKE"))
            .andExpect(jsonPath("$.data.reactionCount").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.LIKE").value(1));

        // 2. u1 changes LIKE -> LOVE; still only 1 DB row
        mockMvc.perform(put("/api/v1/social/comments/" + root.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LOVE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.myReaction").value("LOVE"))
            .andExpect(jsonPath("$.data.reactionCount").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.LOVE").value(1));

        Integer u1RowCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_comment_reactions WHERE comment_id = ? AND user_id = ?",
            Integer.class,
            root.getId(),
            u1.getId()
        );
        assertThat(u1RowCount).isEqualTo(1);

        // 3. u1 sends same LOVE again (idempotent)
        mockMvc.perform(put("/api/v1/social/comments/" + root.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LOVE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.myReaction").value("LOVE"))
            .andExpect(jsonPath("$.data.reactionCount").value(1));

        // 6. u2 reacts LIKE on same root comment -> breakdown has LOVE=1, LIKE=1
        mockMvc.perform(put("/api/v1/social/comments/" + root.getId() + "/reaction")
                .header("Authorization", "Bearer " + t2)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.myReaction").value("LIKE"))
            .andExpect(jsonPath("$.data.reactionCount").value(2))
            .andExpect(jsonPath("$.data.reactionBreakdown.LOVE").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.LIKE").value(1));

        // 7. u1 and u2 react HAHA on reply comment -> HAHA=2
        mockMvc.perform(put("/api/v1/social/comments/" + reply.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"HAHA\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.reactionCount").value(1));

        mockMvc.perform(put("/api/v1/social/comments/" + reply.getId() + "/reaction")
                .header("Authorization", "Bearer " + t2)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"HAHA\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.reactionCount").value(2))
            .andExpect(jsonPath("$.data.reactionBreakdown.HAHA").value(2));

        // 4. u1 deletes reaction on root comment
        mockMvc.perform(delete("/api/v1/social/comments/" + root.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.commentId").value(root.getId()))
            .andExpect(jsonPath("$.data.myReaction").isEmpty())
            .andExpect(jsonPath("$.data.reactionCount").value(1))
            .andExpect(jsonPath("$.data.reactionBreakdown.LIKE").value(1));

        assertThat(reactionRepository.findByCommentIdAndUserId(root.getId(), u1.getId())).isEmpty();

        // 5. u1 deletes again when absent -> idempotent
        mockMvc.perform(delete("/api/v1/social/comments/" + root.getId() + "/reaction")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.myReaction").isEmpty())
            .andExpect(jsonPath("$.data.reactionCount").value(1));
    }

    @Test
    void rejectsGuestInactiveDeletedUsersNonInteractableCommentsAndInvalidReactionTypes() throws Exception {
        User author = createUser("CUSTOMER", "Author", UserStatus.ACTIVE, null);
        User suspended = createUser("CUSTOMER", "Locked", UserStatus.LOCKED, null);
        User deletedUser = createUser("CUSTOMER", "Deleted", UserStatus.ACTIVE, LocalDateTime.now());
        String authorToken = tokenFor(author, "CUSTOMER");
        String suspendedToken = tokenFor(suspended, "CUSTOMER");
        String deletedToken = tokenFor(deletedUser, "CUSTOMER");

        SocialPost publishedPost = createPost(author, SocialPostStatus.PUBLISHED);
        SocialPost hiddenPost = createPost(author, SocialPostStatus.HIDDEN);

        SocialComment visibleComment = createComment(publishedPost, author, null, SocialCommentStatus.VISIBLE);
        SocialComment hiddenComment = createComment(publishedPost, author, null, SocialCommentStatus.HIDDEN);
        SocialComment deletedComment = createComment(publishedPost, author, null, SocialCommentStatus.DELETED);
        SocialComment commentOnHiddenPost = createComment(hiddenPost, author, null, SocialCommentStatus.VISIBLE);

        // 8. Guest rejected 401
        mockMvc.perform(put("/api/v1/social/comments/" + visibleComment.getId() + "/reaction")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/v1/social/comments/" + visibleComment.getId() + "/reaction"))
            .andExpect(status().isUnauthorized());

        // 9. Suspended or deleted user rejected
        mockMvc.perform(put("/api/v1/social/comments/" + visibleComment.getId() + "/reaction")
                .header("Authorization", "Bearer " + suspendedToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().is4xxClientError());

        mockMvc.perform(put("/api/v1/social/comments/" + visibleComment.getId() + "/reaction")
                .header("Authorization", "Bearer " + deletedToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().is4xxClientError());

        // 10. Non-existent comment -> 404 COMMENT_NOT_FOUND
        mockMvc.perform(put("/api/v1/social/comments/999999999/reaction")
                .header("Authorization", "Bearer " + authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));

        // 11. HIDDEN / DELETED comment or HIDDEN post -> 404
        mockMvc.perform(put("/api/v1/social/comments/" + hiddenComment.getId() + "/reaction")
                .header("Authorization", "Bearer " + authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));

        mockMvc.perform(put("/api/v1/social/comments/" + deletedComment.getId() + "/reaction")
                .header("Authorization", "Bearer " + authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("COMMENT_NOT_FOUND"));

        mockMvc.perform(put("/api/v1/social/comments/" + commentOnHiddenPost.getId() + "/reaction")
                .header("Authorization", "Bearer " + authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("POST_NOT_FOUND"));

        // 12. Invalid reaction types -> 400 INVALID_REACTION_TYPE
        mockMvc.perform(put("/api/v1/social/comments/" + visibleComment.getId() + "/reaction")
                .header("Authorization", "Bearer " + authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REACTION_TYPE"));

        mockMvc.perform(put("/api/v1/social/comments/" + visibleComment.getId() + "/reaction")
                .header("Authorization", "Bearer " + authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"CLAP\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REACTION_TYPE"));

        mockMvc.perform(put("/api/v1/social/comments/" + visibleComment.getId() + "/reaction")
                .header("Authorization", "Bearer " + authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_REACTION_TYPE"));
    }

    @Test
    void concurrentReactionsStayUniqueAndConsistent() throws Exception {
        User author = createUser("CUSTOMER", "Author", UserStatus.ACTIVE, null);
        User reactor = createUser("CUSTOMER", "Concurrent Reactor", UserStatus.ACTIVE, null);
        String reactorToken = tokenFor(reactor, "CUSTOMER");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED);
        SocialComment comment = createComment(post, author, null, SocialCommentStatus.VISIBLE);

        int threads = 4;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        List<SocialReactionType> types = List.of(
            SocialReactionType.LIKE,
            SocialReactionType.LOVE,
            SocialReactionType.HAHA,
            SocialReactionType.WOW
        );

        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final SocialReactionType type = types.get(i);
            futures.add(executor.submit((Callable<Integer>) () -> {
                ready.countDown();
                start.await();
                MvcResult res = mockMvc.perform(put("/api/v1/social/comments/" + comment.getId() + "/reaction")
                        .header("Authorization", "Bearer " + reactorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reactionType\":\"" + type.name() + "\"}"))
                    .andReturn();
                return res.getResponse().getStatus();
            }));
        }

        ready.await();
        start.countDown();

        for (Future<Integer> future : futures) {
            assertThat(future.get()).isEqualTo(200);
        }
        executor.shutdown();

        Integer dbCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_comment_reactions WHERE comment_id = ? AND user_id = ?",
            Integer.class,
            comment.getId(),
            reactor.getId()
        );
        assertThat(dbCount).isEqualTo(1);
    }

    @Test
    void deleteReactionWaitingOnCommentLockSeesReactionCommittedByHolder() throws Exception {
        User author = createUser("CUSTOMER", "Author", UserStatus.ACTIVE, null);
        User reactor = createUser("CUSTOMER", "Waiting Deleter", UserStatus.ACTIVE, null);
        String reactorToken = tokenFor(reactor, "CUSTOMER");

        SocialPost post = createPost(author, SocialPostStatus.PUBLISHED);
        SocialComment comment = createComment(post, author, null, SocialCommentStatus.VISIBLE);

        CountDownLatch lockHeld = new CountDownLatch(1);
        CountDownLatch allowCommit = new CountDownLatch(1);
        AtomicReference<Long> holderConnectionId = new AtomicReference<>();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Void> holderFuture = executor.submit(() -> {
                transactionTemplate.executeWithoutResult(status -> {
                    socialCommentRepository.lockByIdForUpdate(comment.getId()).orElseThrow();
                    Long connId = jdbcTemplate.queryForObject("SELECT CONNECTION_ID()", Long.class);
                    holderConnectionId.set(connId);
                    lockHeld.countDown();
                    try {
                        if (!allowCommit.await(15, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Timed out waiting to commit reaction");
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(ex);
                    }
                    reactionRepository.upsertReaction(
                        comment.getId(),
                        reactor.getId(),
                        SocialReactionType.LOVE.name(),
                        LocalDateTime.now()
                    );
                });
                return null;
            });

            assertThat(lockHeld.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(holderConnectionId.get()).isNotNull();

            Future<MvcResult> deleteFuture = executor.submit(() -> mockMvc.perform(
                    delete("/api/v1/social/comments/" + comment.getId() + "/reaction")
                        .header("Authorization", "Bearer " + reactorToken))
                .andReturn());

            // Poll MariaDB PROCESSLIST until DELETE is proven to be executing and blocked on
            // `SELECT * FROM social_comments WHERE id = <commentId> FOR UPDATE` while holder holds the lock
            String expectedLockSql = "SELECT * FROM social_comments WHERE id = " + comment.getId() + " FOR UPDATE";
            long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            boolean observedLockWait = false;
            while (System.nanoTime() < deadlineNanos) {
                Integer waitingCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM information_schema.PROCESSLIST
                    WHERE id <> ?
                      AND command = 'Query'
                      AND info = ?
                    """,
                    Integer.class,
                    holderConnectionId.get(),
                    expectedLockSql
                );
                if (waitingCount != null && waitingCount >= 1 && !deleteFuture.isDone()) {
                    observedLockWait = true;
                    break;
                }
                LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(25));
            }
            assertThat(observedLockWait)
                .as("Expected DELETE transaction to be blocked on [%s] while holder connection %s holds lock",
                    expectedLockSql, holderConnectionId.get())
                .isTrue();

            allowCommit.countDown();

            holderFuture.get(10, TimeUnit.SECONDS);
            MvcResult deleteResult = deleteFuture.get(10, TimeUnit.SECONDS);

            assertThat(deleteResult.getResponse().getStatus()).isEqualTo(200);
            String body = deleteResult.getResponse().getContentAsString();
            assertThat(body).contains("\"myReaction\":null");
            assertThat(body).contains("\"reactionCount\":0");

            Integer remaining = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM social_comment_reactions WHERE comment_id = ? AND user_id = ?",
                Integer.class,
                comment.getId(),
                reactor.getId()
            );
            assertThat(remaining).isZero();
        } finally {
            allowCommit.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}
