package com.smartshop.modules.chat;

import com.smartshop.modules.chat.dto.CreateConversationRequest;
import com.smartshop.modules.chat.entity.ChatIdentityType;
import com.smartshop.modules.chat.entity.Message;
import com.smartshop.modules.chat.entity.MessageSenderIdentityType;
import com.smartshop.modules.chat.entity.MessageType;
import com.smartshop.modules.chat.repository.ConversationParticipantRepository;
import com.smartshop.modules.chat.repository.ConversationRepository;
import com.smartshop.modules.chat.repository.MessageRepository;
import com.smartshop.modules.chat.repository.MessageUserDeletionRepository;
import com.smartshop.modules.chat.service.ChatService;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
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

import java.time.Duration;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ChatDeleteRecallIntegrationTest {

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private ConversationRepository conversationRepository;
    @Autowired private ConversationParticipantRepository participantRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private MessageUserDeletionRepository deletionRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
    @Autowired private ChatService chatService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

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
                var msgIds = messageRepository.findAll().stream()
                    .filter(m -> convIds.contains(m.getConversation().getId()))
                    .map(Message::getId)
                    .toList();
                if (!msgIds.isEmpty()) {
                    deletionRepository.deleteAll(deletionRepository.findAll().stream()
                        .filter(d -> msgIds.contains(d.getMessage().getId()))
                        .toList());
                    messageRepository.deleteAllById(msgIds);
                }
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
            .email("msg04-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .phone("092" + String.valueOf(System.nanoTime()).substring(0, 7))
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
            .slug("msg04-store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
        createdStoreIds.add(store.getId());
        return store;
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    private Long uploadChatImage(String token, String name) throws Exception {
        byte[] bytes = new byte[] {
            (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 'J', 'F', 'I', 'F', 0x00, 0x01
        };
        MockMultipartFile file = new MockMultipartFile("file", name, "image/jpeg", bytes);
        MvcResult res = mockMvc.perform(multipart("/api/v1/media/upload")
                .file(file)
                .param("purpose", MediaPurpose.CHAT_MEDIA.name())
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("mediaId").asLong();
    }

    private Long sendMediaMessage(String token, Long convId, String content, Long mediaId) throws Exception {
        String body = "{\"content\":\"" + content + "\",\"mediaIds\":[" + mediaId + "]}";
        MvcResult res = mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    @Test
    void deleteForMeWorksBothWaysPreservesMediaAndAllowsSystemMessages() throws Exception {
        User uA = createUser("CUSTOMER", "User A");
        User uB = createUser("CUSTOMER", "User B");
        String tA = tokenFor(uA, "CUSTOMER");
        String tB = tokenFor(uB, "CUSTOMER");

        Long convId = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uB.getId())
                .build()
        ).conversation().getId();

        Long mediaId = uploadChatImage(tA, "pic.jpg");
        Long msgId = sendMediaMessage(tA, convId, "Hi B", mediaId);

        Message sysMsg = messageRepository.saveAndFlush(Message.builder()
            .conversation(conversationRepository.findById(convId).orElseThrow())
            .sender(uA)
            .senderIdentityType(MessageSenderIdentityType.SYSTEM)
            .content("System alert")
            .messageType(MessageType.SYSTEM)
            .build());

        // 1 & 3 & 4. A deletes msgId twice (idempotent); Media unchanged; B still sees & gets signed URL
        mockMvc.perform(delete("/api/v1/conversations/" + convId + "/messages/" + msgId)
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/conversations/" + convId + "/messages/" + msgId)
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk());

        assertThat(deletionRepository.findAll().stream()
            .filter(d -> d.getMessage().getId().equals(msgId) && d.getUser().getId().equals(uA.getId()))
            .count()).isEqualTo(1);
        assertThat(mediaFileRepository.findById(mediaId).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(mediaId)).isFalse();

        // A sees only sysMsg, B sees both
        mockMvc.perform(get("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(sysMsg.getId()));

        mockMvc.perform(get("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(2));

        // 21. Signed URL denied for A, allowed for B
        mockMvc.perform(get("/api/v1/media/" + mediaId + "/access-url")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/media/" + mediaId + "/access-url")
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isOk());

        // 5. A can delete SYSTEM message for self
        mockMvc.perform(delete("/api/v1/conversations/" + convId + "/messages/" + sysMsg.getId())
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(0));

        // 2. B deletes msgId too -> B sees only sysMsg, A's deletion independent
        mockMvc.perform(delete("/api/v1/conversations/" + convId + "/messages/" + msgId)
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(sysMsg.getId()));
    }

    @Test
    void recallRulesNoTimeLimitIdempotentAndDetachesMedia() throws Exception {
        User uA = createUser("CUSTOMER", "Sender A");
        User uB = createUser("CUSTOMER", "Receiver B");
        User outsider = createUser("CUSTOMER", "Outsider");
        User admin = createUser("ADMIN", "Admin Outsider");
        String tA = tokenFor(uA, "CUSTOMER");
        String tB = tokenFor(uB, "CUSTOMER");
        String tOut = tokenFor(outsider, "CUSTOMER");
        String tAdmin = tokenFor(admin, "ADMIN");

        Long convId = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uB.getId())
                .build()
        ).conversation().getId();

        // Old TEXT message (30 days ago) -> still recallable (no time limit!)
        Message oldTextMsg = messageRepository.saveAndFlush(Message.builder()
            .conversation(conversationRepository.findById(convId).orElseThrow())
            .sender(uA)
            .senderIdentityType(MessageSenderIdentityType.USER)
            .content("Very old message")
            .messageType(MessageType.TEXT)
            .createdAt(LocalDateTime.now().minusDays(30))
            .build());

        Message sysMsg = messageRepository.saveAndFlush(Message.builder()
            .conversation(conversationRepository.findById(convId).orElseThrow())
            .sender(uA)
            .senderIdentityType(MessageSenderIdentityType.SYSTEM)
            .content("System msg")
            .messageType(MessageType.SYSTEM)
            .build());

        Long mediaId = uploadChatImage(tA, "recall.jpg");
        Long mediaMsgId = sendMediaMessage(tA, convId, "With pic", mediaId);

        // 8, 9, 12, 20. Non-sender, outsider, admin outsider, and SYSTEM recall rejections
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages/" + oldTextMsg.getId() + "/recall")
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages/" + oldTextMsg.getId() + "/recall")
                .header("Authorization", "Bearer " + tOut))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages/" + oldTextMsg.getId() + "/recall")
                .header("Authorization", "Bearer " + tAdmin))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages/" + sysMsg.getId() + "/recall")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("CANNOT_RECALL_SYSTEM_MESSAGE"));

        // 6 & 10. Recall 30-day-old TEXT message succeeds
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages/" + oldTextMsg.getId() + "/recall")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.recalled").value(true))
            .andExpect(jsonPath("$.data.content").doesNotExist());

        // 7 & 11. Recall MEDIA message twice (idempotent), detaches media once
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages/" + mediaMsgId + "/recall")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.recalled").value(true))
            .andExpect(jsonPath("$.data.content").doesNotExist())
            .andExpect(jsonPath("$.data.media.length()").value(0));

        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages/" + mediaMsgId + "/recall")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.recalled").value(true));

        assertThat(mediaLinkRepository.existsByMediaId(mediaId)).isFalse();
        assertThat(mediaFileRepository.findById(mediaId).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(mediaId)).isTrue();

        // 23. Both participants denied signed URL after recall
        mockMvc.perform(get("/api/v1/media/" + mediaId + "/access-url")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/media/" + mediaId + "/access-url")
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isNotFound());
    }

    @Test
    void deleteConversationSingleBothReactivationSharedMediaAndSnapshotProtected() throws Exception {
        User uA = createUser("CUSTOMER", "Buyer A");
        User uSeller = createUser("SELLER", "Seller S");
        Store store = createStore(uSeller, "Store S");
        String tA = tokenFor(uA, "CUSTOMER");
        String tSeller = tokenFor(uSeller, "SELLER");

        // Seller also has a separate USER<->USER conversation with Buyer A
        Long userConvId = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uSeller.getId())
                .build()
        ).conversation().getId();

        Long storeConvId = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.STORE)
                .targetId(store.getId())
                .build()
        ).conversation().getId();

        Long normalMedia = uploadChatImage(tA, "normal.jpg");
        Long sharedMedia = uploadChatImage(tA, "shared.jpg");
        Long protectedMedia = uploadChatImage(tA, "protected.jpg");

        sendMediaMessage(tA, storeConvId, "Normal", normalMedia);
        sendMediaMessage(tA, storeConvId, "Shared", sharedMedia);
        sendMediaMessage(tA, storeConvId, "Protected", protectedMedia);

        // Mark protectedMedia as snapshotProtected, and add a PRODUCT link to sharedMedia
        MediaFile protFile = mediaFileRepository.findById(protectedMedia).orElseThrow();
        protFile.setSnapshotProtected(true);
        mediaFileRepository.saveAndFlush(protFile);

        MediaFile sharedFile = mediaFileRepository.findById(sharedMedia).orElseThrow();
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(sharedFile)
            .entityType(MediaEntityType.PRODUCT)
            .entityId(999999L)
            .displayOrder(0)
            .build());

        // 13 & 22. A deletes storeConvId -> hidden for A, B still sees history & signed URL; userConvId unaffected (19)
        mockMvc.perform(delete("/api/v1/conversations/" + storeConvId)
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/conversations")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(userConvId));

        mockMvc.perform(get("/api/v1/media/" + normalMedia + "/access-url")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/media/" + normalMedia + "/access-url")
                .header("Authorization", "Bearer " + tSeller))
            .andExpect(status().isOk());

        // 14, 16, 17, 24. Seller deletes storeConvId -> dual delete triggers cleanup
        mockMvc.perform(delete("/api/v1/conversations/" + storeConvId)
                .header("Authorization", "Bearer " + tSeller))
            .andExpect(status().isOk());

        assertThat(mediaFileRepository.findById(normalMedia).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(normalMedia)).isTrue();

        assertThat(mediaFileRepository.findById(sharedMedia).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(outboxRepository.existsByMediaId(sharedMedia)).isFalse();

        assertThat(mediaFileRepository.findById(protectedMedia).orElseThrow().getStatus()).isEqualTo(MediaStatus.RETAINED);
        assertThat(outboxRepository.existsByMediaId(protectedMedia)).isFalse();

        mockMvc.perform(get("/api/v1/media/" + normalMedia + "/access-url")
                .header("Authorization", "Bearer " + tSeller))
            .andExpect(status().isNotFound());

        // 18. Reactivation: Seller sends a new message -> storeConvId reappears, old 3 messages do NOT reappear
        mockMvc.perform(post("/api/v1/conversations/" + storeConvId + "/messages")
                .header("Authorization", "Bearer " + tSeller)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"New hello after delete\"}"))
            .andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/conversations/" + storeConvId + "/messages")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].content").value("New hello after delete"));
    }

    @Test
    void concurrentDeleteConversationAndConcurrentRecallAreSafeAndConsistent() throws Exception {
        User uA = createUser("CUSTOMER", "Conc A");
        User uB = createUser("CUSTOMER", "Conc B");
        String tA = tokenFor(uA, "CUSTOMER");
        String tB = tokenFor(uB, "CUSTOMER");

        Long convId = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uB.getId())
                .build()
        ).conversation().getId();

        Long mediaId = uploadChatImage(tA, "conc.jpg");
        Long msgId = sendMediaMessage(tA, convId, "Concurrent pic", mediaId);

        // 15 & 26 & 27. Concurrent deleteConversation by A & B + recall by A
        ExecutorService pool = Executors.newFixedThreadPool(3);
        CountDownLatch ready = new CountDownLatch(3);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> delA = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(delete("/api/v1/conversations/" + convId)
                    .header("Authorization", "Bearer " + tA))
                .andReturn().getResponse().getStatus();
        };
        Callable<Integer> delB = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(delete("/api/v1/conversations/" + convId)
                    .header("Authorization", "Bearer " + tB))
                .andReturn().getResponse().getStatus();
        };
        Callable<Integer> recallA = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages/" + msgId + "/recall")
                    .header("Authorization", "Bearer " + tA))
                .andReturn().getResponse().getStatus();
        };

        Future<Integer> f1 = pool.submit(delA);
        Future<Integer> f2 = pool.submit(delB);
        Future<Integer> f3 = pool.submit(recallA);
        ready.await();
        start.countDown();

        assertThat(f1.get()).isEqualTo(200);
        assertThat(f2.get()).isEqualTo(200);
        assertThat(f3.get()).isIn(200, 404);
        pool.shutdown();

        assertThat(mediaLinkRepository.existsByMediaId(mediaId)).isFalse();
        assertThat(mediaFileRepository.findById(mediaId).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.findAll().stream()
            .filter(o -> o.getMedia().getId().equals(mediaId))
            .count()).isEqualTo(1);
    }

    @Test
    void concurrentDeleteForMeIsIdempotentWithoutRollbackOrDuplicate() throws Exception {
        User uA = createUser("CUSTOMER", "DelForMe A");
        User uB = createUser("CUSTOMER", "DelForMe B");
        String tA = tokenFor(uA, "CUSTOMER");
        String tB = tokenFor(uB, "CUSTOMER");

        Long convId = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uB.getId())
                .build()
        ).conversation().getId();

        Long mediaId = uploadChatImage(tA, "dup-del.jpg");
        Long msgId = sendMediaMessage(tA, convId, "Concurrent delete for me", mediaId);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> call1 = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(delete("/api/v1/conversations/" + convId + "/messages/" + msgId)
                    .header("Authorization", "Bearer " + tA))
                .andReturn().getResponse().getStatus();
        };
        Callable<Integer> call2 = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(delete("/api/v1/conversations/" + convId + "/messages/" + msgId)
                    .header("Authorization", "Bearer " + tA))
                .andReturn().getResponse().getStatus();
        };

        Future<Integer> f1 = pool.submit(call1);
        Future<Integer> f2 = pool.submit(call2);
        ready.await();
        start.countDown();

        assertThat(f1.get()).isEqualTo(200);
        assertThat(f2.get()).isEqualTo(200);
        pool.shutdown();

        long deletionCount = deletionRepository.findAll().stream()
            .filter(d -> d.getMessage().getId().equals(msgId) && d.getUser().getId().equals(uA.getId()))
            .count();
        assertThat(deletionCount).isEqualTo(1);

        // Participant B still sees the message
        mockMvc.perform(get("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1));
    }

    @Test
    void concurrentOpenReactivationAndDeleteConversationAreDeadlockFreeAndPreserveClearedHistory() throws Exception {
        User uA = createUser("CUSTOMER", "React A");
        User uB = createUser("CUSTOMER", "React B");
        String tA = tokenFor(uA, "CUSTOMER");

        Long convId = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uB.getId())
                .build()
        ).conversation().getId();

        Long mediaId = uploadChatImage(tA, "old-react.jpg");
        Long oldMsgId = sendMediaMessage(tA, convId, "Old history", mediaId);

        // uA deletes conversation first -> sets deletedAt & clearedBeforeMessageId = oldMsgId
        mockMvc.perform(delete("/api/v1/conversations/" + convId)
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        String openPayload = "{\"senderIdentityType\":\"USER\",\"targetIdentityType\":\"USER\",\"targetId\":" + uB.getId() + "}";

        Callable<Integer> reopenCall = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(post("/api/v1/conversations")
                    .header("Authorization", "Bearer " + tA)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(openPayload))
                .andReturn().getResponse().getStatus();
        };
        Callable<Integer> deleteCall = () -> {
            ready.countDown();
            start.await();
            return mockMvc.perform(delete("/api/v1/conversations/" + convId)
                    .header("Authorization", "Bearer " + tA))
                .andReturn().getResponse().getStatus();
        };

        Future<Integer> f1 = pool.submit(reopenCall);
        Future<Integer> f2 = pool.submit(deleteCall);
        ready.await();
        start.countDown();

        assertThat(f1.get()).isEqualTo(200);
        assertThat(f2.get()).isEqualTo(200);
        pool.shutdown();

        var participantA = participantRepository.findWithIdentitiesByConversationIdOrderByParticipantSlotAsc(convId)
            .stream()
            .filter(p -> p.getUser().getId().equals(uA.getId()))
            .findFirst()
            .orElseThrow();
        assertThat(participantA.getClearedBeforeMessageId()).isEqualTo(oldMsgId);

        // Old history must never reappear
        mockMvc.perform(get("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(0));
    }
}
