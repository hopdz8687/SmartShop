package com.smartshop.modules.video;

import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import com.smartshop.modules.video.entity.Video;
import com.smartshop.modules.video.entity.VideoComment;
import com.smartshop.modules.video.repository.VideoCommentLikeRepository;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import com.smartshop.modules.video.service.VideoInteractionService;
import com.smartshop.security.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class VideoCommentLikeIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private VideoRepository videoRepository;
    @Autowired private VideoCommentRepository videoCommentRepository;
    @Autowired private VideoCommentLikeRepository videoCommentLikeRepository;
    @Autowired private VideoInteractionService videoInteractionService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private TransactionTemplate transactionTemplate;

    private MockMvc mockMvc;
    private final List<Long> createdCommentIds = new ArrayList<>();
    private final List<Long> createdVideoIds = new ArrayList<>();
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
                videoCommentLikeRepository.deleteByCommentIdIn(createdCommentIds);
                videoCommentRepository.deleteByIdIn(createdCommentIds);
                createdCommentIds.clear();
            }
            if (!createdVideoIds.isEmpty()) {
                videoRepository.deleteAllById(createdVideoIds);
                createdVideoIds.clear();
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
            .email("vid-cl-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .phone("094" + String.valueOf(System.nanoTime()).substring(0, 7))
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

    private Video createVideo(User publisher) {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(publisher)
            .caption("Video " + UUID.randomUUID())
            .build());
        createdVideoIds.add(video.getId());
        return video;
    }

    private VideoComment createComment(Video video, User author) {
        VideoComment comment = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video)
            .user(author)
            .content("Comment " + UUID.randomUUID())
            .build());
        createdCommentIds.add(comment.getId());
        return comment;
    }

    @Test
    void likeRepeatMultiUserUnlikeReLikeAndIdempotentUnlikeWorkCorrectly() throws Exception {
        User publisher = createUser("SELLER", "Publisher", UserStatus.ACTIVE, null);
        User u1 = createUser("CUSTOMER", "Liker 1", UserStatus.ACTIVE, null);
        User u2 = createUser("CUSTOMER", "Liker 2", UserStatus.ACTIVE, null);
        String t1 = tokenFor(u1, "CUSTOMER");
        String t2 = tokenFor(u2, "CUSTOMER");

        Video video = createVideo(publisher);
        VideoComment comment = createComment(video, publisher);

        // 1. Like comment succeeds
        mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/comments/" + comment.getId() + "/likes")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.commentId").value(comment.getId()))
            .andExpect(jsonPath("$.data.likedByMe").value(true))
            .andExpect(jsonPath("$.data.likeCount").value(1));

        assertThat(videoCommentLikeRepository.existsByCommentIdAndUserId(comment.getId(), u1.getId())).isTrue();

        // 2. Repeated like is idempotent, no duplicate
        mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/comments/" + comment.getId() + "/likes")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.likedByMe").value(true))
            .andExpect(jsonPath("$.data.likeCount").value(1));

        Integer u1Count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM video_comment_likes WHERE comment_id = ? AND user_id = ?",
            Integer.class,
            comment.getId(),
            u1.getId()
        );
        assertThat(u1Count).isEqualTo(1);

        // 3. Second user likes same comment
        mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/comments/" + comment.getId() + "/likes")
                .header("Authorization", "Bearer " + t2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.likedByMe").value(true))
            .andExpect(jsonPath("$.data.likeCount").value(2));

        assertThat(videoCommentLikeRepository.countByCommentId(comment.getId())).isEqualTo(2L);

        // 4. u1 unlikes without affecting u2's like
        mockMvc.perform(delete("/api/v1/videos/" + video.getId() + "/comments/" + comment.getId() + "/likes")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.commentId").value(comment.getId()))
            .andExpect(jsonPath("$.data.likedByMe").value(false))
            .andExpect(jsonPath("$.data.likeCount").value(1));

        assertThat(videoCommentLikeRepository.existsByCommentIdAndUserId(comment.getId(), u1.getId())).isFalse();
        assertThat(videoCommentLikeRepository.existsByCommentIdAndUserId(comment.getId(), u2.getId())).isTrue();

        // 5. Idempotent unlike when not liked
        mockMvc.perform(delete("/api/v1/videos/" + video.getId() + "/comments/" + comment.getId() + "/likes")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.likedByMe").value(false))
            .andExpect(jsonPath("$.data.likeCount").value(1));

        // 6. Re-like after unlike
        mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/comments/" + comment.getId() + "/likes")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.likedByMe").value(true))
            .andExpect(jsonPath("$.data.likeCount").value(2));

        assertThat(videoCommentLikeRepository.existsByCommentIdAndUserId(comment.getId(), u1.getId())).isTrue();
    }

    @Test
    void rejectsGuestInactiveDeletedUsersMissingCommentAndWrongVideo() throws Exception {
        User publisher = createUser("SELLER", "Publisher", UserStatus.ACTIVE, null);
        User lockedUser = createUser("CUSTOMER", "Locked", UserStatus.LOCKED, null);
        User deletedUser = createUser("CUSTOMER", "Deleted", UserStatus.ACTIVE, LocalDateTime.now());
        String publisherToken = tokenFor(publisher, "SELLER");
        String lockedToken = tokenFor(lockedUser, "CUSTOMER");
        String deletedToken = tokenFor(deletedUser, "CUSTOMER");

        Video video1 = createVideo(publisher);
        Video video2 = createVideo(publisher);
        VideoComment commentOnVideo1 = createComment(video1, publisher);

        // Guest -> 401 UNAUTHORIZED
        mockMvc.perform(post("/api/v1/videos/" + video1.getId() + "/comments/" + commentOnVideo1.getId() + "/likes"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/v1/videos/" + video1.getId() + "/comments/" + commentOnVideo1.getId() + "/likes"))
            .andExpect(status().isUnauthorized());

        // Non-ACTIVE or deleted user rejected at HTTP security filter -> 401 UNAUTHORIZED
        mockMvc.perform(post("/api/v1/videos/" + video1.getId() + "/comments/" + commentOnVideo1.getId() + "/likes")
                .header("Authorization", "Bearer " + lockedToken))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));

        mockMvc.perform(post("/api/v1/videos/" + video1.getId() + "/comments/" + commentOnVideo1.getId() + "/likes")
                .header("Authorization", "Bearer " + deletedToken))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"));

        // Non-ACTIVE or deleted user rejected at service requireActiveUser() -> 404 USER_NOT_FOUND
        assertThatThrownBy(() -> videoInteractionService.likeComment(
            lockedUser.getId(),
            video1.getId(),
            commentOnVideo1.getId()
        ))
            .isInstanceOf(ResourceNotFoundException.class)
            .satisfies(ex -> {
                ResourceNotFoundException rnf = (ResourceNotFoundException) ex;
                assertThat(rnf.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                assertThat(rnf.getErrorCode()).isEqualTo("USER_NOT_FOUND");
            });

        assertThatThrownBy(() -> videoInteractionService.likeComment(
            deletedUser.getId(),
            video1.getId(),
            commentOnVideo1.getId()
        ))
            .isInstanceOf(ResourceNotFoundException.class)
            .satisfies(ex -> {
                ResourceNotFoundException rnf = (ResourceNotFoundException) ex;
                assertThat(rnf.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                assertThat(rnf.getErrorCode()).isEqualTo("USER_NOT_FOUND");
            });

        // Non-existent comment -> 404 VIDEO_COMMENT_NOT_FOUND
        mockMvc.perform(post("/api/v1/videos/" + video1.getId() + "/comments/999999999/likes")
                .header("Authorization", "Bearer " + publisherToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("VIDEO_COMMENT_NOT_FOUND"));

        mockMvc.perform(delete("/api/v1/videos/" + video1.getId() + "/comments/999999999/likes")
                .header("Authorization", "Bearer " + publisherToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("VIDEO_COMMENT_NOT_FOUND"));

        // Comment belonging to another video -> 404 VIDEO_COMMENT_NOT_FOUND
        mockMvc.perform(post("/api/v1/videos/" + video2.getId() + "/comments/" + commentOnVideo1.getId() + "/likes")
                .header("Authorization", "Bearer " + publisherToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("VIDEO_COMMENT_NOT_FOUND"));

        mockMvc.perform(delete("/api/v1/videos/" + video2.getId() + "/comments/" + commentOnVideo1.getId() + "/likes")
                .header("Authorization", "Bearer " + publisherToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("VIDEO_COMMENT_NOT_FOUND"));
    }

    @Test
    void concurrentLikesDoNotCreateDuplicatesAndReturnAccurateCount() throws Exception {
        User publisher = createUser("SELLER", "Publisher", UserStatus.ACTIVE, null);
        User liker = createUser("CUSTOMER", "Concurrent Liker", UserStatus.ACTIVE, null);
        String likerToken = tokenFor(liker, "CUSTOMER");

        Video video = createVideo(publisher);
        VideoComment comment = createComment(video, publisher);

        int threads = 4;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(threads);

        try {
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(executor.submit((Callable<MvcResult>) () -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    return mockMvc.perform(
                            post("/api/v1/videos/" + video.getId() + "/comments/" + comment.getId() + "/likes")
                                .header("Authorization", "Bearer " + likerToken))
                        .andReturn();
                }));
            }

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            for (Future<MvcResult> future : futures) {
                MvcResult res = future.get(10, TimeUnit.SECONDS);
                assertThat(res.getResponse().getStatus()).isEqualTo(200);
                assertThat(res.getResponse().getContentAsString()).contains("\"likedByMe\":true");
                assertThat(res.getResponse().getContentAsString()).contains("\"likeCount\":1");
            }

            Integer dbCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM video_comment_likes WHERE comment_id = ? AND user_id = ?",
                Integer.class,
                comment.getId(),
                liker.getId()
            );
            assertThat(dbCount).isEqualTo(1);
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }
}
