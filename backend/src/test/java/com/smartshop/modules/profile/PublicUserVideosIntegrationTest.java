package com.smartshop.modules.profile;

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
import com.smartshop.modules.video.entity.VideoLike;
import com.smartshop.modules.video.repository.VideoCommentRepository;
import com.smartshop.modules.video.repository.VideoLikeRepository;
import com.smartshop.modules.video.repository.VideoRepository;
import com.smartshop.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class PublicUserVideosIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private VideoRepository videoRepository;

    @Autowired
    private VideoLikeRepository videoLikeRepository;

    @Autowired
    private VideoCommentRepository videoCommentRepository;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.local/" + inv.getArgument(0));
        mockMvc = MockMvcBuilders
            .webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    private User createCustomer(String suffix, UserStatus status, LocalDateTime deletedAt) {
        String uid = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        User user = userRepository.save(User.builder()
            .email("vid_prof_" + suffix + "_" + uid + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvalue123456789012345678901234567890123456")
            .fullName("Video User " + suffix)
            .username("vu_" + suffix + "_" + uid)
            .avatarUrl("https://cdn.smartshop.local/v-avatar-" + suffix + ".jpg")
            .status(status)
            .emailVerified(Boolean.TRUE)
            .deletedAt(deletedAt)
            .build());

        Role customerRole = roleRepository.findByName("CUSTOMER")
            .orElseThrow(() -> new IllegalStateException("CUSTOMER role not seeded"));
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(user.getId(), customerRole.getId()))
            .user(user)
            .role(customerRole)
            .build());
        return user;
    }

    private Video createVideoWithMedia(User owner, String caption, LocalDateTime createdAt) {
        Video video = videoRepository.save(Video.builder()
            .user(owner)
            .caption(caption)
            .createdAt(createdAt)
            .updatedAt(createdAt)
            .build());

        String uid = UUID.randomUUID().toString().replace("-", "");
        MediaFile mediaFile = mediaFileRepository.save(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(MediaPurpose.VIDEO_SHOPPING)
            .mediaType(MediaType.VIDEO)
            .storageKey("public/video-shopping/" + uid + ".mp4")
            .originalFilename(uid + ".mp4")
            .mimeType("video/mp4")
            .sizeBytes(102400L)
            .checksumSha256(uid + uid)
            .status(MediaStatus.ATTACHED)
            .build());

        mediaLinkRepository.save(MediaLink.builder()
            .media(mediaFile)
            .entityType(MediaEntityType.VIDEO)
            .entityId(video.getId())
            .displayOrder(0)
            .build());

        return video;
    }

    private String tokenFor(User user) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of("CUSTOMER"), user.getTokenVersion());
    }

    @Test
    void guestAndAuthenticatedViewersSeeOrderedUserVideosWithAccurateMetricsAndIsolation() throws Exception {
        User owner1 = createCustomer("owner1", UserStatus.ACTIVE, null);
        User owner2 = createCustomer("owner2", UserStatus.ACTIVE, null);
        User viewer = createCustomer("viewer", UserStatus.ACTIVE, null);

        LocalDateTime now = LocalDateTime.now();
        Video olderVideo = createVideoWithMedia(owner1, "Older clip", now.minusHours(2));
        Video newerVideo = createVideoWithMedia(owner1, "Newer clip", now.minusHours(1));
        Video owner2Video = createVideoWithMedia(owner2, "Other user clip", now);

        videoLikeRepository.save(VideoLike.builder().video(newerVideo).user(viewer).build());
        videoCommentRepository.save(VideoComment.builder()
            .video(newerVideo)
            .user(viewer)
            .depth(0)
            .content("Nice video!")
            .build());

        // Guest request: newest first, only owner1 videos, likedByMe=false
        mockMvc.perform(get("/api/v1/users/{userId}/videos", owner1.getId())
                .param("page", "0")
                .param("size", "12"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.totalElements").value(2))
            .andExpect(jsonPath("$.data.content", hasSize(2)))
            .andExpect(jsonPath("$.data.content[0].id").value(newerVideo.getId()))
            .andExpect(jsonPath("$.data.content[0].caption").value("Newer clip"))
            .andExpect(jsonPath("$.data.content[0].publisher.id").value(owner1.getId()))
            .andExpect(jsonPath("$.data.content[0].publisher.fullName").value(owner1.getFullName()))
            .andExpect(jsonPath("$.data.content[0].media.url").isNotEmpty())
            .andExpect(jsonPath("$.data.content[0].likeCount").value(1))
            .andExpect(jsonPath("$.data.content[0].commentCount").value(1))
            .andExpect(jsonPath("$.data.content[0].likedByMe").value(false))
            .andExpect(jsonPath("$.data.content[1].id").value(olderVideo.getId()));

        // Authenticated viewer: likedByMe=true on newerVideo
        mockMvc.perform(get("/api/v1/users/{userId}/videos", owner1.getId())
                .header("Authorization", "Bearer " + tokenFor(viewer)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].likedByMe").value(true))
            .andExpect(jsonPath("$.data.content[1].likedByMe").value(false));

        // Owner viewing own public profile videos
        mockMvc.perform(get("/api/v1/users/{userId}/videos", owner1.getId())
                .header("Authorization", "Bearer " + tokenFor(owner1)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(2));

        // Pagination page=0, size=1 then page=1, size=1
        mockMvc.perform(get("/api/v1/users/{userId}/videos", owner1.getId())
                .param("page", "0")
                .param("size", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content", hasSize(1)))
            .andExpect(jsonPath("$.data.content[0].id").value(newerVideo.getId()))
            .andExpect(jsonPath("$.data.last").value(false));

        mockMvc.perform(get("/api/v1/users/{userId}/videos", owner1.getId())
                .param("page", "1")
                .param("size", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content", hasSize(1)))
            .andExpect(jsonPath("$.data.content[0].id").value(olderVideo.getId()))
            .andExpect(jsonPath("$.data.last").value(true));

        // Owner2 isolation
        mockMvc.perform(get("/api/v1/users/{userId}/videos", owner2.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(owner2Video.getId()));
    }

    @Test
    void inactiveLockedDeletedOrMissingUsersReturnNotFoundAndInvalidPaginationIsRejected() throws Exception {
        User activeUser = createCustomer("active_v", UserStatus.ACTIVE, null);
        User lockedUser = createCustomer("locked_v", UserStatus.LOCKED, null);
        User inactiveUser = createCustomer("inactive_v", UserStatus.INACTIVE, null);
        User deletedUser = createCustomer("deleted_v", UserStatus.ACTIVE, LocalDateTime.now());

        mockMvc.perform(get("/api/v1/users/{userId}/videos", 999999999L))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/users/{userId}/videos", lockedUser.getId()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/users/{userId}/videos", inactiveUser.getId()))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/users/{userId}/videos", deletedUser.getId()))
            .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/users/{userId}/videos", activeUser.getId())
                .param("size", "0"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE_SIZE"));

        mockMvc.perform(get("/api/v1/users/{userId}/videos", activeUser.getId())
                .param("page", "-1"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAGE"));

        // /users/me/videos remains protected for guests and works for authenticated user
        mockMvc.perform(get("/api/v1/users/me/videos"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/users/me/videos")
                .header("Authorization", "Bearer " + tokenFor(activeUser)))
            .andExpect(status().isOk());
    }
}
