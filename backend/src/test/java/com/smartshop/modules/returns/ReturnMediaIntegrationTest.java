package com.smartshop.modules.returns;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.returns.dto.CreateReturnRequest;
import com.smartshop.modules.returns.entity.ReturnReasonType;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.shipment.entity.Shipment;
import com.smartshop.modules.shipment.entity.ShipmentStatus;
import com.smartshop.modules.shipment.repository.ShipmentRepository;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ReturnMediaIntegrationTest {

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
    private ShipmentRepository shipmentRepository;

    @Autowired
    private ReturnRequestRepository returnRequestRepository;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @MockitoSpyBean
    private MediaLinkService mediaLinkService;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private StorageProvider storageProvider;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private User customer;
    private User otherCustomer;
    private Store store;
    private String customerToken;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Role customerRole = ensureRole("CUSTOMER");
        Role sellerRole = ensureRole("SELLER");

        customer = createUser("ret-cust-" + suffix + "@smartshop.local", customerRole);
        otherCustomer = createUser("ret-other-" + suffix + "@smartshop.local", customerRole);
        User seller = createUser("ret-sell-" + suffix + "@smartshop.local", sellerRole);

        customerToken = "Bearer " + jwtService.generateToken(customer.getId(), customer.getEmail(), List.of("CUSTOMER"));

        store = storeRepository.save(Store.builder()
            .user(seller)
            .storeName("Return Store " + suffix)
            .slug("ret-store-" + suffix)
            .status(StoreStatus.ACTIVE)
            .build());
    }

    @Test
    void createsReturnWithoutMediaAndPreservesLegacyEvidenceUrls() throws Exception {
        SellerOrder sellerOrder = createDeliveredSellerOrder(customer);

        CreateReturnRequest request = CreateReturnRequest.builder()
            .reasonType(ReturnReasonType.DEFECTIVE)
            .reasonDetail("Broken button")
            .evidenceUrls("https://legacy.example.com/a.jpg")
            .build();

        mockMvc.perform(post("/api/v1/seller-orders/{sellerOrderId}/returns", sellerOrder.getId())
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.evidenceUrls").value("https://legacy.example.com/a.jpg"));

        verifyNoInteractions(storageProvider);
    }

    @Test
    void createsReturnWithValidMediaIdsAndLinksThemAtomically() throws Exception {
        SellerOrder sellerOrder = createDeliveredSellerOrder(customer);
        MediaFile img = createMedia(customer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.IMAGE, MediaStatus.PENDING_ATTACH);
        MediaFile vid = createMedia(customer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.VIDEO, MediaStatus.PENDING_ATTACH);

        CreateReturnRequest request = CreateReturnRequest.builder()
            .reasonType(ReturnReasonType.DAMAGED_IN_TRANSIT)
            .reasonDetail("Box crushed")
            .evidenceUrls("https://legacy.example.com/old.jpg")
            .mediaIds(List.of(img.getId(), vid.getId()))
            .build();

        String body = mockMvc.perform(post("/api/v1/seller-orders/{sellerOrderId}/returns", sellerOrder.getId())
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.evidenceUrls").value("https://legacy.example.com/old.jpg"))
            .andReturn()
            .getResponse()
            .getContentAsString();

        Long returnId = objectMapper.readTree(body).path("data").path("id").asLong();
        List<MediaLink> links = mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.RETURN_REQUEST,
            returnId
        );
        assertThat(links).extracting(l -> l.getMedia().getId()).containsExactly(img.getId(), vid.getId());
        assertThat(mediaFileRepository.findById(img.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(mediaFileRepository.findById(vid.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        verifyNoInteractions(storageProvider);
    }

    @Test
    void rollsBackReturnRequestWhenMediaAttachFailsForOwnerPurposeStateReuseDuplicateOrLimit() throws Exception {
        // 1. Owned by another customer
        SellerOrder so1 = createDeliveredSellerOrder(customer);
        MediaFile otherOwned = createMedia(otherCustomer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.IMAGE, MediaStatus.PENDING_ATTACH);
        performAndExpectFailureAndRollback(so1, List.of(otherOwned.getId()), 403, "ACCESS_DENIED");

        // 2. Wrong purpose
        SellerOrder so2 = createDeliveredSellerOrder(customer);
        MediaFile wrongPurpose = createMedia(customer, MediaPurpose.PRODUCT_IMAGE, com.smartshop.modules.media.entity.MediaType.IMAGE, MediaStatus.PENDING_ATTACH);
        performAndExpectFailureAndRollback(so2, List.of(wrongPurpose.getId()), 400, "MEDIA_PURPOSE_ENTITY_MISMATCH");

        // 3. Not PENDING_ATTACH (UPLOADING)
        SellerOrder so3 = createDeliveredSellerOrder(customer);
        MediaFile uploading = createMedia(customer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.IMAGE, MediaStatus.UPLOADING);
        performAndExpectFailureAndRollback(so3, List.of(uploading.getId()), 400, "MEDIA_INVALID_STATUS");

        // 4. Already used (ATTACHED)
        SellerOrder so4 = createDeliveredSellerOrder(customer);
        MediaFile attached = createMedia(customer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.IMAGE, MediaStatus.ATTACHED);
        performAndExpectFailureAndRollback(so4, List.of(attached.getId()), 400, "MEDIA_INVALID_STATUS");

        // 5. Duplicate media IDs
        SellerOrder so5 = createDeliveredSellerOrder(customer);
        MediaFile validImg = createMedia(customer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.IMAGE, MediaStatus.PENDING_ATTACH);
        performAndExpectFailureAndRollback(so5, List.of(validImg.getId(), validImg.getId()), 400, "MEDIA_DUPLICATE_ID");

        // 6. Exceeds 5 images + 1 video (6 images)
        SellerOrder so6 = createDeliveredSellerOrder(customer);
        List<Long> sixImages = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            sixImages.add(createMedia(customer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.IMAGE, MediaStatus.PENDING_ATTACH).getId());
        }
        performAndExpectFailureAndRollback(so6, sixImages, 400, "MEDIA_ATTACHMENT_LIMIT_EXCEEDED");

        // 7. Exceeds 1 video (2 videos)
        SellerOrder so7 = createDeliveredSellerOrder(customer);
        MediaFile vid1 = createMedia(customer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.VIDEO, MediaStatus.PENDING_ATTACH);
        MediaFile vid2 = createMedia(customer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.VIDEO, MediaStatus.PENDING_ATTACH);
        performAndExpectFailureAndRollback(so7, List.of(vid1.getId(), vid2.getId()), 400, "MEDIA_ATTACHMENT_LIMIT_EXCEEDED");

        verifyNoInteractions(storageProvider);
    }

    @Test
    void validatesMediaIdsInputBoundsAtDtoBoundary() throws Exception {
        // 1. Empty list works without calling MediaLinkService
        SellerOrder emptyListOrder = createDeliveredSellerOrder(customer);
        CreateReturnRequest emptyReq = CreateReturnRequest.builder()
            .reasonType(ReturnReasonType.DEFECTIVE)
            .reasonDetail("Empty list test")
            .mediaIds(List.of())
            .build();
        mockMvc.perform(post("/api/v1/seller-orders/{sellerOrderId}/returns", emptyListOrder.getId())
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(emptyReq)))
            .andExpect(status().isCreated());
        verify(mediaLinkService, never()).attachMedia(any(), any(), any(), any());

        // 2. Exactly 6 IDs (5 images + 1 video) passes DTO and attaches via MediaLinkService
        SellerOrder sixOrder = createDeliveredSellerOrder(customer);
        List<Long> sixIds = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            sixIds.add(createMedia(customer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.IMAGE, MediaStatus.PENDING_ATTACH).getId());
        }
        sixIds.add(createMedia(customer, MediaPurpose.RETURN_EVIDENCE, com.smartshop.modules.media.entity.MediaType.VIDEO, MediaStatus.PENDING_ATTACH).getId());
        CreateReturnRequest sixReq = CreateReturnRequest.builder()
            .reasonType(ReturnReasonType.DAMAGED_IN_TRANSIT)
            .reasonDetail("Six media items")
            .mediaIds(sixIds)
            .build();
        mockMvc.perform(post("/api/v1/seller-orders/{sellerOrderId}/returns", sixOrder.getId())
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(sixReq)))
            .andExpect(status().isCreated());
        verify(mediaLinkService).attachMedia(any(), any(), any(), any());

        // 3. More than 6 IDs (7 IDs) fails DTO validation (400) without calling MediaLinkService
        org.mockito.Mockito.clearInvocations(mediaLinkService);
        SellerOrder sevenOrder = createDeliveredSellerOrder(customer);
        CreateReturnRequest sevenReq = CreateReturnRequest.builder()
            .reasonType(ReturnReasonType.WRONG_ITEM)
            .reasonDetail("Too many media IDs")
            .mediaIds(List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L))
            .build();
        mockMvc.perform(post("/api/v1/seller-orders/{sellerOrderId}/returns", sevenOrder.getId())
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(sevenReq)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
        verify(mediaLinkService, never()).attachMedia(any(), any(), any(), any());
        assertThat(returnRequestRepository.existsBySellerOrderIdAndStatusIn(
            sevenOrder.getId(),
            java.util.EnumSet.allOf(com.smartshop.modules.returns.entity.ReturnRequestStatus.class)
        )).isFalse();
    }

    private void performAndExpectFailureAndRollback(
        SellerOrder sellerOrder,
        List<Long> mediaIds,
        int expectedStatus,
        String expectedErrorCode
    ) throws Exception {
        CreateReturnRequest request = CreateReturnRequest.builder()
            .reasonType(ReturnReasonType.WRONG_ITEM)
            .reasonDetail("Wrong item sent")
            .mediaIds(mediaIds)
            .build();

        mockMvc.perform(post("/api/v1/seller-orders/{sellerOrderId}/returns", sellerOrder.getId())
                .header("Authorization", customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().is(expectedStatus))
            .andExpect(jsonPath("$.errorCode").value(expectedErrorCode));

        assertThat(returnRequestRepository.existsBySellerOrderIdAndStatusIn(
            sellerOrder.getId(),
            java.util.EnumSet.allOf(com.smartshop.modules.returns.entity.ReturnRequestStatus.class)
        )).isFalse();
    }

    private SellerOrder createDeliveredSellerOrder(User buyer) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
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

        shipmentRepository.save(Shipment.builder()
            .sellerOrder(sellerOrder)
            .shipmentStatus(ShipmentStatus.DELIVERED)
            .deliveredAt(LocalDateTime.now().minusDays(1))
            .build());

        return sellerOrder;
    }

    private MediaFile createMedia(
        User owner,
        MediaPurpose purpose,
        com.smartshop.modules.media.entity.MediaType mediaType,
        MediaStatus status
    ) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(purpose == MediaPurpose.RETURN_EVIDENCE ? MediaVisibility.PRIVATE : MediaVisibility.PUBLIC)
            .purpose(purpose)
            .mediaType(mediaType)
            .storageKey("private/ret-" + UUID.randomUUID() + (mediaType == com.smartshop.modules.media.entity.MediaType.VIDEO ? ".mp4" : ".jpg"))
            .originalFilename(mediaType == com.smartshop.modules.media.entity.MediaType.VIDEO ? "v.mp4" : "i.jpg")
            .mimeType(mediaType == com.smartshop.modules.media.entity.MediaType.VIDEO ? "video/mp4" : "image/jpeg")
            .sizeBytes(1024L)
            .snapshotProtected(false)
            .status(status)
            .expiresAt(status == MediaStatus.PENDING_ATTACH ? LocalDateTime.now().plusHours(24) : null)
            .uploadToken(status == MediaStatus.UPLOADING ? "tok-" + UUID.randomUUID() : null)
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
}
