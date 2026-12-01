package com.smartshop.modules.returns;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ReturnEvidenceMediaIntegrationTest {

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

    private ReturnRequest returnWithEvidence;
    private ReturnRequest returnWithoutEvidence;
    private MediaFile firstImage;
    private MediaFile secondVideo;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Role customerRole = ensureRole("CUSTOMER");
        Role sellerRole = ensureRole("SELLER");
        Role adminRole = ensureRole("ADMIN");

        customerOwner = createUser("ev-cust-" + suffix + "@smartshop.local", customerRole);
        otherCustomer = createUser("ev-other-cust-" + suffix + "@smartshop.local", customerRole);
        sellerOwner = createUser("ev-sell-" + suffix + "@smartshop.local", sellerRole);
        otherSeller = createUser("ev-other-sell-" + suffix + "@smartshop.local", sellerRole);
        adminUser = createUser("ev-admin-" + suffix + "@smartshop.local", adminRole);

        customerToken = bearer(customerOwner, "CUSTOMER");
        otherCustomerToken = bearer(otherCustomer, "CUSTOMER");
        sellerToken = bearer(sellerOwner, "SELLER");
        otherSellerToken = bearer(otherSeller, "SELLER");
        adminToken = bearer(adminUser, "ADMIN");

        Store store = storeRepository.save(Store.builder()
            .user(sellerOwner)
            .storeName("Ev Store " + suffix)
            .slug("ev-store-" + suffix)
            .status(StoreStatus.ACTIVE)
            .build());

        storeRepository.save(Store.builder()
            .user(otherSeller)
            .storeName("Ev Other Store " + suffix)
            .slug("ev-other-store-" + suffix)
            .status(StoreStatus.ACTIVE)
            .build());

        returnWithEvidence = createReturnRequest(customerOwner, store, suffix + "-1");
        returnWithoutEvidence = createReturnRequest(customerOwner, store, suffix + "-2");

        // Valid evidence inserted out of displayOrder to verify sorting
        secondVideo = saveMedia(customerOwner, MediaVisibility.PRIVATE, MediaPurpose.RETURN_EVIDENCE, MediaType.VIDEO, MediaStatus.ATTACHED, "video.mp4");
        firstImage = saveMedia(customerOwner, MediaVisibility.PRIVATE, MediaPurpose.RETURN_EVIDENCE, MediaType.IMAGE, MediaStatus.ATTACHED, "img1.jpg");

        linkMedia(secondVideo, returnWithEvidence.getId(), 2);
        linkMedia(firstImage, returnWithEvidence.getId(), 0);

        // Noise records that MUST be filtered out
        MediaFile notAttached = saveMedia(customerOwner, MediaVisibility.PRIVATE, MediaPurpose.RETURN_EVIDENCE, MediaType.IMAGE, MediaStatus.PENDING_DELETE, "deleted.jpg");
        MediaFile wrongPurpose = saveMedia(customerOwner, MediaVisibility.PRIVATE, MediaPurpose.PRODUCT_IMAGE, MediaType.IMAGE, MediaStatus.ATTACHED, "wrong-purpose.jpg");
        MediaFile publicVisibility = saveMedia(customerOwner, MediaVisibility.PUBLIC, MediaPurpose.RETURN_EVIDENCE, MediaType.IMAGE, MediaStatus.ATTACHED, "public.jpg");
        MediaFile wrongOwner = saveMedia(otherCustomer, MediaVisibility.PRIVATE, MediaPurpose.RETURN_EVIDENCE, MediaType.IMAGE, MediaStatus.ATTACHED, "other-owner.jpg");

        linkMedia(notAttached, returnWithEvidence.getId(), 3);
        linkMedia(wrongPurpose, returnWithEvidence.getId(), 4);
        linkMedia(publicVisibility, returnWithEvidence.getId(), 5);
        linkMedia(wrongOwner, returnWithEvidence.getId(), 6);
    }

    @Test
    void returnsSortedFilteredEvidenceMetadataForCustomerSellerAndAdminWithoutCallingStorageProvider() throws Exception {
        for (String[] endpointAndToken : new String[][]{
            {"/api/v1/returns/{id}/evidence-media", customerToken},
            {"/api/v1/seller/returns/{id}/evidence-media", sellerToken},
            {"/api/v1/admin/returns/{id}/evidence-media", adminToken}
        }) {
            mockMvc.perform(get(endpointAndToken[0], returnWithEvidence.getId())
                    .header("Authorization", endpointAndToken[1]))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].mediaId").value(firstImage.getId()))
                .andExpect(jsonPath("$.data[0].mediaType").value("IMAGE"))
                .andExpect(jsonPath("$.data[0].originalFilename").value("img1.jpg"))
                .andExpect(jsonPath("$.data[0].displayOrder").value(0))
                .andExpect(jsonPath("$.data[0].storageKey").doesNotExist())
                .andExpect(jsonPath("$.data[0].signedUrl").doesNotExist())
                .andExpect(jsonPath("$.data[1].mediaId").value(secondVideo.getId()))
                .andExpect(jsonPath("$.data[1].mediaType").value("VIDEO"))
                .andExpect(jsonPath("$.data[1].originalFilename").value("video.mp4"))
                .andExpect(jsonPath("$.data[1].displayOrder").value(2));
        }

        verifyNoInteractions(storageProvider);
    }

    @Test
    void returnsEmptyListWhenReturnHasNoEvidenceMedia() throws Exception {
        mockMvc.perform(get("/api/v1/returns/{id}/evidence-media", returnWithoutEvidence.getId())
                .header("Authorization", customerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data").isArray())
            .andExpect(jsonPath("$.data.length()").value(0));

        verifyNoInteractions(storageProvider);
    }

    @Test
    void returnsUnified404ForUnauthorizedCustomerOrSellerAndMissingReturnRequest() throws Exception {
        mockMvc.perform(get("/api/v1/returns/{id}/evidence-media", returnWithEvidence.getId())
                .header("Authorization", otherCustomerToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("RETURN_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/returns/{id}/evidence-media", 99999999L)
                .header("Authorization", otherCustomerToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("RETURN_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/seller/returns/{id}/evidence-media", returnWithEvidence.getId())
                .header("Authorization", otherSellerToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("RETURN_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/admin/returns/{id}/evidence-media", 99999999L)
                .header("Authorization", adminToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("RETURN_NOT_FOUND"));

        verifyNoInteractions(storageProvider);
    }

    @Test
    void integratesWithExistingSignedUrlAccessEndpointAndPreservesAuthorization() throws Exception {
        when(storageProvider.generatePresignedGetUrl(
            eq(MediaVisibility.PRIVATE),
            eq(firstImage.getStorageKey()),
            eq(Duration.ofSeconds(600))
        )).thenReturn("https://r2.example.com/private/signed?X-Amz-Expires=600");

        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", firstImage.getId())
                .header("Authorization", customerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.signedUrl").value("https://r2.example.com/private/signed?X-Amz-Expires=600"));

        mockMvc.perform(get("/api/v1/media/{mediaId}/access-url", firstImage.getId())
                .header("Authorization", otherCustomerToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("MEDIA_NOT_FOUND"));

        verify(storageProvider).generatePresignedGetUrl(
            MediaVisibility.PRIVATE,
            firstImage.getStorageKey(),
            Duration.ofSeconds(600)
        );
    }

    private ReturnRequest createReturnRequest(User buyer, Store store, String suffix) {
        Order order = orderRepository.save(Order.builder()
            .user(buyer)
            .orderCode("ORD-" + suffix)
            .recipientName("Buyer")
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

        return returnRequestRepository.save(ReturnRequest.builder()
            .returnCode("RET-" + suffix)
            .sellerOrder(sellerOrder)
            .customer(buyer)
            .store(store)
            .reasonType(ReturnReasonType.DEFECTIVE)
            .reasonDetail("Defective item")
            .refundAmount(BigDecimal.valueOf(100000))
            .status(ReturnRequestStatus.REQUESTED)
            .build());
    }

    private MediaFile saveMedia(
        User owner,
        MediaVisibility visibility,
        MediaPurpose purpose,
        MediaType mediaType,
        MediaStatus status,
        String filename
    ) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(visibility)
            .purpose(purpose)
            .mediaType(mediaType)
            .storageKey((visibility == MediaVisibility.PRIVATE ? "private/" : "public/") + UUID.randomUUID() + "-" + filename)
            .originalFilename(filename)
            .mimeType(mediaType == MediaType.VIDEO ? "video/mp4" : "image/jpeg")
            .sizeBytes(2048L)
            .snapshotProtected(false)
            .status(status)
            .build());
    }

    private void linkMedia(MediaFile media, Long returnRequestId, int displayOrder) {
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(media)
            .entityType(MediaEntityType.RETURN_REQUEST)
            .entityId(returnRequestId)
            .displayOrder(displayOrder)
            .build());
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
}
