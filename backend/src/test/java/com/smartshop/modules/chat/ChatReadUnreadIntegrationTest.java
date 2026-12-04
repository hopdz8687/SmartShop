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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ChatReadUnreadIntegrationTest {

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
    @Autowired private ChatService chatService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;
    private final List<Long> createdUserIds = new ArrayList<>();
    private final List<Long> createdStoreIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    @AfterEach
    void tearDown() {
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
            .email("msg05-" + UUID.randomUUID() + "@test.com")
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

    private Store createStore(User owner, String name) {
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(owner)
            .storeName(name)
            .slug("msg05-store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
        createdStoreIds.add(store.getId());
        return store;
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    private Long sendText(String token, Long convId, String content) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"" + content + "\"}"))
            .andExpect(status().isCreated())
            .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
    }

    @Test
    void unreadCountExcludesOwnSystemRecalledDeletedAndClearedMessages() throws Exception {
        User uA = createUser("CUSTOMER", "Reader A");
        User uB = createUser("CUSTOMER", "Sender B");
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

        // 1 & 2. B sends 3 messages, A sends 1 message -> unread for A = 3, unread for B = 1
        Long bMsg1 = sendText(tB, convId, "B1");
        Long bMsg2 = sendText(tB, convId, "B2");
        Long bMsg3 = sendText(tB, convId, "B3");
        sendText(tA, convId, "A1");

        // 3. SYSTEM message -> NOT counted in unread
        messageRepository.saveAndFlush(Message.builder()
            .conversation(conversationRepository.findById(convId).orElseThrow())
            .sender(uB)
            .senderIdentityType(MessageSenderIdentityType.SYSTEM)
            .content("System notice")
            .messageType(MessageType.SYSTEM)
            .build());

        // 4. B recalls bMsg1 -> unread for A drops from 3 to 2
        mockMvc.perform(post("/api/v1/conversations/" + convId + "/messages/" + bMsg1 + "/recall")
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isOk());

        // 5. A deletes bMsg2 for self -> unread for A drops from 2 to 1
        mockMvc.perform(delete("/api/v1/conversations/" + convId + "/messages/" + bMsg2)
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk());

        // Polling GET /messages must NOT mark bMsg3 as read
        mockMvc.perform(get("/api/v1/conversations/" + convId + "/messages")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/conversations")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].unreadCount").value(1));

        mockMvc.perform(get("/api/v1/conversations/unread-count")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalUnreadCount").value(1));

        // 6 & 7 & 8. A deletes conversation -> unreadCount = 0; B sends new message -> reactivated, only new message counts (1, not bMsg3)
        mockMvc.perform(delete("/api/v1/conversations/" + convId)
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/conversations/unread-count")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalUnreadCount").value(0));

        Long bMsg4 = sendText(tB, convId, "B4 after delete");
        assertThat(bMsg4).isGreaterThan(bMsg3);

        mockMvc.perform(get("/api/v1/conversations")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].unreadCount").value(1));
    }

    @Test
    void markReadAuthorizationCrossConvBoundaryIdempotencyLastReadIdAndReadReceipt() throws Exception {
        User uA = createUser("CUSTOMER", "Buyer A");
        User uB = createUser("SELLER", "Seller B");
        User outsider = createUser("CUSTOMER", "Outsider");
        User admin = createUser("ADMIN", "Admin Outsider");
        Store storeB = createStore(uB, "Store B");

        String tA = tokenFor(uA, "CUSTOMER");
        String tB = tokenFor(uB, "SELLER");
        String tOut = tokenFor(outsider, "CUSTOMER");
        String tAdmin = tokenFor(admin, "ADMIN");

        Long conv1 = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.STORE)
                .targetId(storeB.getId())
                .build()
        ).conversation().getId();

        Long conv2 = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uB.getId())
                .build()
        ).conversation().getId();

        Long bMsg1 = sendText(tB, conv1, "From Store B 1");
        Long bMsg2 = sendText(tB, conv1, "From Store B 2");
        Long otherConvMsg = sendText(tB, conv2, "From User B in conv2");

        // 9. Outsider & Admin outside conversation cannot mark read
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tOut))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tAdmin))
            .andExpect(status().isForbidden());

        // 10. Cannot pass lastReadMessageId belonging to conv2 into conv1
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":" + otherConvMsg + "}"))
            .andExpect(status().isNotFound());

        // 12. Sender B calling markRead does NOT mark B's own messages as read
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.markedCount").value(0));

        // 13. A marks read up to bMsg1 -> bMsg2 remains unread (race condition with new message!)
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":" + bMsg1 + "}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.markedCount").value(1))
            .andExpect(jsonPath("$.data.readAt").exists());

        assertThat(messageRepository.findById(bMsg1).orElseThrow().getReadAt()).isNotNull();
        assertThat(messageRepository.findById(bMsg2).orElseThrow().getReadAt()).isNull();

        // 11. A marks all remaining read, then repeats -> idempotent (1 then 0)
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.markedCount").value(1));
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.markedCount").value(0));

        // Sender B sees read = true & readAt on conv1 messages
        mockMvc.perform(get("/api/v1/conversations/" + conv1 + "/messages")
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].read").value(true))
            .andExpect(jsonPath("$.data.content[0].readAt").exists())
            .andExpect(jsonPath("$.data.content[1].read").value(true));

        // 14 & 15. Total unread across paginated conversations (conv2 still has 1 unread even if page size = 1)
        mockMvc.perform(get("/api/v1/conversations?page=0&size=1")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1));

        mockMvc.perform(get("/api/v1/conversations/unread-count")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalUnreadCount").value(1));
    }

    @Test
    void concurrentMarkReadIsIdempotentAndConsistent() throws Exception {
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

        sendText(tB, convId, "M1");
        sendText(tB, convId, "M2");
        sendText(tB, convId, "M3");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Integer> call = () -> {
            ready.countDown();
            start.await();
            MvcResult res = mockMvc.perform(post("/api/v1/conversations/" + convId + "/read")
                    .header("Authorization", "Bearer " + tA))
                .andExpect(status().isOk())
                .andReturn();
            return objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("markedCount").asInt();
        };

        Future<Integer> f1 = pool.submit(call);
        Future<Integer> f2 = pool.submit(call);
        ready.await();
        start.countDown();

        int totalMarked = f1.get() + f2.get();
        pool.shutdown();

        assertThat(totalMarked).isEqualTo(3);

        mockMvc.perform(get("/api/v1/conversations/unread-count")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalUnreadCount").value(0));
    }

    @Test
    void markReadValidatesLastReadMessageIdAgainstOwnSystemRecalledDeletedClearedMissingAndCrossConv() throws Exception {
        User uA = createUser("CUSTOMER", "Val A");
        User uB = createUser("CUSTOMER", "Val B");
        String tA = tokenFor(uA, "CUSTOMER");
        String tB = tokenFor(uB, "CUSTOMER");

        Long conv1 = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uB.getId())
                .build()
        ).conversation().getId();

        // Create an initial message and have A delete conversation so clearedBeforeMessageId is set
        Long oldMsg = sendText(tB, conv1, "Before clear");
        mockMvc.perform(delete("/api/v1/conversations/" + conv1)
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk());

        // B sends new messages to reactivate conv1 for A
        Long peerRecalled = sendText(tB, conv1, "Peer recalled");
        Long peerDeleted = sendText(tB, conv1, "Peer deleted for me");
        Long peerValid1 = sendText(tB, conv1, "Peer valid 1");
        Long peerValid2 = sendText(tB, conv1, "Peer valid 2");
        Long ownMsg = sendText(tA, conv1, "Own msg");
        Long peerAfter = sendText(tB, conv1, "Peer after");

        Message sysMsg = messageRepository.saveAndFlush(Message.builder()
            .conversation(conversationRepository.findById(conv1).orElseThrow())
            .sender(uB)
            .senderIdentityType(MessageSenderIdentityType.SYSTEM)
            .content("System notice")
            .messageType(MessageType.SYSTEM)
            .build());

        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/messages/" + peerRecalled + "/recall")
                .header("Authorization", "Bearer " + tB))
            .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/conversations/" + conv1 + "/messages/" + peerDeleted)
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk());

        // Reject own message
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":" + ownMsg + "}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_LAST_READ_MESSAGE"));

        // Reject SYSTEM message
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":" + sysMsg.getId() + "}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_LAST_READ_MESSAGE"));

        // Reject recalled message
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":" + peerRecalled + "}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_LAST_READ_MESSAGE"));

        // Reject deleted-for-me message
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":" + peerDeleted + "}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MESSAGE_NOT_FOUND"));

        // Reject message at/before clearedBeforeMessageId
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":" + oldMsg + "}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MESSAGE_NOT_FOUND"));

        // Reject non-existent ID
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":999999999}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MESSAGE_NOT_FOUND"));

        // Verify NONE of the invalid requests modified readAt on peerValid1, peerValid2, peerAfter
        assertThat(messageRepository.findById(peerValid1).orElseThrow().getReadAt()).isNull();
        assertThat(messageRepository.findById(peerValid2).orElseThrow().getReadAt()).isNull();
        assertThat(messageRepository.findById(peerAfter).orElseThrow().getReadAt()).isNull();

        // Valid lastReadMessageId = peerValid2: marks peerValid1 & peerValid2 (2 messages),
        // excludes peerRecalled & peerDeleted & oldMsg, and leaves peerAfter unread!
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":" + peerValid2 + "}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.markedCount").value(2));

        assertThat(messageRepository.findById(peerValid1).orElseThrow().getReadAt()).isNotNull();
        assertThat(messageRepository.findById(peerValid2).orElseThrow().getReadAt()).isNotNull();
        assertThat(messageRepository.findById(peerRecalled).orElseThrow().getReadAt()).isNull();
        assertThat(messageRepository.findById(peerDeleted).orElseThrow().getReadAt()).isNull();
        assertThat(messageRepository.findById(peerAfter).orElseThrow().getReadAt()).isNull();

        // Unread count should now be 1 (only peerAfter)
        mockMvc.perform(get("/api/v1/conversations/unread-count")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalUnreadCount").value(1));

        // Repeated call with peerValid2 is idempotent (markedCount = 0)
        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":" + peerValid2 + "}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.markedCount").value(0));
    }

    @Test
    void markReadRejectsCrossConversationLastReadMessageIdWithoutSideEffects() throws Exception {
        User uA = createUser("CUSTOMER", "Cross A");
        User uB = createUser("CUSTOMER", "Cross B");
        User uC = createUser("CUSTOMER", "Cross C");
        String tA = tokenFor(uA, "CUSTOMER");
        String tB = tokenFor(uB, "CUSTOMER");
        String tC = tokenFor(uC, "CUSTOMER");

        Long conv1 = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uB.getId())
                .build()
        ).conversation().getId();

        Long conv2 = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uC.getId())
                .build()
        ).conversation().getId();

        Long msgInConv1 = sendText(tB, conv1, "Unread in conv1");
        Long msgInConv2 = sendText(tC, conv2, "Unread in conv2");

        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":" + msgInConv2 + "}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MESSAGE_NOT_FOUND"));

        assertThat(messageRepository.findById(msgInConv1).orElseThrow().getReadAt()).isNull();
        assertThat(messageRepository.findById(msgInConv2).orElseThrow().getReadAt()).isNull();

        mockMvc.perform(get("/api/v1/conversations/unread-count")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalUnreadCount").value(2));

        mockMvc.perform(get("/api/v1/conversations")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[?(@.id==" + conv1 + ")].unreadCount").value(1))
            .andExpect(jsonPath("$.data.content[?(@.id==" + conv2 + ")].unreadCount").value(1));
    }

    @Test
    void markReadRejectsNonPositiveLastReadMessageIdWithoutSideEffects() throws Exception {
        User uA = createUser("CUSTOMER", "NonPos A");
        User uB = createUser("CUSTOMER", "NonPos B");
        String tA = tokenFor(uA, "CUSTOMER");
        String tB = tokenFor(uB, "CUSTOMER");

        Long conv1 = chatService.openOrCreateConversation(
            uA.getId(),
            CreateConversationRequest.builder()
                .senderIdentityType(ChatIdentityType.USER)
                .targetIdentityType(ChatIdentityType.USER)
                .targetId(uB.getId())
                .build()
        ).conversation().getId();

        Long msg1 = sendText(tB, conv1, "Unread message");

        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":0}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_LAST_READ_MESSAGE"));

        mockMvc.perform(post("/api/v1/conversations/" + conv1 + "/read")
                .header("Authorization", "Bearer " + tA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"lastReadMessageId\":-1}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_LAST_READ_MESSAGE"));

        assertThat(messageRepository.findById(msg1).orElseThrow().getReadAt()).isNull();

        mockMvc.perform(get("/api/v1/conversations/unread-count")
                .header("Authorization", "Bearer " + tA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalUnreadCount").value(1));
    }
}
