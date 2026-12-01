package com.smartshop.modules.media;

import com.smartshop.modules.media.config.MediaR2Properties;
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
import com.smartshop.modules.media.storage.MediaStorageException;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.returns.entity.ReturnReasonType;
import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MediaAccessUrlIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private SellerOrderRepository sellerOrderRepository;

    @Autowired
    private ReturnRequestRepository returnRequestRepository;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private MediaR2Properties mediaR2Properties;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private User customerOwner;
    private User otherCustomer;
    private User sellerOwner;
    private User otherSeller;
    private User adminUser;

    private String customerToken;
    private String otherCustomerToken;
    private String sellerToken;
    private String otherSellerToken;
    private String adminToken;

    private ReturnRequest returnRequest;
    private MediaFile validEvidence;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Role customerRole = ensureRole("CUSTOMER");
        Role sellerRole = ensureRole("SELLER");
        Role adminRole = ensureRole("ADMIN");

        customerOwner = createUser("cust-owner-" + suffix + "@smartshop.local", customerRole);
        otherCustomer = createUser("cust-other-" + suffix + "@smartshop.local", customerRole);
        sellerOwner = createUser("sell-owner-" + suffix + "@smartshop.local", sellerRole);
        otherSeller = createUser("sell-other-" + suffix + "@smartshop.local", sellerRole);
        adminUser = createUser("admin-" + suffix + "@smartshop.local", adminRole);

        customerToken = bearer(customerOwner, "CUSTOMER");
        otherCustomerToken = bearer(otherCustomer, "CUSTOMER");
        sellerToken = bearer(sellerOwner, "SELLER");
        otherSellerToken = bearer(otherSeller, "SELLER");
        adminToken = bearer(adminUser, "ADMIN");

        Store store = storeRepository.save(Store.builder()
            .user(sellerOwner)
            .storeName("Store " + suffix)
            .slug("store-" + suffix)
            .status(StoreStatus.ACTIVE)
            .build());

        storeRepository.save(Store.builder()
            .user(otherSeller)
            .storeName("Other Store " + suffix)
            .slug("other-store-" + suffix)
            .status(StoreStatus.ACTIVE)
            .build());

        Order order = orderRepository.save(Order.builder()
            .user(customerOwner)
            .orderCode("ORD-" + suffix)
            .recipientName("Customer")
            .recipientPhone("0900000000")
            .shippingProvince("HCM")
            .shippingWard("Ward 1")
            .shippingAddress("123 Street")
            .subtotal(BigDecimal.valueOf(100000))
            .totalAmount(BigDecimal.valueOf(100000))
            .orderStatus(OrderStatus.DELIVERED)
            .build());

        SellerOrder sellerOrder = sellerOrderRepository.save(SellerOrder.builder()
            .order(order)
            .store(store)
            .sellerOrderCode("SORD-" + suffix)
            .subtotal(BigDecimal.valueOf(100000))
            .totalAmount(BigDecimal.valueOf(100000))
            .status(SellerOrderStatus.DELIVERED)
            .build());

        returnRequest = returnRequestRepository.save(ReturnRequest.builder()
            .returnCode("RET-" + suffix)
            .sellerOrder(sellerOrder)
            .customer(customerOwner)
            .store(store)
            .reasonType(ReturnReasonType.DAMAGED_IN_TRANSIT)
            .reasonDetail("Damaged item")
            .refundAmount(BigDecimal.valueOf(100000))
            .status(ReturnRequestStatus.REQUESTED)
            .build());

        validEvidence = saveMedia(
            customerOwner,
            MediaVisibility.PRIVATE,
            MediaPurpose.RETURN_EVIDENCE,
            MediaStatus.ATTACHED
        );
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(validEvidence)
            .entityType(MediaEntityType.RETURN_REQUEST)
            .entityId(returnRequest.getId())
            .displayOrder(0)
            .build());
    }

    @Test
    void grantsSignedUrlToCustomerOwnerSellerOwnerAndAdminWithoutActiveDbTransaction() throws Exception {
        AtomicBoolean txActiveDuringPresign = new AtomicBoolean(true);
        when(storageProvider.generatePresignedGetUrl(
            eq(MediaVisibility.PRIVATE),
            eq(validEvidence.getStorageKey()),
            eq(Duration.ofSeconds(600))
        )).thenAnswer(inv -> {
            txActiveDuringPresign.set(TransactionSynchronizationManager.isActualTransactionActive());
            return "https://r2.example.com/private/signed?X-Amz-Expires=600";
        });

        LocalDateTime before = LocalDateTime.now();
        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", validEvidence.getId())
                .header("Authorization", customerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.signedUrl").value("https://r2.example.com/private/signed?X-Amz-Expires=600"))
            .andExpect(jsonPath("$.data.expiresAt").isNotEmpty())
            .andExpect(jsonPath("$.data.storageKey").doesNotExist());

        assertThat(txActiveDuringPresign.get()).isFalse();

        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", validEvidence.getId())
                .header("Authorization", sellerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.signedUrl").value("https://r2.example.com/private/signed?X-Amz-Expires=600"));

        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", validEvidence.getId())
                .header("Authorization", adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.signedUrl").value("https://r2.example.com/private/signed?X-Amz-Expires=600"));

        verify(storageProvider, times(3))
            .generatePresignedGetUrl(MediaVisibility.PRIVATE, validEvidence.getStorageKey(), Duration.ofSeconds(600));
        assertThat(before).isNotNull();
    }

    @Test
    void rejectsUnauthorizedActorsWithUnified404AndUnauthenticatedWith401WithoutCallingStorageProvider() throws Exception {
        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", validEvidence.getId()))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", 99999999L)
                .header("Authorization", otherCustomerToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_NOT_FOUND"))
            .andExpect(jsonPath("$.message").value("Media not found"));

        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", validEvidence.getId())
                .header("Authorization", otherCustomerToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_NOT_FOUND"))
            .andExpect(jsonPath("$.message").value("Media not found"));

        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", validEvidence.getId())
                .header("Authorization", otherSellerToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_NOT_FOUND"))
            .andExpect(jsonPath("$.message").value("Media not found"));

        verify(storageProvider, never()).generatePresignedGetUrl(any(), anyString(), any());
    }

    @Test
    void rejectsMissingMediaInvalidVisibilityPurposeStatusUnlinkedAndOwnerMismatch() throws Exception {
        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", 99999999L)
                .header("Authorization", adminToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_NOT_FOUND"));

        MediaFile publicMedia = saveMedia(customerOwner, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaStatus.ATTACHED);
        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", publicMedia.getId())
                .header("Authorization", adminToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_ACCESS_URL_NOT_SUPPORTED"));

        MediaFile wrongPurpose = saveMedia(customerOwner, MediaVisibility.PRIVATE, MediaPurpose.USER_AVATAR, MediaStatus.ATTACHED);
        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", wrongPurpose.getId())
                .header("Authorization", adminToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_ACCESS_URL_NOT_SUPPORTED"));

        MediaFile pendingAttach = saveMedia(customerOwner, MediaVisibility.PRIVATE, MediaPurpose.RETURN_EVIDENCE, MediaStatus.PENDING_ATTACH);
        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", pendingAttach.getId())
                .header("Authorization", adminToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_INVALID_STATUS"));

        MediaFile unlinked = saveMedia(customerOwner, MediaVisibility.PRIVATE, MediaPurpose.RETURN_EVIDENCE, MediaStatus.ATTACHED);
        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", unlinked.getId())
                .header("Authorization", adminToken))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_NOT_LINKED_TO_RETURN"));

        // Linked to returnRequest, but media owner does not match returnRequest customer
        MediaFile mismatchedOwner = saveMedia(otherCustomer, MediaVisibility.PRIVATE, MediaPurpose.RETURN_EVIDENCE, MediaStatus.ATTACHED);
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(mismatchedOwner)
            .entityType(MediaEntityType.RETURN_REQUEST)
            .entityId(returnRequest.getId())
            .displayOrder(1)
            .build());
        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", mismatchedOwner.getId())
                .header("Authorization", adminToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_NOT_FOUND"));

        verify(storageProvider, never()).generatePresignedGetUrl(any(), anyString(), any());
    }

    @Test
    void rejectsInvalidConfiguredTtlEvenWhenClientPassesValidTtl() throws Exception {
        int originalTtl = mediaR2Properties.getSignedUrlTtlSeconds();
        try {
            for (int badConfigTtl : new int[]{0, -5, 601}) {
                mediaR2Properties.setSignedUrlTtlSeconds(badConfigTtl);
                mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", validEvidence.getId())
                        .param("ttlSeconds", "120")
                        .header("Authorization", customerToken))
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.errorCode").value("MEDIA_INVALID_TTL_CONFIG"));
            }
            verify(storageProvider, never()).generatePresignedGetUrl(any(), anyString(), any());
        } finally {
            mediaR2Properties.setSignedUrlTtlSeconds(originalTtl);
        }
    }

    @Test
    void validatesTtlBoundsAndTranslatesStorageErrors() throws Exception {
        for (int badTtl : new int[]{0, -10, 601}) {
            mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", validEvidence.getId())
                    .param("ttlSeconds", String.valueOf(badTtl))
                    .header("Authorization", customerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("MEDIA_INVALID_TTL"));
        }
        verify(storageProvider, never()).generatePresignedGetUrl(any(), anyString(), any());

        when(storageProvider.generatePresignedGetUrl(
            eq(MediaVisibility.PRIVATE),
            eq(validEvidence.getStorageKey()),
            eq(Duration.ofSeconds(120))
        )).thenReturn("https://r2.example.com/private/signed?X-Amz-Expires=120");

        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", validEvidence.getId())
                .param("ttlSeconds", "120")
                .header("Authorization", customerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.signedUrl").value("https://r2.example.com/private/signed?X-Amz-Expires=120"));

        when(storageProvider.generatePresignedGetUrl(
            eq(MediaVisibility.PRIVATE),
            eq(validEvidence.getStorageKey()),
            eq(Duration.ofSeconds(600))
        )).thenThrow(new MediaStorageException(HttpStatus.BAD_GATEWAY, "MEDIA_STORAGE_PRESIGN_FAILED", "R2 presign failed"));

        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", validEvidence.getId())
                .header("Authorization", customerToken))
            .andExpect(status().isBadGateway())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_STORAGE_PRESIGN_FAILED"));
    }

    private Role ensureRole(String name) {
        return roleRepository.findByName(name)
            .orElseGet(() -> roleRepository.save(Role.builder().name(name).description(name).build()));
    }

    private User createUser(String email, Role role) {
        User user = userRepository.save(User.builder()
            .email(email)
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName("Test User")
            .status(UserStatus.ACTIVE)
            .build());
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private String bearer(User user, String roleName) {
        return "Bearer " + jwtService.generateToken(user.getId(), user.getEmail(), List.of(roleName));
    }

    private MediaFile saveMedia(User owner, MediaVisibility visibility, MediaPurpose purpose, MediaStatus status) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(visibility)
            .purpose(purpose)
            .mediaType(MediaType.IMAGE)
            .storageKey((visibility == MediaVisibility.PRIVATE ? "private/" : "public/") + UUID.randomUUID() + ".jpg")
            .originalFilename("evidence.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .snapshotProtected(false)
            .status(status)
            .expiresAt(status == MediaStatus.PENDING_ATTACH ? LocalDateTime.now().plusHours(24) : null)
            .build());
    }
}
