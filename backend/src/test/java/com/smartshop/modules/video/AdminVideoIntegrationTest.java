package com.smartshop.modules.video;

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
import com.smartshop.modules.video.entity.VideoCommentLike;
import com.smartshop.modules.video.entity.VideoLike;
import com.smartshop.modules.video.entity.VideoModerationAction;
import com.smartshop.modules.video.entity.VideoModerationLog;
import com.smartshop.modules.video.entity.VideoModerationTargetType;
import com.smartshop.modules.video.repository.VideoCommentLikeRepository;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoLikeRepository;
import com.smartshop.modules.video.repository.VideoModerationLogRepository;
import com.smartshop.modules.video.repository.VideoRepository;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Base64;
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
class AdminVideoIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private VideoRepository videoRepository;
    @Autowired private VideoLikeRepository videoLikeRepository;
    @Autowired private VideoCommentRepository videoCommentRepository;
    @Autowired private VideoCommentLikeRepository videoCommentLikeRepository;
    @Autowired private VideoModerationLogRepository videoModerationLogRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;
    private final List<Long> createdVideoIds = new ArrayList<>();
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
        for (Long videoId : createdVideoIds) {
            jdbcTemplate.update(
                "DELETE ml FROM media_links ml JOIN video_comments vc ON ml.entity_type = 'VIDEO_COMMENT' AND ml.entity_id = vc.id WHERE vc.video_id = ?",
                videoId
            );
            jdbcTemplate.update("DELETE FROM media_links WHERE entity_type = 'VIDEO' AND entity_id = ?", videoId);
            jdbcTemplate.update(
                "DELETE vcl FROM video_comment_likes vcl JOIN video_comments vc ON vcl.comment_id = vc.id WHERE vc.video_id = ?",
                videoId
            );
            jdbcTemplate.update("DELETE FROM video_comments WHERE video_id = ? AND parent_comment_id IS NOT NULL", videoId);
            jdbcTemplate.update("DELETE FROM video_comments WHERE video_id = ?", videoId);
            jdbcTemplate.update("DELETE FROM video_likes WHERE video_id = ?", videoId);
            jdbcTemplate.update("DELETE FROM videos WHERE id = ?", videoId);
        }
        createdVideoIds.clear();

        if (!createdMediaIds.isEmpty()) {
            for (Long mediaId : createdMediaIds) {
                jdbcTemplate.update("DELETE FROM media_delete_outbox WHERE media_id = ?", mediaId);
                jdbcTemplate.update("DELETE FROM media_links WHERE media_id = ?", mediaId);
                jdbcTemplate.update("DELETE FROM media_files WHERE id = ?", mediaId);
            }
            createdMediaIds.clear();
        }

        if (!createdUserIds.isEmpty()) {
            for (Long uid : createdUserIds) {
                jdbcTemplate.update("DELETE FROM video_moderation_logs WHERE actor_user_id = ? OR target_author_user_id = ?", uid, uid);
            }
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
            .email("admin-video-" + UUID.randomUUID() + "@test.com")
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

    private Video createVideo(User publisher, String caption, LocalDateTime createdAt) {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(publisher)
            .caption(caption)
            .createdAt(createdAt)
            .updatedAt(createdAt)
            .build());
        createdVideoIds.add(video.getId());
        return video;
    }

    private MediaFile attachVideoMedia(User owner, MediaEntityType entityType, Long entityId, MediaPurpose purpose, boolean snapshotProtected) {
        MediaFile media = mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(com.smartshop.modules.media.entity.MediaType.VIDEO)
            .storageKey("public/videos/" + UUID.randomUUID() + ".mp4")
            .originalFilename("clip.mp4")
            .mimeType("video/mp4")
            .sizeBytes(2048L)
            .snapshotProtected(snapshotProtected)
            .status(MediaStatus.ATTACHED)
            .uploadToken("secret-upload-" + UUID.randomUUID())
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
    void customerAndSellerCannotAccessAdminVideoEndpoints() throws Exception {
        User customer = createUser("CUSTOMER", "Customer Video");
        User seller = createUser("SELLER", "Seller Video");
        Video video = createVideo(customer, "Sample video", LocalDateTime.now());

        String customerToken = tokenFor(customer, "ROLE_CUSTOMER");
        String sellerToken = tokenFor(seller, "ROLE_SELLER");

        for (String token : List.of(customerToken, sellerToken)) {
            mockMvc.perform(get("/api/v1/admin/videos").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/admin/videos/" + video.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/v1/admin/videos/" + video.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/v1/admin/videos/" + video.getId() + "/priority")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"pinned\":true}")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        }
    }

    @Test
    void adminReadApisFilterSortDetailCommentsAndHideSensitiveMediaFields() throws Exception {
        User admin = createUser("ADMIN", "Admin Video Reader");
        User publisher = createUser("SELLER", "Publisher Video Reader");
        String kw = "vkw-" + UUID.randomUUID().toString().substring(0, 6);

        Video v1 = createVideo(publisher, "First " + kw, LocalDateTime.now().minusMinutes(5));
        v1.setPinned(true);
        v1.setPriorityLevel(200);
        videoRepository.saveAndFlush(v1);

        Video v2 = createVideo(publisher, "Second " + kw, LocalDateTime.now().minusMinutes(1));
        attachVideoMedia(publisher, MediaEntityType.VIDEO, v1.getId(), MediaPurpose.VIDEO_SHOPPING, false);
        videoLikeRepository.saveAndFlush(VideoLike.builder().video(v1).user(admin).build());
        VideoComment root = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(v1).user(admin).depth(0).content("Root comment").build());
        videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(v1).user(publisher).parentCommentId(root.getId()).depth(1).content("Reply 1").build());

        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        mockMvc.perform(get("/api/v1/admin/videos")
                .param("keyword", kw)
                .param("userId", publisher.getId().toString())
                .param("sort", "priority")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(2))
            .andExpect(jsonPath("$.data.content[0].id").value(v1.getId()))
            .andExpect(jsonPath("$.data.content[0].pinned").value(true))
            .andExpect(jsonPath("$.data.content[0].likeCount").value(1))
            .andExpect(jsonPath("$.data.content[0].commentCount").value(2))
            .andExpect(jsonPath("$.data.content[1].id").value(v2.getId()));

        mockMvc.perform(get("/api/v1/admin/videos")
                .param("keyword", kw)
                .param("pinnedOnly", "true")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(v1.getId()));

        MvcResult detailRes = mockMvc.perform(get("/api/v1/admin/videos/" + v1.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(v1.getId()))
            .andExpect(jsonPath("$.data.media.url").isNotEmpty())
            .andReturn();

        String detailBody = detailRes.getResponse().getContentAsString();
        assertThat(detailBody).doesNotContain("uploadToken");
        assertThat(detailBody).doesNotContain("claimToken");
        assertThat(detailBody).doesNotContain("secret-upload");

        mockMvc.perform(get("/api/v1/admin/videos/" + v1.getId() + "/comments")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].replies.length()").value(1));

        mockMvc.perform(get("/api/v1/admin/videos/999999999")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("VIDEO_NOT_FOUND"));
    }

    @Test
    void adminHardDeleteVideoCleansDependenciesMediaViaOutboxAndPreservesAuditLog() throws Exception {
        User admin = createUser("ADMIN", "Admin Video Deleter");
        User publisher = createUser("SELLER", "Publisher Delete");
        Video video = createVideo(publisher, "Video to hard delete", LocalDateTime.now());

        MediaFile normalVideoMedia = attachVideoMedia(publisher, MediaEntityType.VIDEO, video.getId(), MediaPurpose.VIDEO_SHOPPING, false);
        videoLikeRepository.saveAndFlush(VideoLike.builder().video(video).user(admin).build());

        VideoComment root = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video).user(publisher).depth(0).content("Root").build());
        VideoComment reply = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video).user(admin).parentCommentId(root.getId()).depth(1).content("Reply").build());
        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder().comment(reply).user(publisher).build());

        MediaFile commentMediaSnapshot = attachVideoMedia(publisher, MediaEntityType.VIDEO_COMMENT, root.getId(), MediaPurpose.VIDEO_COMMENT, true);

        String adminToken = tokenFor(admin, "ROLE_ADMIN");

        mockMvc.perform(delete("/api/v1/admin/videos/" + video.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Copyright violation\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.action").value("ADMIN_DELETE_VIDEO"))
            .andExpect(jsonPath("$.data.afterState").value("DELETED"))
            .andExpect(jsonPath("$.data.reason").value("Copyright violation"));

        // Hard deleted from DB
        assertThat(videoRepository.findById(video.getId())).isEmpty();
        assertThat(videoCommentRepository.countByVideoId(video.getId())).isZero();
        assertThat(videoLikeRepository.countByVideoId(video.getId())).isZero();

        // Repeated delete -> 404
        mockMvc.perform(delete("/api/v1/admin/videos/" + video.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isNotFound());

        // Media cleanup via Outbox & Snapshot Protection; R2 never called directly
        assertThat(mediaLinkRepository.existsByMediaId(normalVideoMedia.getId())).isFalse();
        assertThat(mediaLinkRepository.existsByMediaId(commentMediaSnapshot.getId())).isFalse();
        assertThat(mediaFileRepository.findById(normalVideoMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(mediaFileRepository.findById(commentMediaSnapshot.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.RETAINED);
        assertThat(outboxRepository.findByMediaId(normalVideoMedia.getId())).isPresent()
            .get().satisfies(o -> assertThat(o.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING));
        verify(storageProvider, never()).deleteObject(any(), anyString());

        // Moderation log still readable after Hard Delete
        mockMvc.perform(get("/api/v1/admin/videos/moderation-logs")
                .param("targetType", "VIDEO")
                .param("targetId", video.getId().toString())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].actorName").value("Admin Video Deleter"))
            .andExpect(jsonPath("$.data.content[0].targetAuthorName").value("Publisher Delete"));
    }

    @Test
    void adminHardDeleteCommentCascadesRepliesHandlesConcurrencyAndPreservesLog() throws Exception {
        User admin1 = createUser("ADMIN", "Admin C1");
        User admin2 = createUser("ADMIN", "Admin C2");
        User author = createUser("CUSTOMER", "Comment Author");
        Video video = createVideo(author, "Video with comments", LocalDateTime.now());
        Video otherVideo = createVideo(author, "Other video", LocalDateTime.now());

        VideoComment root = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video).user(author).depth(0).content("Root to delete").build());
        VideoComment reply = videoCommentRepository.saveAndFlush(VideoComment.builder()
            .video(video).user(admin1).parentCommentId(root.getId()).depth(1).content("Child reply").build());
        videoCommentLikeRepository.saveAndFlush(VideoCommentLike.builder().comment(reply).user(author).build());
        MediaFile replyMedia = attachVideoMedia(admin1, MediaEntityType.VIDEO_COMMENT, reply.getId(), MediaPurpose.VIDEO_COMMENT, false);

        String t1 = tokenFor(admin1, "ROLE_ADMIN");
        String t2 = tokenFor(admin2, "ROLE_ADMIN");

        // Wrong videoId -> 404 VIDEO_COMMENT_NOT_FOUND
        mockMvc.perform(delete("/api/v1/admin/videos/" + otherVideo.getId() + "/comments/" + root.getId())
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("VIDEO_COMMENT_NOT_FOUND"));

        // Concurrent delete by 2 admins -> one 200, one 404
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Future<Integer> f1 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(delete("/api/v1/admin/videos/" + video.getId() + "/comments/" + root.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reason\":\"Spam thread\"}")
                    .header("Authorization", "Bearer " + t1))
                .andReturn().getResponse().getStatus();
        });
        Future<Integer> f2 = pool.submit(() -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(delete("/api/v1/admin/videos/" + video.getId() + "/comments/" + root.getId())
                    .header("Authorization", "Bearer " + t2))
                .andReturn().getResponse().getStatus();
        });
        ready.await(5, TimeUnit.SECONDS);
        start.countDown();
        int s1 = f1.get(15, TimeUnit.SECONDS);
        int s2 = f2.get(15, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(List.of(s1, s2)).containsExactlyInAnyOrder(200, 404);
        assertThat(videoCommentRepository.countByVideoId(video.getId())).isZero();
        assertThat(mediaLinkRepository.existsByMediaId(replyMedia.getId())).isFalse();
        assertThat(mediaFileRepository.findById(replyMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);

        List<VideoModerationLog> logs = videoModerationLogRepository
            .findFiltered(VideoModerationTargetType.VIDEO_COMMENT, root.getId(), null, VideoModerationAction.ADMIN_DELETE_COMMENT, org.springframework.data.domain.PageRequest.of(0, 10))
            .getContent();
        assertThat(logs).hasSize(1);
    }

    @Test
    void pinPriorityValidationResetAndCursorV2WithV1CompatibilityWorkAcrossAllPages() throws Exception {
        User admin = createUser("ADMIN", "Admin Video Pin");
        User publisher = createUser("SELLER", "Publisher Video Pin");
        String adminToken = tokenFor(admin, "ROLE_ADMIN");
        LocalDateTime now = LocalDateTime.now();

        Video vHigh = createVideo(publisher, "Pinned high", now.minusDays(5));
        Video vLow = createVideo(publisher, "Pinned low", now.minusDays(2));
        Video vNewest = createVideo(publisher, "Normal newest", now.minusMinutes(1));
        Video vExpired = createVideo(publisher, "Expired pin", now.minusMinutes(2));

        // Validation: priorityLevel > 1000 or < 0 -> 400; past priorityUntil -> 400
        mockMvc.perform(put("/api/v1/admin/videos/" + vHigh.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"priorityLevel\":1001}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/admin/videos/" + vHigh.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"priorityLevel\":100,\"priorityUntil\":\"2020-01-01T00:00:00\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PRIORITY_UNTIL"));

        // Pin vHigh (priority 1000), Pin vLow (priority 50)
        mockMvc.perform(put("/api/v1/admin/videos/" + vHigh.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pinned\":true,\"priorityLevel\":1000,\"reason\":\"Top video\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.pinned").value(true))
            .andExpect(jsonPath("$.data.priorityLevel").value(1000));

        mockMvc.perform(put("/api/v1/admin/videos/" + vLow.getId() + "/priority")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"pinned\":true,\"priorityLevel\":50}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk());

        // Set expired pin directly on vExpired to test query-time expiration
        vExpired.setPinned(true);
        vExpired.setPriorityLevel(900);
        vExpired.setPriorityUntil(now.minusMinutes(10));
        videoRepository.saveAndFlush(vExpired);

        // Traverse ALL pages with cursor V2 (size=2)
        List<Long> allFeedIds = new ArrayList<>();
        String cursor = null;
        int guard = 0;
        do {
            var req = get("/api/v1/videos/feed").param("size", "2");
            if (cursor != null) {
                req = req.param("cursor", cursor);
            }
            MvcResult res = mockMvc.perform(req).andExpect(status().isOk()).andReturn();
            JsonNode data = objectMapper.readTree(res.getResponse().getContentAsString()).path("data");
            data.path("items").forEach(item -> allFeedIds.add(item.path("id").asLong()));
            boolean hasNext = data.path("hasNext").asBoolean();
            cursor = hasNext ? data.path("nextCursor").asText() : null;
            if (cursor != null) {
                String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
                assertThat(decoded).startsWith("v2|");
            }
            guard++;
        } while (cursor != null && guard < 100);

        assertThat(allFeedIds).doesNotHaveDuplicates();
        assertThat(allFeedIds).contains(vHigh.getId(), vLow.getId(), vNewest.getId(), vExpired.getId());
        assertThat(allFeedIds.indexOf(vHigh.getId())).isLessThan(allFeedIds.indexOf(vLow.getId()));
        assertThat(allFeedIds.indexOf(vLow.getId())).isLessThan(allFeedIds.indexOf(vNewest.getId()));
        assertThat(allFeedIds.indexOf(vNewest.getId())).isLessThan(allFeedIds.indexOf(vExpired.getId()));

        // V1 backward-compatible cursor (<createdAt>|<id>) works safely
        String v1Raw = vNewest.getCreatedAt().toString() + "|" + vNewest.getId();
        String v1Cursor = Base64.getUrlEncoder().withoutPadding().encodeToString(v1Raw.getBytes(StandardCharsets.UTF_8));
        MvcResult v1Res = mockMvc.perform(get("/api/v1/videos/feed")
                .param("size", "20")
                .param("cursor", v1Cursor))
            .andExpect(status().isOk())
            .andReturn();
        List<Long> v1Ids = new ArrayList<>();
        objectMapper.readTree(v1Res.getResponse().getContentAsString()).path("data").path("items")
            .forEach(item -> v1Ids.add(item.path("id").asLong()));
        assertThat(v1Ids).contains(vExpired.getId());
        assertThat(v1Ids).doesNotContain(vHigh.getId(), vLow.getId(), vNewest.getId());

        // Profile videos (/users/{userId}/videos) MUST NOT apply Pin/Priority -> vNewest comes first!
        mockMvc.perform(get("/api/v1/users/" + publisher.getId() + "/videos")
                .param("page", "0")
                .param("size", "10"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].id").value(vNewest.getId()));

        // Reset priority on vHigh -> pinned=false, priorityLevel=0, priorityUntil=null + RESET_PRIORITY log
        mockMvc.perform(post("/api/v1/admin/videos/" + vHigh.getId() + "/priority/reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"End promo\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.pinned").value(false))
            .andExpect(jsonPath("$.data.priorityLevel").value(0))
            .andExpect(jsonPath("$.data.priorityUntil").isEmpty());
    }
}
