package com.smartshop.modules.user;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class UserProfileIntegrationTest {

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
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private MediaDeleteOutboxRepository outboxRepository;

    @MockitoBean
    private StorageProvider storageProvider;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    private User customer;
    private User seller;
    private User admin;
    private String customerToken;
    private String sellerToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0));

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        customer = createUserWithRole("prof-cust-" + suffix + "@smartshop.local", "Customer Old", "CUSTOMER");
        seller = createUserWithRole("prof-sell-" + suffix + "@smartshop.local", "Seller Old", "SELLER");
        admin = createUserWithRole("prof-adm-" + suffix + "@smartshop.local", "Admin Old", "ADMIN");

        customerToken = jwtService.generateToken(customer.getId(), customer.getEmail(), List.of("CUSTOMER"));
        sellerToken = jwtService.generateToken(seller.getId(), seller.getEmail(), List.of("SELLER"));
        adminToken = jwtService.generateToken(admin.getId(), admin.getEmail(), List.of("ADMIN"));
    }

    @Test
    void profileUpdatesWorkForAllActiveRolesAndValidateInputs() throws Exception {
        // Guest blocked
        mockMvc.perform(put("/api/v1/users/me")
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("fullName", "Guest"))))
            .andExpect(status().isUnauthorized());

        // Customer updates fullName + phone (trimmed)
        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "fullName", "  Nguyen Van A  ",
                    "phone", "  0901234567  "
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.fullName").value("Nguyen Van A"))
            .andExpect(jsonPath("$.data.phone").value("0901234567"))
            .andExpect(jsonPath("$.data.email").value(customer.getEmail()))
            .andExpect(jsonPath("$.data.passwordHash").doesNotExist());

        // Blank phone normalizes to null
        Map<String, Object> clearPhoneBody = new HashMap<>();
        clearPhoneBody.put("fullName", "Nguyen Van A");
        clearPhoneBody.put("phone", "   ");
        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(clearPhoneBody)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.phone").doesNotExist());

        // Seller & Admin can update their own profiles
        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("fullName", "Seller Updated"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.fullName").value("Seller Updated"));

        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("fullName", "Admin Updated"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.fullName").value("Admin Updated"));

        // Validation rejections
        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("fullName", "   "))))
            .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("fullName", "a".repeat(151)))))
            .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "fullName", "Valid Name",
                    "phone", "1".repeat(21)
                ))))
            .andExpect(status().isBadRequest());
    }

    @Test
    void avatarUpdateLifecycleDetachesOldAvatarRollsBackOnFailureAndPreservesSharedMedia() throws Exception {
        MediaFile firstAvatar = createImageMedia(customer, MediaPurpose.USER_AVATAR, MediaType.IMAGE, MediaStatus.PENDING_ATTACH);
        String expectedFirstUrl = "https://cdn.smartshop.test/" + firstAvatar.getStorageKey();

        // Attach first avatar
        mockMvc.perform(put("/api/v1/users/me/avatar")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", firstAvatar.getId()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.avatarUrl").value(expectedFirstUrl));

        assertThat(mediaFileRepository.findById(firstAvatar.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);

        // Idempotent re-submit with same mediaId
        mockMvc.perform(put("/api/v1/users/me/avatar")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", firstAvatar.getId()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.avatarUrl").value(expectedFirstUrl));
        assertThat(outboxRepository.existsByMediaId(firstAvatar.getId())).isFalse();

        // Reject other user's media & roll back keeping firstAvatar intact
        MediaFile otherUserMedia = createImageMedia(seller, MediaPurpose.USER_AVATAR, MediaType.IMAGE, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(put("/api/v1/users/me/avatar")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", otherUserMedia.getId()))))
            .andExpect(status().isForbidden());

        assertThat(userRepository.findById(customer.getId()).orElseThrow().getAvatarUrl()).isEqualTo(expectedFirstUrl);
        assertThat(mediaFileRepository.findById(firstAvatar.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(firstAvatar.getId())).isFalse();

        // Reject wrong purpose & wrong status
        MediaFile wrongPurpose = createImageMedia(customer, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(put("/api/v1/users/me/avatar")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", wrongPurpose.getId()))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_PURPOSE_ENTITY_MISMATCH"));

        MediaFile uploadingMedia = createImageMedia(customer, MediaPurpose.USER_AVATAR, MediaType.IMAGE, MediaStatus.UPLOADING);
        mockMvc.perform(put("/api/v1/users/me/avatar")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", uploadingMedia.getId()))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_INVALID_STATUS"));

        assertThat(userRepository.findById(customer.getId()).orElseThrow().getAvatarUrl()).isEqualTo(expectedFirstUrl);

        // Replace with second avatar -> firstAvatar detached & queued to outbox
        MediaFile secondAvatar = createImageMedia(customer, MediaPurpose.USER_AVATAR, MediaType.IMAGE, MediaStatus.PENDING_ATTACH);
        String expectedSecondUrl = "https://cdn.smartshop.test/" + secondAvatar.getStorageKey();

        mockMvc.perform(put("/api/v1/users/me/avatar")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", secondAvatar.getId()))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.avatarUrl").value(expectedSecondUrl));

        assertThat(mediaFileRepository.findById(firstAvatar.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(firstAvatar.getId())).isTrue();
        assertThat(mediaFileRepository.findById(secondAvatar.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);

        // If secondAvatar is also referenced elsewhere, replacing it preserves secondAvatar & does not enqueue outbox
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(secondAvatar)
            .entityType(MediaEntityType.STORE)
            .entityId(999999L)
            .displayOrder(0)
            .build());

        MediaFile thirdAvatar = createImageMedia(customer, MediaPurpose.USER_AVATAR, MediaType.IMAGE, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(put("/api/v1/users/me/avatar")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("mediaId", thirdAvatar.getId()))))
            .andExpect(status().isOk());

        assertThat(mediaFileRepository.findById(secondAvatar.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(secondAvatar.getId())).isFalse();
    }

    private User createUserWithRole(String email, String fullName, String roleName) {
        User user = userRepository.save(User.builder()
            .email(email)
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName(fullName)
            .status(UserStatus.ACTIVE)
            .build());
        Role role = roleRepository.findByName(roleName).orElseThrow();
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private MediaFile createImageMedia(User owner, MediaPurpose purpose, MediaType mediaType, MediaStatus status) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(mediaType)
            .storageKey("public/user-avatar/" + UUID.randomUUID() + ".webp")
            .originalFilename("avatar.webp")
            .mimeType("image/webp")
            .sizeBytes(20480L)
            .snapshotProtected(false)
            .status(status)
            .expiresAt(status == MediaStatus.PENDING_ATTACH ? LocalDateTime.now().plusHours(24) : null)
            .build());
    }
}
