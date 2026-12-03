package com.smartshop.modules.chat;

import com.smartshop.modules.chat.dto.CreateConversationRequest;
import com.smartshop.modules.chat.repository.ConversationRepository;
import com.smartshop.modules.chat.repository.MessageRepository;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ChatIntegrationTest {

    @Autowired
    private WebApplicationContext context;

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
    private MessageRepository messageRepository;

    @Autowired
    private ChatService chatService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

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
        if (!createdUserIds.isEmpty()) {
            var convs = conversationRepository.findAll().stream()
                .filter(c -> createdUserIds.contains(c.getCustomer().getId())
                    || createdStoreIds.contains(c.getStore().getId()))
                .toList();
            var convIds = convs.stream().map(c -> c.getId()).toList();
            if (!convIds.isEmpty()) {
                messageRepository.deleteAll(messageRepository.findAll().stream()
                    .filter(m -> convIds.contains(m.getConversation().getId()))
                    .toList());
                conversationRepository.deleteAll(convs);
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
            .email("chat-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .phone("090" + String.valueOf(System.nanoTime()).substring(0, 7))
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

    private Store createStore(User seller, String name, StoreStatus status) {
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName(name)
            .slug("chat-store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(status)
            .build());
        createdStoreIds.add(store.getId());
        return store;
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    private Long extractId(String json) {
        int start = json.indexOf("\"id\":") + 5;
        int end = json.indexOf(",", start);
        return Long.parseLong(json.substring(start, end).trim());
    }

    @Test
    void customerAndSellerShouldChatAndReopenWithoutDuplicates() throws Exception {
        User customer = createUser("CUSTOMER", "Chat Customer");
        User seller = createUser("SELLER", "Chat Seller");
        Store store = createStore(seller, "Chat Store One", StoreStatus.ACTIVE);

        String custToken = tokenFor(customer, "CUSTOMER");
        String sellerToken = tokenFor(seller, "SELLER");

        // 1. Customer creates conversation with active store
        String createResp = mockMvc.perform(post("/api/v1/conversations")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"storeId\":" + store.getId() + "}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.customerId").value(customer.getId()))
            .andExpect(jsonPath("$.data.storeId").value(store.getId()))
            .andExpect(jsonPath("$.data.storeName").value("Chat Store One"))
            .andExpect(jsonPath("$.data.status").value("OPEN"))
            .andReturn().getResponse().getContentAsString();
        Long conversationId = extractId(createResp);

        // 2. Reopening returns the same conversation ID (no duplicate)
        mockMvc.perform(post("/api/v1/conversations")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"storeId\":" + store.getId() + "}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(conversationId));

        // 3. Customer sends message
        mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Xin chào shop, sản phẩm còn hàng không?\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.conversationId").value(conversationId))
            .andExpect(jsonPath("$.data.senderId").value(customer.getId()))
            .andExpect(jsonPath("$.data.messageType").value("TEXT"))
            .andExpect(jsonPath("$.data.content").value("Xin chào shop, sản phẩm còn hàng không?"));

        // 4. Seller reads conversation list & messages, then replies
        mockMvc.perform(get("/api/v1/conversations")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(conversationId))
            .andExpect(jsonPath("$.data.content[0].lastMessageContent").value("Xin chào shop, sản phẩm còn hàng không?"));

        mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Chào bạn, shop vẫn còn hàng nhé!\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.senderId").value(seller.getId()));

        // 5. Customer reads message history in chronological order
        mockMvc.perform(get("/api/v1/conversations/" + conversationId + "/messages")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(2))
            .andExpect(jsonPath("$.data.content[0].senderId").value(customer.getId()))
            .andExpect(jsonPath("$.data.content[1].senderId").value(seller.getId()));
    }

    @Test
    void shouldEnforceMembershipOwnershipAndAuth() throws Exception {
        User customer1 = createUser("CUSTOMER", "Customer One");
        User customer2 = createUser("CUSTOMER", "Customer Two");
        User seller1 = createUser("SELLER", "Seller One");
        User seller2 = createUser("SELLER", "Seller Two");
        User admin = createUser("ADMIN", "Admin User");

        Store store1 = createStore(seller1, "Store One", StoreStatus.ACTIVE);
        createStore(seller2, "Store Two", StoreStatus.ACTIVE);

        String cust1Token = tokenFor(customer1, "CUSTOMER");
        String cust2Token = tokenFor(customer2, "CUSTOMER");
        String seller2Token = tokenFor(seller2, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        String createResp = mockMvc.perform(post("/api/v1/conversations")
                .header("Authorization", "Bearer " + cust1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"storeId\":" + store1.getId() + "}"))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        Long conversationId = extractId(createResp);

        // Other customer & other seller cannot read or send messages -> 403
        for (String outsiderToken : List.of(cust2Token, seller2Token)) {
            mockMvc.perform(get("/api/v1/conversations/" + conversationId + "/messages")
                    .header("Authorization", "Bearer " + outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

            mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                    .header("Authorization", "Bearer " + outsiderToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"content\":\"Unauthorized message\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));
        }

        // Admin cannot access chat endpoints -> 403
        mockMvc.perform(get("/api/v1/conversations")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isForbidden());

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/conversations"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/conversations")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"storeId\":" + store1.getId() + "}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectInvalidContentAndNonexistentIds() throws Exception {
        User customer = createUser("CUSTOMER", "Validator Customer");
        User seller = createUser("SELLER", "Validator Seller");
        Store activeStore = createStore(seller, "Active Store", StoreStatus.ACTIVE);
        Store suspendedStore = createStore(createUser("SELLER", "Suspended Seller"), "Suspended Store", StoreStatus.SUSPENDED);

        String custToken = tokenFor(customer, "CUSTOMER");

        // Nonexistent store or non-active store -> 404
        mockMvc.perform(post("/api/v1/conversations")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"storeId\":999999}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("STORE_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/conversations")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"storeId\":" + suspendedStore.getId() + "}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("STORE_NOT_FOUND"));

        String createResp = mockMvc.perform(post("/api/v1/conversations")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"storeId\":" + activeStore.getId() + "}"))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        Long conversationId = extractId(createResp);

        // Blank message -> 400
        mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"   \"}"))
            .andExpect(status().isBadRequest());

        // Over 5000 chars -> 400
        String tooLong = "a".repeat(5001);
        mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"" + tooLong + "\"}"))
            .andExpect(status().isBadRequest());

        // Nonexistent conversation -> 404
        mockMvc.perform(get("/api/v1/conversations/999999/messages")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("CONVERSATION_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/conversations/999999/messages")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Hello\"}"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("CONVERSATION_NOT_FOUND"));
    }

    @Test
    void concurrentOpenOrCreateShouldReturnSingleConversationWithoutRollbackError() throws Exception {
        User customer = createUser("CUSTOMER", "Concurrent Customer");
        User seller = createUser("SELLER", "Concurrent Seller");
        Store store = createStore(seller, "Concurrent Store", StoreStatus.ACTIVE);

        int threads = 4;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);

        try {
            Callable<ChatService.ConversationOpenResult> task = () -> {
                ready.countDown();
                start.await();
                return chatService.openOrCreateConversation(
                    customer.getId(),
                    new CreateConversationRequest(store.getId())
                );
            };

            List<Future<ChatService.ConversationOpenResult>> futures = List.of(
                executor.submit(task),
                executor.submit(task),
                executor.submit(task),
                executor.submit(task)
            );

            ready.await();
            start.countDown();

            List<ChatService.ConversationOpenResult> results = new java.util.ArrayList<>();
            for (Future<ChatService.ConversationOpenResult> future : futures) {
                results.add(future.get());
            }

            List<Long> ids = results.stream().map(r -> r.conversation().getId()).distinct().toList();
            assertThat(ids).hasSize(1);
            long createdCount = results.stream().filter(ChatService.ConversationOpenResult::created).count();
            assertThat(createdCount).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void shouldReturnLiveCustomerAvatarStoreLogoAndSenderAvatars() throws Exception {
        User customer = createUser("CUSTOMER", "Avatar Customer");
        customer.setAvatarUrl("https://cdn.smartshop.test/avatars/customer-v1.webp");
        customer = userRepository.saveAndFlush(customer);

        User seller = createUser("SELLER", "Avatar Seller");
        seller.setAvatarUrl("https://cdn.smartshop.test/avatars/seller-v1.webp");
        seller = userRepository.saveAndFlush(seller);

        Store store = createStore(seller, "Avatar Store", StoreStatus.ACTIVE);
        store.setLogoUrl("https://cdn.smartshop.test/logos/store-v1.webp");
        store = storeRepository.saveAndFlush(store);

        String custToken = tokenFor(customer, "CUSTOMER");
        String sellerToken = tokenFor(seller, "SELLER");

        String createResp = mockMvc.perform(post("/api/v1/conversations")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"storeId\":" + store.getId() + "}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.customerAvatarUrl").value("https://cdn.smartshop.test/avatars/customer-v1.webp"))
            .andExpect(jsonPath("$.data.storeLogoUrl").value("https://cdn.smartshop.test/logos/store-v1.webp"))
            .andReturn().getResponse().getContentAsString();
        Long conversationId = extractId(createResp);

        mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Chào shop\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.senderAvatarUrl").value("https://cdn.smartshop.test/avatars/customer-v1.webp"));

        mockMvc.perform(post("/api/v1/conversations/" + conversationId + "/messages")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Chào bạn\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.senderAvatarUrl").value("https://cdn.smartshop.test/avatars/seller-v1.webp"));

        // Customer and Seller both see live avatars/logo in conversation list
        mockMvc.perform(get("/api/v1/conversations")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].storeLogoUrl").value("https://cdn.smartshop.test/logos/store-v1.webp"))
            .andExpect(jsonPath("$.data.content[0].customerAvatarUrl").value("https://cdn.smartshop.test/avatars/customer-v1.webp"));

        mockMvc.perform(get("/api/v1/conversations")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].customerAvatarUrl").value("https://cdn.smartshop.test/avatars/customer-v1.webp"))
            .andExpect(jsonPath("$.data.content[0].storeLogoUrl").value("https://cdn.smartshop.test/logos/store-v1.webp"));

        // Update avatars and store logo, verify live sync in both conversations & messages
        customer.setAvatarUrl("https://cdn.smartshop.test/avatars/customer-v2.webp");
        userRepository.saveAndFlush(customer);
        seller.setAvatarUrl("https://cdn.smartshop.test/avatars/seller-v2.webp");
        userRepository.saveAndFlush(seller);
        store.setLogoUrl("https://cdn.smartshop.test/logos/store-v2.webp");
        storeRepository.saveAndFlush(store);

        mockMvc.perform(get("/api/v1/conversations")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].customerAvatarUrl").value("https://cdn.smartshop.test/avatars/customer-v2.webp"))
            .andExpect(jsonPath("$.data.content[0].storeLogoUrl").value("https://cdn.smartshop.test/logos/store-v2.webp"));

        mockMvc.perform(get("/api/v1/conversations/" + conversationId + "/messages")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].senderAvatarUrl").value("https://cdn.smartshop.test/avatars/customer-v2.webp"))
            .andExpect(jsonPath("$.data.content[1].senderAvatarUrl").value("https://cdn.smartshop.test/avatars/seller-v2.webp"));
    }
}
