package com.smartshop.modules.social;

import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.media.storage.StoragePutRequest;
import com.smartshop.modules.media.storage.StoragePutResult;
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
import org.springframework.mock.web.MockMultipartFile;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SocialPostMediaIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private SocialPostRepository socialPostRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;
    private final List<Long> createdPostIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();
    private final List<Long> createdReportIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0, String.class));
        when(storageProvider.putObject(any(StoragePutRequest.class)))
            .thenAnswer(inv -> {
                StoragePutRequest req = inv.getArgument(0);
                try (var is = req.getInputStream()) {
                    is.readAllBytes();
                }
                return new StoragePutResult("smartshop-public-test", req.getStorageKey(), "etag-test");
            });
    }

    @AfterEach
    void tearDown() {
        for (Long reportId : createdReportIds) {
            jdbcTemplate.update("DELETE FROM social_reports WHERE id = ?", reportId);
        }
        createdReportIds.clear();

        if (!createdUserIds.isEmpty()) {
            List<Long> userPostIds = socialPostRepository.findAll().stream()
                .filter(p -> createdUserIds.contains(p.getAuthorUser().getId()))
                .map(SocialPost::getId)
                .toList();
            List<Long> allPostIds = new ArrayList<>(createdPostIds);
            for (Long id : userPostIds) {
                if (!allPostIds.contains(id)) {
                    allPostIds.add(id);
                }
            }

            if (!allPostIds.isEmpty()) {
                for (Long postId : allPostIds) {
                    jdbcTemplate.update(
                        "DELETE FROM social_moderation_logs WHERE target_type = 'POST' AND target_id = ?",
                        postId
                    );
                    jdbcTemplate.update("DELETE FROM social_post_reactions WHERE post_id = ?", postId);
                    jdbcTemplate.update(
                        "DELETE FROM social_comments WHERE post_id = ? AND parent_comment_id IS NOT NULL",
                        postId
                    );
                    jdbcTemplate.update("DELETE FROM social_comments WHERE post_id = ?", postId);
                }
                List<MediaLink> links = mediaLinkRepository.findByEntityTypeAndEntityIdIn(
                    MediaEntityType.SOCIAL_POST,
                    allPostIds
                );
                if (!links.isEmpty()) {
                    mediaLinkRepository.deleteAllInBatch(links);
                }
                socialPostRepository.deleteAllById(allPostIds);
            }
            createdPostIds.clear();

            List<Long> mediaIds = mediaFileRepository.findAll().stream()
                .filter(m -> createdUserIds.contains(m.getOwner().getId()))
                .map(MediaFile::getId)
                .toList();
            if (!mediaIds.isEmpty()) {
                outboxRepository.deleteAllInBatch(
                    outboxRepository.findAll().stream()
                        .filter(o -> mediaIds.contains(o.getMedia().getId()))
                        .toList()
                );
                mediaFileRepository.deleteAllById(mediaIds);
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
            .email("social02-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .phone("095" + String.valueOf(System.nanoTime()).substring(0, 7))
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

    private byte[] validJpegBytes() {
        return new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F', 0x00, 0x01};
    }

    private byte[] validMp4Bytes() {
        return new byte[] {0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2', 0x00, 0x00, 0x00, 0x00};
    }

    private Long uploadSocialImage(String token) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
            "file", "photo.jpg", "image/jpeg", validJpegBytes()
        );
        MvcResult res = mockMvc.perform(multipart("/api/v1/media/upload")
                .file(file)
                .param("purpose", "SOCIAL_POST")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.visibility").value("PUBLIC"))
            .andExpect(jsonPath("$.data.status").value("PENDING_ATTACH"))
            .andExpect(jsonPath("$.data.publicUrl").isNotEmpty())
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("mediaId").asLong();
    }

    private Long uploadSocialVideo(String token) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
            "file", "clip.mp4", "video/mp4", validMp4Bytes()
        );
        MvcResult res = mockMvc.perform(multipart("/api/v1/media/upload")
                .file(file)
                .param("purpose", "SOCIAL_POST")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.visibility").value("PUBLIC"))
            .andExpect(jsonPath("$.data.mediaType").value("VIDEO"))
            .andExpect(jsonPath("$.data.status").value("PENDING_ATTACH"))
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("mediaId").asLong();
    }

    @Test
    void uploadValidationForSocialPostRespectsFormatAndSizeLimits() throws Exception {
        User u = createUser("CUSTOMER", "Media Upload User");
        String token = tokenFor(u, "CUSTOMER");

        // Valid image & video
        uploadSocialImage(token);
        uploadSocialVideo(token);

        // Unsupported file format
        MockMultipartFile textFile = new MockMultipartFile(
            "file", "note.txt", "text/plain", "hello".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(textFile)
                .param("purpose", "SOCIAL_POST")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_UNSUPPORTED_FORMAT"));

        // Oversized image (> 5 MB)
        byte[] bigImage = new byte[5 * 1024 * 1024 + 10];
        System.arraycopy(validJpegBytes(), 0, bigImage, 0, validJpegBytes().length);
        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "big.jpg", "image/jpeg", bigImage))
                .param("purpose", "SOCIAL_POST")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_FILE_TOO_LARGE"));
    }

    @Test
    void createPostWithMediaValidationOwnershipAndLimits() throws Exception {
        User u1 = createUser("SELLER", "Seller User");
        User u2 = createUser("CUSTOMER", "Other User");
        String t1 = tokenFor(u1, "SELLER");
        String t2 = tokenFor(u2, "CUSTOMER");

        Long img1 = uploadSocialImage(t1);
        Long img2 = uploadSocialImage(t1);
        Long img3 = uploadSocialImage(t1);
        Long img4 = uploadSocialImage(t1);
        Long img5 = uploadSocialImage(t1);
        Long vid1 = uploadSocialVideo(t1);
        Long vid2 = uploadSocialVideo(t1);
        Long otherUserImg = uploadSocialImage(t2);

        // Upload CHAT_MEDIA to test purpose mismatch
        MockMultipartFile chatImgFile = new MockMultipartFile("file", "chat.jpg", "image/jpeg", validJpegBytes());
        MvcResult chatRes = mockMvc.perform(multipart("/api/v1/media/upload")
                .file(chatImgFile)
                .param("purpose", "CHAT_MEDIA")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isCreated())
            .andReturn();
        Long chatMediaId = objectMapper.readTree(chatRes.getResponse().getContentAsString()).path("data").path("mediaId").asLong();

        // Both content blank and no media -> 400 POST_EMPTY_CONTENT
        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"  \",\"mediaIds\":[]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("POST_EMPTY_CONTENT"));

        // Duplicate mediaIds -> 400 MEDIA_DUPLICATE_ID
        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "dup", "mediaIds", List.of(img1, img1)))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_DUPLICATE_ID"));

        // Other user's media -> 403 ACCESS_DENIED and post rolled back
        long postCountBefore = socialPostRepository.count();
        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "stolen", "mediaIds", List.of(otherUserImg)))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));
        assertThat(socialPostRepository.count()).isEqualTo(postCountBefore);

        // Purpose mismatch -> 400 MEDIA_PURPOSE_ENTITY_MISMATCH
        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "wrong purpose", "mediaIds", List.of(chatMediaId)))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_PURPOSE_ENTITY_MISMATCH"));

        // 2 videos -> 400 MEDIA_ATTACHMENT_LIMIT_EXCEEDED
        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "two videos", "mediaIds", List.of(vid1, vid2)))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_ATTACHMENT_LIMIT_EXCEEDED"));

        // 6 total media -> 400 MEDIA_ATTACHMENT_LIMIT_EXCEEDED
        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "six media",
                    "mediaIds", List.of(img1, img2, img3, img4, img5, vid1)
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_ATTACHMENT_LIMIT_EXCEEDED"));

        // Media-only post with 4 images + 1 video (total 5) -> 201
        MvcResult mixedRes = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "mediaIds", List.of(img1, img2, img3, img4, vid1)
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.content").doesNotExist())
            .andExpect(jsonPath("$.data.media.length()").value(5))
            .andExpect(jsonPath("$.data.media[0].mediaId").value(img1))
            .andExpect(jsonPath("$.data.media[0].displayOrder").value(0))
            .andExpect(jsonPath("$.data.media[4].mediaId").value(vid1))
            .andExpect(jsonPath("$.data.media[4].mediaType").value("VIDEO"))
            .andExpect(jsonPath("$.data.media[4].displayOrder").value(4))
            .andReturn();
        Long mixedPostId = objectMapper.readTree(mixedRes.getResponse().getContentAsString()).path("data").path("id").asLong();
        createdPostIds.add(mixedPostId);

        // Already attached media -> 409 MEDIA_ALREADY_ATTACHED (via SocialPost or status != PENDING_ATTACH)
        // Because mediaFileRepository status is now ATTACHED, attachMedia checks PENDING_ATTACH first (400) or already attached (409)
        mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "reuse", "mediaIds", List.of(img1)))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_INVALID_STATUS"));

        // Verify feed, detail, and my-posts all return hydrated media[] in order
        mockMvc.perform(get("/api/v1/social/posts/" + mixedPostId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.media.length()").value(5))
            .andExpect(jsonPath("$.data.media[0].url").isNotEmpty());

        mockMvc.perform(get("/api/v1/social/feed?page=0&size=10&sort=LATEST"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].media.length()").value(5));

        mockMvc.perform(get("/api/v1/social/posts/me?page=0&size=10")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].media.length()").value(5));
    }

    @Test
    void updatePostDiffsReordersDetachesAndPreservesOnOmittedMediaIds() throws Exception {
        User u1 = createUser("CUSTOMER", "Update Media User");
        User u2 = createUser("CUSTOMER", "Other Media User");
        String t1 = tokenFor(u1, "CUSTOMER");
        String t2 = tokenFor(u2, "CUSTOMER");

        Long img1 = uploadSocialImage(t1);
        Long img2 = uploadSocialImage(t1);
        Long img3 = uploadSocialImage(t1);
        Long otherImg = uploadSocialImage(t2);

        MvcResult createRes = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Initial",
                    "mediaIds", List.of(img1, img2)
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        Long postId = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data").path("id").asLong();
        createdPostIds.add(postId);

        // Omitting mediaIds preserves existing media
        mockMvc.perform(put("/api/v1/social/posts/" + postId)
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Updated text only\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").value("Updated text only"))
            .andExpect(jsonPath("$.data.media.length()").value(2))
            .andExpect(jsonPath("$.data.media[0].mediaId").value(img1))
            .andExpect(jsonPath("$.data.media[1].mediaId").value(img2));

        // Duplicate mediaIds on update -> 400
        mockMvc.perform(put("/api/v1/social/posts/" + postId)
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Dup",
                    "mediaIds", List.of(img1, img1)
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_DUPLICATE_ID"));

        // Failed attach during diff (other user's image) rolls back detach & content change!
        mockMvc.perform(put("/api/v1/social/posts/" + postId)
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Should rollback",
                    "mediaIds", List.of(img2, otherImg)
                ))))
            .andExpect(status().isForbidden());

        SocialPost afterRollback = socialPostRepository.findById(postId).orElseThrow();
        assertThat(afterRollback.getContent()).isEqualTo("Updated text only");
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.SOCIAL_POST, postId
        )).hasSize(2);
        assertThat(mediaFileRepository.findById(img1).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);

        // Valid diff: detach img1, keep & reorder img2 (order 1), attach img3 (order 0)
        mockMvc.perform(put("/api/v1/social/posts/" + postId)
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Diff applied",
                    "mediaIds", List.of(img3, img2)
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.media.length()").value(2))
            .andExpect(jsonPath("$.data.media[0].mediaId").value(img3))
            .andExpect(jsonPath("$.data.media[0].displayOrder").value(0))
            .andExpect(jsonPath("$.data.media[1].mediaId").value(img2))
            .andExpect(jsonPath("$.data.media[1].displayOrder").value(1));

        assertThat(mediaFileRepository.findById(img1).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(img1)).isTrue();
        assertThat(mediaFileRepository.findById(img2).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(mediaFileRepository.findById(img3).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
    }

    @Test
    void deletePostDetachesAllMediaEvenWhenPendingReportExists() throws Exception {
        User author = createUser("CUSTOMER", "Delete Author");
        User reporter = createUser("CUSTOMER", "Reporter");
        String tAuthor = tokenFor(author, "CUSTOMER");

        Long img1 = uploadSocialImage(tAuthor);
        Long vid1 = uploadSocialVideo(tAuthor);

        MvcResult createRes = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + tAuthor)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Post with pending report",
                    "mediaIds", List.of(img1, vid1)
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        Long postId = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data").path("id").asLong();
        createdPostIds.add(postId);

        // Insert a PENDING social_reports row directly to verify LOCKED decision #6
        jdbcTemplate.update(
            "INSERT INTO social_reports (target_type, target_id, reporter_user_id, reason_code, status) VALUES ('POST', ?, ?, 'SPAM', 'PENDING')",
            postId, reporter.getId()
        );
        Long reportId = jdbcTemplate.queryForObject(
            "SELECT id FROM social_reports WHERE target_type = 'POST' AND target_id = ? AND reporter_user_id = ?",
            Long.class,
            postId, reporter.getId()
        );
        createdReportIds.add(reportId);

        // Author deletes post -> media detached and queued in outbox, report remains intact
        mockMvc.perform(delete("/api/v1/social/posts/" + postId)
                .header("Authorization", "Bearer " + tAuthor))
            .andExpect(status().isOk());

        assertThat(socialPostRepository.findById(postId).orElseThrow().getStatus())
            .isEqualTo(SocialPostStatus.DELETED);
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.SOCIAL_POST, postId
        )).isEmpty();
        assertThat(mediaFileRepository.findById(img1).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(mediaFileRepository.findById(vid1).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(img1)).isTrue();
        assertThat(outboxRepository.existsByMediaId(vid1)).isTrue();

        Integer remainingReports = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_reports WHERE id = ? AND status = 'PENDING'",
            Integer.class,
            reportId
        );
        assertThat(remainingReports).isEqualTo(1);
    }

    @Test
    void adminHideAndRestorePreserveMediaAndRejectDeletedPostModeration() throws Exception {
        User author = createUser("CUSTOMER", "Post Author");
        User admin = createUser("ADMIN", "Admin Moderator");
        String tAuthor = tokenFor(author, "CUSTOMER");
        String tAdmin = tokenFor(admin, "ADMIN");

        Long imgId = uploadSocialImage(tAuthor);
        MvcResult createRes = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + tAuthor)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Post with media for HIDE/RESTORE",
                    "mediaIds", List.of(imgId)
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        Long postId = objectMapper.readTree(createRes.getResponse().getContentAsString()).path("data").path("id").asLong();
        createdPostIds.add(postId);

        // 1. Admin HIDE -> HIDDEN, media remains ATTACHED, no outbox
        mockMvc.perform(post("/api/v1/admin/social/posts/" + postId + "/moderate")
                .header("Authorization", "Bearer " + tAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIDE\",\"reason\":\"Review media\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.action").value("HIDE"))
            .andExpect(jsonPath("$.data.statusBefore").value("PUBLISHED"))
            .andExpect(jsonPath("$.data.statusAfter").value("HIDDEN"));

        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.SOCIAL_POST, postId)).hasSize(1);
        assertThat(mediaFileRepository.findById(imgId).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(imgId)).isFalse();

        // 2. Admin RESTORE -> PUBLISHED, media still ATTACHED, post returns to public feed
        mockMvc.perform(post("/api/v1/admin/social/posts/" + postId + "/moderate")
                .header("Authorization", "Bearer " + tAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"RESTORE\",\"reason\":\"Cleared\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.action").value("RESTORE"))
            .andExpect(jsonPath("$.data.statusBefore").value("HIDDEN"))
            .andExpect(jsonPath("$.data.statusAfter").value("PUBLISHED"));

        assertThat(mediaFileRepository.findById(imgId).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        mockMvc.perform(get("/api/v1/social/feed").param("size", "20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].id", hasItem(postId.intValue())));

        // 3. Author soft deletes post -> DELETED + deletedAt + media detached & outbox created
        mockMvc.perform(delete("/api/v1/social/posts/" + postId)
                .header("Authorization", "Bearer " + tAuthor))
            .andExpect(status().isOk());

        SocialPost deletedPost = socialPostRepository.findById(postId).orElseThrow();
        assertThat(deletedPost.getStatus()).isEqualTo(SocialPostStatus.DELETED);
        assertThat(deletedPost.getDeletedAt()).isNotNull();
        assertThat(mediaFileRepository.findById(imgId).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(imgId)).isTrue();

        // 4. Admin cannot HIDE or RESTORE a DELETED post -> 409 POST_ALREADY_DELETED
        mockMvc.perform(post("/api/v1/admin/social/posts/" + postId + "/moderate")
                .header("Authorization", "Bearer " + tAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIDE\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("POST_ALREADY_DELETED"));

        mockMvc.perform(post("/api/v1/admin/social/posts/" + postId + "/moderate")
                .header("Authorization", "Bearer " + tAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"RESTORE\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("POST_ALREADY_DELETED"));
    }

    @Test
    void deletePostPreservesSharedMediaAndHistoricalCommentsReactionsReportsLogs() throws Exception {
        User author = createUser("CUSTOMER", "Author");
        User otherUser = createUser("CUSTOMER", "Other User");
        User admin = createUser("ADMIN", "Admin");
        String tAuthor = tokenFor(author, "CUSTOMER");
        String tOther = tokenFor(otherUser, "CUSTOMER");
        String tAdmin = tokenFor(admin, "ADMIN");

        Long soleMediaId = uploadSocialImage(tAuthor);
        Long sharedMediaId = uploadSocialImage(tAuthor);

        MvcResult post1Res = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + tAuthor)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Post 1 with sole and shared media",
                    "mediaIds", List.of(soleMediaId, sharedMediaId)
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        Long post1Id = objectMapper.readTree(post1Res.getResponse().getContentAsString()).path("data").path("id").asLong();
        createdPostIds.add(post1Id);

        MvcResult post2Res = mockMvc.perform(post("/api/v1/social/posts")
                .header("Authorization", "Bearer " + tAuthor)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "content", "Post 2 sharing reference"
                ))))
            .andExpect(status().isCreated())
            .andReturn();
        Long post2Id = objectMapper.readTree(post2Res.getResponse().getContentAsString()).path("data").path("id").asLong();
        createdPostIds.add(post2Id);

        // Add another valid MediaLink on sharedMediaId for post2
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(mediaFileRepository.findById(sharedMediaId).orElseThrow())
            .entityType(MediaEntityType.SOCIAL_POST)
            .entityId(post2Id)
            .displayOrder(0)
            .build());

        // Add reaction, comment, PENDING report, and moderation log on post1
        mockMvc.perform(put("/api/v1/social/posts/" + post1Id + "/reaction")
                .header("Authorization", "Bearer " + tOther)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reactionType\":\"LIKE\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/social/posts/" + post1Id + "/comments")
                .header("Authorization", "Bearer " + tOther)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Historical comment\"}"))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/admin/social/posts/" + post1Id + "/moderate")
                .header("Authorization", "Bearer " + tAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIDE\",\"reason\":\"Temp hide\"}"))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/admin/social/posts/" + post1Id + "/moderate")
                .header("Authorization", "Bearer " + tAdmin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"RESTORE\",\"reason\":\"Restore\"}"))
            .andExpect(status().isOk());

        jdbcTemplate.update(
            "INSERT INTO social_reports (target_type, target_id, reporter_user_id, reason_code, status) VALUES ('POST', ?, ?, 'SPAM', 'PENDING')",
            post1Id, otherUser.getId()
        );
        Long reportId = jdbcTemplate.queryForObject(
            "SELECT id FROM social_reports WHERE target_type = 'POST' AND target_id = ? AND reporter_user_id = ?",
            Long.class,
            post1Id, otherUser.getId()
        );
        createdReportIds.add(reportId);

        // Author soft-deletes post1
        mockMvc.perform(delete("/api/v1/social/posts/" + post1Id)
                .header("Authorization", "Bearer " + tAuthor))
            .andExpect(status().isOk());

        // soleMediaId -> detached, PENDING_DELETE, outbox created
        assertThat(mediaFileRepository.findById(soleMediaId).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(soleMediaId)).isTrue();

        // sharedMediaId -> link to post1 removed, but stays ATTACHED with NO outbox because post2 still links it
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.SOCIAL_POST, post1Id)).isEmpty();
        assertThat(mediaLinkRepository.existsByMediaId(sharedMediaId)).isTrue();
        assertThat(mediaFileRepository.findById(sharedMediaId).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(sharedMediaId)).isFalse();

        // Historical rows remain intact in DB
        assertThat(socialPostRepository.findById(post1Id)).isPresent();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_comments WHERE post_id = ?", Integer.class, post1Id)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_post_reactions WHERE post_id = ?", Integer.class, post1Id)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_reports WHERE id = ? AND status = 'PENDING'", Integer.class, reportId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM social_moderation_logs WHERE target_type = 'POST' AND target_id = ?",
            Integer.class, post1Id)).isEqualTo(2);
    }
}
