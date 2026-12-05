package com.smartshop.modules.video;

import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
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
import com.smartshop.modules.video.repository.VideoCommentLikeRepository;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import com.smartshop.security.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class VideoCommentUpgradeIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private VideoRepository videoRepository;
    @Autowired private VideoCommentRepository videoCommentRepository;
    @Autowired private VideoCommentLikeRepository videoCommentLikeRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private TransactionTemplate transactionTemplate;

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
        transactionTemplate.executeWithoutResult(status -> {
            if (!createdVideoIds.isEmpty()) {
                for (Long videoId : createdVideoIds) {
                    List<Long> commentIds = videoCommentRepository.findIdsByVideoIdOrderByIdAsc(videoId);
                    if (!commentIds.isEmpty()) {
                        List<MediaLink> links = mediaLinkRepository.findByEntityTypeAndEntityIdIn(
                            MediaEntityType.VIDEO_COMMENT,
                            commentIds
                        );
                        if (!links.isEmpty()) {
                            mediaLinkRepository.deleteAllInBatch(links);
                        }
                        videoCommentLikeRepository.deleteByVideoId(videoId);
                        videoCommentRepository.deleteRepliesByVideoId(videoId);
                        videoCommentRepository.deleteByVideoId(videoId);
                    }
                }
                videoRepository.deleteAllById(createdVideoIds);
                createdVideoIds.clear();
            }
            if (!createdMediaIds.isEmpty()) {
                outboxRepository.deleteAllInBatch(
                    outboxRepository.findAll().stream()
                        .filter(o -> createdMediaIds.contains(o.getMedia().getId()))
                        .toList()
                );
                mediaFileRepository.deleteAllById(createdMediaIds);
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
        });
    }

    private User createUser(String roleName, String fullName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email("vid-up-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .phone("093" + String.valueOf(System.nanoTime()).substring(0, 7))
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

    private Video createVideo(User publisher) {
        Video video = videoRepository.saveAndFlush(Video.builder()
            .user(publisher)
            .caption("Video " + UUID.randomUUID())
            .build());
        createdVideoIds.add(video.getId());
        return video;
    }

    private MediaFile createPendingMedia(User owner, MediaPurpose purpose, MediaType mediaType, String mimeType) {
        String ext = mediaType == MediaType.IMAGE ? ".jpg" : ".mp4";
        MediaFile file = mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(mediaType)
            .storageKey("public/" + purpose.name().toLowerCase().replace('_', '-') + "/" + UUID.randomUUID() + ext)
            .originalFilename("comment" + ext)
            .mimeType(mimeType)
            .sizeBytes(2048L)
            .status(MediaStatus.PENDING_ATTACH)
            .expiresAt(LocalDateTime.now().plusHours(24))
            .build());
        createdMediaIds.add(file.getId());
        return file;
    }

    @Test
    void rootAndSingleLevelRepliesWithMediaLikesHydrationAndTreeDeleteWorkCorrectly() throws Exception {
        User publisher = createUser("SELLER", "Publisher");
        User u1 = createUser("CUSTOMER", "User 1");
        User u2 = createUser("CUSTOMER", "User 2");
        String t1 = tokenFor(u1, "CUSTOMER");
        String t2 = tokenFor(u2, "CUSTOMER");

        Video video = createVideo(publisher);
        MediaFile rootImage = createPendingMedia(u1, MediaPurpose.VIDEO_COMMENT, MediaType.IMAGE, "image/jpeg");
        MediaFile replyVideo = createPendingMedia(u2, MediaPurpose.VIDEO_COMMENT, MediaType.VIDEO, "video/mp4");

        // 1. Create root comment with 1 image (media-only without text is allowed)
        MvcResult rootRes = mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/comments")
                .header("Authorization", "Bearer " + t1)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "   ",
                    "mediaId", rootImage.getId()
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.depth").value(0))
            .andExpect(jsonPath("$.data.parentCommentId").isEmpty())
            .andExpect(jsonPath("$.data.media.mediaId").value(rootImage.getId()))
            .andExpect(jsonPath("$.data.media.mediaType").value("IMAGE"))
            .andReturn();
        Long rootId = objectMapper.readTree(rootRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        // 2. Create 2 direct replies (one with video media, one text-only)
        MvcResult reply1Res = mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/comments")
                .header("Authorization", "Bearer " + t2)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Reply with video",
                    "parentCommentId", rootId,
                    "mediaId", replyVideo.getId()
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.depth").value(1))
            .andExpect(jsonPath("$.data.parentCommentId").value(rootId))
            .andExpect(jsonPath("$.data.media.mediaId").value(replyVideo.getId()))
            .andExpect(jsonPath("$.data.media.mediaType").value("VIDEO"))
            .andReturn();
        Long reply1Id = objectMapper.readTree(reply1Res.getResponse().getContentAsString()).path("data").path("id").asLong();

        MvcResult reply2Res = mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/comments")
                .header("Authorization", "Bearer " + t1)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Second reply",
                    "parentCommentId", rootId
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.depth").value(1))
            .andReturn();
        Long reply2Id = objectMapper.readTree(reply2Res.getResponse().getContentAsString()).path("data").path("id").asLong();

        // 3. Reject reply to a reply (single-level only)
        mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/comments")
                .header("Authorization", "Bearer " + t1)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Nested reply",
                    "parentCommentId", reply1Id
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VIDEO_COMMENT_REPLY_DEPTH_EXCEEDED"));

        // 4. Like both root and reply1 as u1
        mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/comments/" + rootId + "/likes")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.likeCount").value(1));

        mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/comments/" + reply1Id + "/likes")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.likeCount").value(1));

        // 5. GET root comments with replyLimit=1 (hydrated for u1)
        mockMvc.perform(get("/api/v1/videos/" + video.getId() + "/comments")
                .header("Authorization", "Bearer " + t1)
                .param("replyLimit", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(rootId))
            .andExpect(jsonPath("$.data.content[0].likeCount").value(1))
            .andExpect(jsonPath("$.data.content[0].likedByMe").value(true))
            .andExpect(jsonPath("$.data.content[0].replyCount").value(2))
            .andExpect(jsonPath("$.data.content[0].hasMoreReplies").value(true))
            .andExpect(jsonPath("$.data.content[0].media.mediaId").value(rootImage.getId()))
            .andExpect(jsonPath("$.data.content[0].replies.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].replies[0].id").value(reply1Id))
            .andExpect(jsonPath("$.data.content[0].replies[0].likedByMe").value(true))
            .andExpect(jsonPath("$.data.content[0].replies[0].media.mediaType").value("VIDEO"));

        // 6. GET replies endpoint (guest sees likedByMe=false, page=0 size=10 returns both)
        mockMvc.perform(get("/api/v1/videos/" + video.getId() + "/comments/" + rootId + "/replies"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andExpect(jsonPath("$.data.content[0].id").value(reply1Id))
            .andExpect(jsonPath("$.data.content[0].likedByMe").value(false))
            .andExpect(jsonPath("$.data.content[1].id").value(reply2Id));

        // 7. Non-author u2 cannot delete root; author u1 deletes root -> cascades to replies, likes & media outbox
        mockMvc.perform(delete("/api/v1/videos/" + video.getId() + "/comments/" + rootId)
                .header("Authorization", "Bearer " + t2))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        mockMvc.perform(delete("/api/v1/videos/" + video.getId() + "/comments/" + rootId)
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk());

        assertThat(videoCommentRepository.countByVideoId(video.getId())).isZero();
        assertThat(videoCommentLikeRepository.countByCommentId(rootId)).isZero();
        assertThat(videoCommentLikeRepository.countByCommentId(reply1Id)).isZero();
        assertThat(mediaFileRepository.findById(rootImage.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(mediaFileRepository.findById(replyVideo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findByMediaId(rootImage.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.PENDING);
        assertThat(outboxRepository.findByMediaId(replyVideo.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.PENDING);
    }

    @Test
    void validatesEmptyCommentWrongVideoOwnershipAndRollsBackOnMediaAttachFailure() throws Exception {
        User publisher = createUser("SELLER", "Publisher");
        User other = createUser("CUSTOMER", "Other");
        String tPub = tokenFor(publisher, "SELLER");
        String tOther = tokenFor(other, "CUSTOMER");

        Video video1 = createVideo(publisher);
        Video video2 = createVideo(publisher);

        // Guest -> 401
        mockMvc.perform(post("/api/v1/videos/" + video1.getId() + "/comments")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Guest\"}"))
            .andExpect(status().isUnauthorized());

        // Blank content without media -> 400 VIDEO_COMMENT_EMPTY
        mockMvc.perform(post("/api/v1/videos/" + video1.getId() + "/comments")
                .header("Authorization", "Bearer " + tPub)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"content\":\"   \"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VIDEO_COMMENT_EMPTY"));

        // Parent comment from video1 used on video2 -> 404 VIDEO_COMMENT_NOT_FOUND
        MvcResult v1RootRes = mockMvc.perform(post("/api/v1/videos/" + video1.getId() + "/comments")
                .header("Authorization", "Bearer " + tPub)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Root on video1\"}"))
            .andExpect(status().isCreated())
            .andReturn();
        Long v1RootId = objectMapper.readTree(v1RootRes.getResponse().getContentAsString()).path("data").path("id").asLong();

        mockMvc.perform(post("/api/v1/videos/" + video2.getId() + "/comments")
                .header("Authorization", "Bearer " + tOther)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Cross-video reply",
                    "parentCommentId", v1RootId
                ))))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("VIDEO_COMMENT_NOT_FOUND"));

        // Attaching another user's media -> 403 ACCESS_DENIED and comment insert rolls back
        MediaFile othersMedia = createPendingMedia(publisher, MediaPurpose.VIDEO_COMMENT, MediaType.IMAGE, "image/jpeg");
        long countBefore = videoCommentRepository.countByVideoId(video1.getId());
        mockMvc.perform(post("/api/v1/videos/" + video1.getId() + "/comments")
                .header("Authorization", "Bearer " + tOther)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Steal media",
                    "mediaId", othersMedia.getId()
                ))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));
        assertThat(videoCommentRepository.countByVideoId(video1.getId())).isEqualTo(countBefore);

        // Attaching wrong purpose media -> 400 MEDIA_PURPOSE_ENTITY_MISMATCH and rolls back
        MediaFile wrongPurpose = createPendingMedia(other, MediaPurpose.SOCIAL_COMMENT, MediaType.IMAGE, "image/jpeg");
        mockMvc.perform(post("/api/v1/videos/" + video1.getId() + "/comments")
                .header("Authorization", "Bearer " + tOther)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Wrong purpose",
                    "mediaId", wrongPurpose.getId()
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_PURPOSE_ENTITY_MISMATCH"));
        assertThat(videoCommentRepository.countByVideoId(video1.getId())).isEqualTo(countBefore);
    }
}
