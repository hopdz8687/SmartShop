package com.smartshop.modules.chat;

import com.smartshop.modules.chat.dto.CreateConversationRequest;
import com.smartshop.modules.chat.entity.ChatIdentityType;
import com.smartshop.modules.chat.entity.Message;
import com.smartshop.modules.chat.entity.MessageSenderIdentityType;
import com.smartshop.modules.chat.entity.MessageType;
import com.smartshop.modules.chat.repository.ConversationParticipantRepository;
import com.smartshop.modules.chat.repository.ConversationRepository;
import com.smartshop.modules.chat.repository.MessageRepository;
import com.smartshop.modules.chat.service.ChatService;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaCleanupService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.media.storage.StoragePutRequest;
import com.smartshop.modules.media.storage.StoragePutResult;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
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

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ChatMediaIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private ConversationRepository conversationRepository;

    @Autowired
    private ConversationParticipantRepository participantRepository;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private MediaDeleteOutboxRepository outboxRepository;

    @Autowired
    private MediaCleanupService mediaCleanupService;

    @Autowired
    private ChatService chatService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;
    private final List<Long> createdUserIds = new ArrayList<>();
    private final List<Long> createdStoreIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        when(storageProvider.putObject(any(StoragePutRequest.class))).thenAnswer(inv -> {
            StoragePutRequest req = inv.getArgument(0);
            try (var is = req.getInputStream()) {
                is.readAllBytes();
            }
            return new StoragePutResult("private-bucket", req.getStorageKey(), "etag-" + UUID.randomUUID());
        });
        when(storageProvider.generatePresignedGetUrl(any(MediaVisibility.class), anyString(), any(Duration.class)))
            .thenAnswer(inv -> "https://r2-private.example/signed/" + inv.getArgument(1, String.class));
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://r2-public.example/" + inv.getArgument(0, String.class));
    }

    @AfterEach
    void tearDown() {
        if (!createdUserIds.isEmpty()) {
            var mediaIds = mediaFileRepository.findAll().stream()
                .filter(m -> createdUserIds.contains(m.getOwner().getId()))
                .map(MediaFile::getId)
                .toList();
            if (!mediaIds.isEmpty()) {
                outboxRepository.deleteAll(outboxRepository.findAll().stream()
                    .filter(o -> mediaIds.contains(o.getMedia().getId()))
                    .toList());
                mediaLinkRepository.deleteAll(mediaLinkRepository.findAll().stream()
                    .filter(l -> mediaIds.contains(l.getMedia().getId()))
                    .toList());
                mediaFileRepository.deleteAllById(mediaIds);
            }
        }

        if (!createdUserIds.isEmpty() || !createdStoreIds.isEmpty()) {
            var convIds = participantRepository.findAll().stream()
                .filter(p -> createdUserIds.contains(p.getUser().getId())
                    || (p.getStore() != null && createdStoreIds.contains(p.getStore().getId())))
                .map(p -> p.getConversation().getId())
                .distinct()
                .toList();
            if (!convIds.isEmpty()) {
                messageRepository.deleteAll(messageRepository.findAll().stream()
                    .filter(m -> convIds.contains(m.getConversation().getId()))
                    .toList());
                participantRepository.deleteAll(participantRepository.findAll().stream()
                    .filter(p -> convIds.contains(p.getConversation().getId()))
                    .toList());
                conversationRepository.deleteAllById(convIds);
            }
        }
        if (!createdStoreIds.isEmpty()) {
            storeRepository.deleteAllById(createdStoreIds);
        }
        if (!createdUserIds.isEmpty()) {
            userRoleRepository.deleteAll(userRoleRepository.findAll().stream()
                .filter(ur -> createdUserIds.contains(ur.getUser().getId()))
                .toList());
            userRepository.deleteAllById(createdUserIds);
        }
        createdStoreIds.clear();
        createdUserIds.clear();
    }

    private User createUser(String roleName, String fullName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email("chatmedia-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .phone("091" + String.valueOf(System.nanoTime()).substring(0, 7))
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

    private Store createStore(User owner, String name) {
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(owner)
            .storeName(name)
            .slug("chatmedia-store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
        createdStoreIds.add(store.getId());
        return store;
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    private MockMultipartFile validJpegFile(String name) {
        byte[] bytes = new byte[] {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F', 0x00, 0x01
        };
        return new MockMultipartFile("file", name, "image/jpeg", bytes);
    }

    private MockMultipartFile validMp4File(String name) {
        byte[] bytes = new byte[] {
            0x00, 0x00, 0x00, 0x18, 'f', 't', 'y', 'p', 'm', 'p', '4', '2', 0x00, 0x00, 0x00, 0x00
        };
        return new MockMultipartFile("file", name, "video/mp4", bytes);
    }

    private Long uploadMedia(String token, MockMultipartFile file, MediaPurpose purpose) throws Exception {
        MvcResult result = mockMvc.perform(multipart("/api/v1/media/upload")
                .file(file)
                .param("purpose", purpose.name())
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isCreated())
            .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        return root.path("data").path("mediaId").asLong();
    }

    @Test
    void textOnlySingleImageSingleVideoMultipleImagesAndMixedMedia() throws Exception {
        User customer = createUser("CUSTOMER", "Buyer One");
        User seller = createUser("SELLER", "Seller One");
        Store store = createStore(seller, "Tech Shop");
        String custToken = tokenFor(customer, "CUSTOMER");
        String sellerToken = tokenFor(seller, "SELLER");

        Long convId = chatService.openOrCreateConversation(
            customer.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.STORE)
                .targetId(store.getId())
                .build()
        ).conversation().getId();

        // 1. Text-only message
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Xin chào shop\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.messageType").value("TEXT"))
            .andExpect(jsonPath("$.data.media.length()").value(0));

        // 2. Single image (media-only, null content)
        Long img1 = uploadMedia(custToken, validJpegFile("a.jpg"), MediaPurpose.CHAT_MEDIA);
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":[" + img1 + "]}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.messageType").value("IMAGE"))
            .andExpect(jsonPath("$.data.content").doesNotExist())
            .andExpect(jsonPath("$.data.media.length()").value(1))
            .andExpect(jsonPath("$.data.media[0].mediaId").value(img1));

        // 3. Single video
        Long vid1 = uploadMedia(custToken, validMp4File("clip.mp4"), MediaPurpose.CHAT_MEDIA);
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":[" + vid1 + "]}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.messageType").value("VIDEO"))
            .andExpect(jsonPath("$.data.media.length()").value(1));

        // 4. Multiple images (3 images with text)
        Long m1 = uploadMedia(sellerToken, validJpegFile("1.jpg"), MediaPurpose.CHAT_MEDIA);
        Long m2 = uploadMedia(sellerToken, validJpegFile("2.jpg"), MediaPurpose.CHAT_MEDIA);
        Long m3 = uploadMedia(sellerToken, validJpegFile("3.jpg"), MediaPurpose.CHAT_MEDIA);
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Ảnh sản phẩm\",\"mediaIds\":[" + m1 + "," + m2 + "," + m3 + "]}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.messageType").value("IMAGE"))
            .andExpect(jsonPath("$.data.senderIdentityType").value("STORE"))
            .andExpect(jsonPath("$.data.media.length()").value(3))
            .andExpect(jsonPath("$.data.media[0].displayOrder").value(0))
            .andExpect(jsonPath("$.data.media[2].displayOrder").value(2));

        // 5. Mixed images + video (STORE identity)
        Long mixImg = uploadMedia(sellerToken, validJpegFile("mix.jpg"), MediaPurpose.CHAT_MEDIA);
        Long mixVid = uploadMedia(sellerToken, validMp4File("mix.mp4"), MediaPurpose.CHAT_MEDIA);
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Ảnh và video thực tế\",\"mediaIds\":[" + mixImg + "," + mixVid + "]}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.messageType").value("MEDIA"))
            .andExpect(jsonPath("$.data.media.length()").value(2));

        // Signed URL access works for participant
        mockMvc.perform(get("/api/v1/media/" + img1 + "/access-url")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.signedUrl").value("https://r2-private.example/signed/"
                + mediaFileRepository.findById(img1).orElseThrow().getStorageKey()));
    }

    @Test
    void rejectsLimitViolationsInvalidMimeOversizedWrongOwnerWrongPurposeAndNonMember() throws Exception {
        User u1 = createUser("CUSTOMER", "User 1");
        User u2 = createUser("CUSTOMER", "User 2");
        User outsider = createUser("CUSTOMER", "Outsider");
        User admin = createUser("ADMIN", "Admin Outsider");

        String t1 = tokenFor(u1, "CUSTOMER");
        String t2 = tokenFor(u2, "CUSTOMER");
        String tOut = tokenFor(outsider, "CUSTOMER");
        String tAdmin = tokenFor(admin, "ADMIN");

        Long convId = chatService.openOrCreateConversation(
            u1.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(u2.getId())
                .build()
        ).conversation().getId();

        // 6. Reject > 5 files
        List<Long> sixImages = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            sixImages.add(uploadMedia(t1, validJpegFile("img" + i + ".jpg"), MediaPurpose.CHAT_MEDIA));
        }
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":" + sixImages + "}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_ATTACHMENT_LIMIT_EXCEEDED"));

        // 7. Reject 2 videos in one message
        Long v1 = uploadMedia(t1, validMp4File("v1.mp4"), MediaPurpose.CHAT_MEDIA);
        Long v2 = uploadMedia(t1, validMp4File("v2.mp4"), MediaPurpose.CHAT_MEDIA);
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":[" + v1 + "," + v2 + "]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_ATTACHMENT_LIMIT_EXCEEDED"));

        // 8. Reject oversized image (> 5 MB)
        byte[] largeImage = new byte[5 * 1024 * 1024 + 10];
        largeImage[0] = (byte) 0xFF;
        largeImage[1] = (byte) 0xD8;
        largeImage[2] = (byte) 0xFF;
        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "huge.jpg", "image/jpeg", largeImage))
                .param("purpose", "CHAT_MEDIA")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_FILE_TOO_LARGE"));

        // 9. Reject spoofed MIME
        mockMvc.perform(multipart("/api/v1/media/upload")
                .file(new MockMultipartFile("file", "bad.jpg", "image/jpeg", "<html>fake</html>".getBytes()))
                .param("purpose", "CHAT_MEDIA")
                .header("Authorization", "Bearer " + t1))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_UNSUPPORTED_FORMAT"));

        // 10. Reject media owned by another user
        Long u2Media = uploadMedia(t2, validJpegFile("u2.jpg"), MediaPurpose.CHAT_MEDIA);
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":[" + u2Media + "]}"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        // 11. Reject media with wrong purpose
        Long productImg = uploadMedia(t1, validJpegFile("prod.jpg"), MediaPurpose.PRODUCT_IMAGE);
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":[" + productImg + "]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_PURPOSE_ENTITY_MISMATCH"));

        // 12. Reject outsider sending message with valid media
        Long outMedia = uploadMedia(tOut, validJpegFile("out.jpg"), MediaPurpose.CHAT_MEDIA);
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + tOut)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":[" + outMedia + "]}"))
            .andExpect(status().isForbidden());

        // Attach a valid media by u1, then test signed URL restrictions
        Long validMedia = sixImages.getFirst();
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":[" + validMedia + "]}"))
            .andExpect(status().isCreated());

        // 13. Outsider cannot access signed URL
        mockMvc.perform(get("/api/v1/media/" + validMedia + "/access-url")
                .header("Authorization", "Bearer " + tOut))
            .andExpect(status().isNotFound());

        // 14. Admin outside conversation CANNOT bypass
        mockMvc.perform(get("/api/v1/media/" + validMedia + "/access-url")
                .header("Authorization", "Bearer " + tAdmin))
            .andExpect(status().isNotFound());
    }

    @Test
    void atomicRollbackOnAttachFailureAndCleanupOfExpiredOrphanMediaAndLegacyRegression() throws Exception {
        User u1 = createUser("SELLER", "Seller A");
        User u2 = createUser("SELLER", "Seller B");
        Store s1 = createStore(u1, "Store A");
        Store s2 = createStore(u2, "Store B");
        String t1 = tokenFor(u1, "SELLER");
        String t2 = tokenFor(u2, "SELLER");

        // STORE <-> STORE conversation
        Long convId = chatService.openOrCreateConversation(
            u1.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.STORE)
                .targetIdentityType(ChatIdentityType.STORE)
                .targetId(s2.getId())
                .build()
        ).conversation().getId();

        Long m1 = uploadMedia(t1, validJpegFile("ok.jpg"), MediaPurpose.CHAT_MEDIA);
        Long m2 = uploadMedia(t1, validJpegFile("used.jpg"), MediaPurpose.CHAT_MEDIA);

        // Attach m2 first
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"mediaIds\":[" + m2 + "]}"))
            .andExpect(status().isCreated());

        long messageCountBefore = messageRepository.findAll().stream()
            .filter(m -> m.getConversation().getId().equals(convId))
            .count();

        // 15. Atomic rollback: [m1 (valid), m2 (already ATTACHED)] must fail and NOT create a Message
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + t1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Should rollback\",\"mediaIds\":[" + m1 + "," + m2 + "]}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_INVALID_STATUS"));

        long messageCountAfter = messageRepository.findAll().stream()
            .filter(m -> m.getConversation().getId().equals(convId))
            .count();
        assertThat(messageCountAfter).isEqualTo(messageCountBefore);
        assertThat(mediaFileRepository.findById(m1).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_ATTACH);
        assertThat(mediaLinkRepository.existsByMediaId(m1)).isFalse();

        // 16. Expired orphan media cleanup
        MediaFile orphan = mediaFileRepository.findById(m1).orElseThrow();
        orphan.setExpiresAt(java.time.LocalDateTime.now().minusDays(2));
        mediaFileRepository.saveAndFlush(orphan);
        int cleaned = mediaCleanupService.cleanupExpiredMedia();
        assertThat(cleaned).isGreaterThanOrEqualTo(1);
        assertThat(mediaFileRepository.findById(m1).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(m1)).isTrue();

        // 19. Legacy TEXT and SYSTEM message regression
        messageRepository.saveAndFlush(Message.builder()
            .conversation(conversationRepository.findById(convId).orElseThrow())
            .sender(u1)
            .senderIdentityType(MessageSenderIdentityType.SYSTEM)
            .content("System notice")
            .messageType(MessageType.SYSTEM)
            .build());

        mockMvc.perform(get("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + t2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andExpect(jsonPath("$.data.content[0].media.length()").value(1))
            .andExpect(jsonPath("$.data.content[1].messageType").value("SYSTEM"))
            .andExpect(jsonPath("$.data.content[1].media.length()").value(0));
    }
}
