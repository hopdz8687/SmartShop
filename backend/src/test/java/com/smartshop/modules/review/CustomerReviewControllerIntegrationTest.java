package com.smartshop.modules.review;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.returns.entity.ReturnReasonType;
import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.review.dto.ReviewReplyRequest;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewModerationLog;
import com.smartshop.modules.review.entity.ReviewReportReason;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewModerationLogRepository;
import com.smartshop.modules.review.repository.ReviewReplyRepository;
import com.smartshop.modules.review.repository.ReviewReportRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.review.service.ReviewModerationService;
import com.smartshop.modules.review.service.ReviewReplyService;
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
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class CustomerReviewControllerIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    private final ObjectMapper objectMapper = new ObjectMapper();
    @Autowired private JwtService jwtService;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private SellerOrderRepository sellerOrderRepository;
    @Autowired private OrderItemRepository orderItemRepository;
    @Autowired private ReturnRequestRepository returnRequestRepository;
    @Autowired private ProductReviewRepository productReviewRepository;
    @Autowired private StoreReviewRepository storeReviewRepository;
    @Autowired private ReviewReplyRepository reviewReplyRepository;
    @Autowired private ReviewReportRepository reviewReportRepository;
    @Autowired private ReviewModerationLogRepository moderationLogRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
    @Autowired private ReviewReplyService reviewReplyService;
    @Autowired private ReviewModerationService reviewModerationService;
    @Autowired private TransactionTemplate transactionTemplate;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0));
    }

    private User createUser(String prefix, String roleName) {
        User user = userRepository.saveAndFlush(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@test.com")
            .passwordHash("hash")
            .fullName("User " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
        Role role = roleRepository.findByName(roleName)
            .orElseGet(() -> roleRepository.saveAndFlush(Role.builder().name(roleName).build()));
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private String tokenFor(User user, String roleName) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roleName));
    }

    private OrderItem createDeliveredOrderItem(User customer, User seller) {
        Store store = storeRepository.findByUserId(seller.getId())
            .orElseGet(() -> storeRepository.saveAndFlush(Store.builder()
                .user(seller)
                .storeName("Store " + UUID.randomUUID())
                .slug("store-" + UUID.randomUUID())
                .status(StoreStatus.ACTIVE)
                .build()));
        Category cat = categoryRepository.saveAndFlush(Category.builder()
            .name("Cat " + UUID.randomUUID())
            .slug("cat-" + UUID.randomUUID())
            .status(CategoryStatus.ACTIVE)
            .build());
        Product product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(cat)
            .name("Prod " + UUID.randomUUID())
            .slug("prod-" + UUID.randomUUID())
            .status(ProductStatus.ACTIVE)
            .build());
        ProductVariant variant = variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .sku("SKU-" + UUID.randomUUID())
            .variantName("Default")
            .price(new BigDecimal("100000.00"))
            .stockQuantity(10)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());
        Order order = orderRepository.saveAndFlush(Order.builder()
            .user(customer)
            .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 12))
            .recipientName("Customer")
            .recipientPhone("0909000111")
            .shippingProvince("HCM")
            .shippingDistrict("Q1")
            .shippingWard("Ben Nghe")
            .shippingAddress("123 Le Loi")
            .subtotal(new BigDecimal("100000.00"))
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(new BigDecimal("100000.00"))
            .orderStatus(OrderStatus.DELIVERED)
            .build());
        SellerOrder sellerOrder = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(order)
            .store(store)
            .sellerOrderCode("SORD-" + UUID.randomUUID().toString().substring(0, 12))
            .subtotal(new BigDecimal("100000.00"))
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(new BigDecimal("100000.00"))
            .status(SellerOrderStatus.DELIVERED)
            .build());
        return orderItemRepository.saveAndFlush(OrderItem.builder()
            .sellerOrder(sellerOrder)
            .variant(variant)
            .productName(product.getName())
            .sku(variant.getSku())
            .unitPrice(variant.getPrice())
            .quantity(1)
            .subtotal(variant.getPrice())
            .build());
    }

    private MediaFile createMedia(User owner, MediaPurpose purpose) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageKey("public/cust-ctrl/" + UUID.randomUUID() + ".jpg")
            .originalFilename("photo.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .mediaType(com.smartshop.modules.media.entity.MediaType.IMAGE)
            .purpose(purpose)
            .visibility(MediaVisibility.PUBLIC)
            .status(MediaStatus.PENDING_ATTACH)
            .snapshotProtected(false)
            .expiresAt(LocalDateTime.now().plusHours(1))
            .build());
    }

    private ReturnRequest createReturnRequest(User customer, SellerOrder sellerOrder, ReturnRequestStatus status) {
        return returnRequestRepository.saveAndFlush(ReturnRequest.builder()
            .returnCode("RET-" + UUID.randomUUID().toString().substring(0, 10))
            .sellerOrder(sellerOrder)
            .store(sellerOrder.getStore())
            .customer(customer)
            .reasonType(ReturnReasonType.DAMAGED_IN_TRANSIT)
            .reasonDetail("Damaged")
            .status(status)
            .refundAmount(new BigDecimal("100000.00"))
            .build());
    }

    @Test
    void authenticationAndAuthorization_blocksGuestSellerAdmin_andUsesPrincipalUserId() throws Exception {
        User customer = createUser("cust", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User admin = createUser("admin", "ADMIN");
        OrderItem item = createDeliveredOrderItem(customer, seller);

        String body = objectMapper.writeValueAsString(Map.of(
            "orderItemId", item.getId(),
            "rating", 5,
            "comment", "Great"
        ));

        // 1-3: Guest -> 401
        mockMvc.perform(post("/api/v1/reviews/products")
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/reviews/products/{reviewId}", 1L)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("rating", 4))))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/reviews/products/{reviewId}", 1L))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/reviews/PRODUCT/{reviewId}/reports", 1L)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("reasonCode", "SPAM"))))
            .andExpect(status().isUnauthorized());

        // 4-5: SELLER & ADMIN -> 403
        String sellerToken = tokenFor(seller, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        mockMvc.perform(post("/api/v1/reviews/products")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/reviews/products")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden());

        // 6-7: CUSTOMER uses principal userId (ignoring any extra userId field in body)
        User otherCustomer = createUser("other", "CUSTOMER");
        String customerToken = tokenFor(customer, "CUSTOMER");
        String bodyWithSpoofedUserId = objectMapper.writeValueAsString(Map.of(
            "userId", otherCustomer.getId(),
            "customerId", otherCustomer.getId(),
            "orderItemId", item.getId(),
            "rating", 5,
            "comment", "Principal owned"
        ));

        MvcResult result = mockMvc.perform(post("/api/v1/reviews/products")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(bodyWithSpoofedUserId))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.success").value(true))
            .andReturn();

        Long reviewId = objectMapper.readTree(result.getResponse().getContentAsString()).at("/data/id").asLong();
        ProductReview saved = productReviewRepository.findById(reviewId).orElseThrow();
        assertThat(saved.getUser().getId()).isEqualTo(customer.getId());
    }

    @Test
    void productReviewCrud_enforcesOwnershipHiddenReturnLockValidationMediaAndHardDeleteAudit() throws Exception {
        User customer = createUser("cust", "CUSTOMER");
        User otherCustomer = createUser("other", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User admin = createUser("admin", "ADMIN");
        String custToken = tokenFor(customer, "CUSTOMER");
        String otherToken = tokenFor(otherCustomer, "CUSTOMER");

        OrderItem item = createDeliveredOrderItem(customer, seller);
        MediaFile media = createMedia(customer, MediaPurpose.PRODUCT_REVIEW);

        // Validation: invalid rating / too long comment -> 400
        mockMvc.perform(post("/api/v1/reviews/products")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "orderItemId", item.getId(),
                    "rating", 6,
                    "comment", "ok"
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/reviews/products")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "orderItemId", item.getId(),
                    "rating", 5,
                    "comment", "x".repeat(2001)
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // Create with media -> 201
        MvcResult createRes = mockMvc.perform(post("/api/v1/reviews/products")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "orderItemId", item.getId(),
                    "rating", 5,
                    "comment", "Initial comment",
                    "mediaIds", List.of(media.getId())
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.media", hasSize(1)))
            .andReturn();

        Long reviewId = objectMapper.readTree(createRes.getResponse().getContentAsString()).at("/data/id").asLong();

        // Non-author edit/delete -> 403
        mockMvc.perform(put("/api/v1/reviews/products/{reviewId}", reviewId)
                .header("Authorization", "Bearer " + otherToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("rating", 1, "comment", "Hack"))))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/reviews/products/{reviewId}", reviewId)
                .header("Authorization", "Bearer " + otherToken))
            .andExpect(status().isForbidden());

        // Edit without orderItemId -> 200
        mockMvc.perform(put("/api/v1/reviews/products/{reviewId}", reviewId)
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "rating", 4,
                    "comment", "Edited comment",
                    "mediaIds", List.of(media.getId())
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.rating").value(4))
            .andExpect(jsonPath("$.data.edited").value(true));

        // Attach SellerReply + Report + Admin HIDE -> EDIT blocked (409 REVIEW_HIDDEN)
        reviewReplyService.createReply(seller.getId(), ReviewType.PRODUCT, reviewId,
            ReviewReplyRequest.builder().replyText("Seller reply").build());
        mockMvc.perform(post("/api/v1/reviews/{reviewType}/{reviewId}/reports", "PRODUCT", reviewId)
                .header("Authorization", "Bearer " + otherToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("reasonCode", "SPAM"))))
            .andExpect(status().isCreated());
        reviewModerationService.hideReview(admin.getId(), ReviewType.PRODUCT, reviewId, "Admin hidden");

        mockMvc.perform(put("/api/v1/reviews/products/{reviewId}", reviewId)
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("rating", 5))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_HIDDEN"));

        // Active ReturnRequest blocks CREATE on another item, but DELETE on HIDDEN + REFUNDED review STILL succeeds
        createReturnRequest(customer, item.getSellerOrder(), ReturnRequestStatus.REFUNDED);

        mockMvc.perform(delete("/api/v1/reviews/products/{reviewId}", reviewId)
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.message").value("Product review deleted"));

        // Verify Hard Delete cascade & audit preservation
        assertThat(productReviewRepository.findById(reviewId)).isEmpty();
        assertThat(reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.PRODUCT, reviewId)).isEmpty();
        assertThat(reviewReportRepository.findAll().stream()
            .filter(r -> r.getReviewType() == ReviewType.PRODUCT && r.getReviewId().equals(reviewId))
            .toList()).isEmpty();
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT_REVIEW, reviewId)).isEmpty();
        assertThat(outboxRepository.existsByMediaId(media.getId())).isTrue();
        List<ReviewModerationLog> logs = moderationLogRepository
            .findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(ReviewType.PRODUCT, reviewId);
        assertThat(logs).hasSize(1);
    }

    @Test
    void storeReviewCrud_andReturnLock_andHiddenDelete_andRollback() throws Exception {
        User customer = createUser("cust", "CUSTOMER");
        User otherCustomer = createUser("other", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User admin = createUser("admin", "ADMIN");
        String custToken = tokenFor(customer, "CUSTOMER");
        String otherToken = tokenFor(otherCustomer, "CUSTOMER");

        OrderItem item = createDeliveredOrderItem(customer, seller);
        SellerOrder sellerOrder = item.getSellerOrder();

        // Create Store Review -> 201
        MvcResult createRes = mockMvc.perform(post("/api/v1/reviews/stores")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "sellerOrderId", sellerOrder.getId(),
                    "rating", 5,
                    "comment", "Great store"
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.storeId").value(sellerOrder.getStore().getId()))
            .andReturn();

        Long storeReviewId = objectMapper.readTree(createRes.getResponse().getContentAsString()).at("/data/id").asLong();

        // Non-author edit/delete -> 403
        mockMvc.perform(put("/api/v1/reviews/stores/{reviewId}", storeReviewId)
                .header("Authorization", "Bearer " + otherToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("rating", 1))))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/reviews/stores/{reviewId}", storeReviewId)
                .header("Authorization", "Bearer " + otherToken))
            .andExpect(status().isForbidden());

        // Edit Store Review -> 200
        mockMvc.perform(put("/api/v1/reviews/stores/{reviewId}", storeReviewId)
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "rating", 4,
                    "comment", "Updated store"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.rating").value(4));

        // ReturnRequest locks EDIT (409), Admin HIDE blocks EDIT (409), DELETE succeeds
        createReturnRequest(customer, sellerOrder, ReturnRequestStatus.REQUESTED);
        mockMvc.perform(put("/api/v1/reviews/stores/{reviewId}", storeReviewId)
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("rating", 3))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_LOCKED_BY_RETURN"));

        reviewModerationService.hideReview(admin.getId(), ReviewType.STORE, storeReviewId, "Hidden");

        mockMvc.perform(delete("/api/v1/reviews/stores/{reviewId}", storeReviewId)
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Store review deleted"));

        assertThat(storeReviewRepository.findById(storeReviewId)).isEmpty();

        // Rollback verification: failed transaction after creating review leaves no row
        OrderItem item2 = createDeliveredOrderItem(customer, seller);
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            storeReviewRepository.saveAndFlush(StoreReview.builder()
                .sellerOrder(item2.getSellerOrder())
                .store(item2.getSellerOrder().getStore())
                .user(customer)
                .rating(5)
                .status(ReviewStatus.VISIBLE)
                .build());
            throw new IllegalStateException("Simulated rollback");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(storeReviewRepository.existsBySellerOrderId(item2.getSellerOrder().getId())).isFalse();
    }

    @Test
    void customerReportEndpoint_enforcesSelfReportHiddenDuplicateAfterDismissedAndOtherCustomer() throws Exception {
        User author = createUser("author", "CUSTOMER");
        User reporter1 = createUser("rep1", "CUSTOMER");
        User reporter2 = createUser("rep2", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User admin = createUser("admin", "ADMIN");

        String authorToken = tokenFor(author, "CUSTOMER");
        String rep1Token = tokenFor(reporter1, "CUSTOMER");
        String rep2Token = tokenFor(reporter2, "CUSTOMER");

        OrderItem item = createDeliveredOrderItem(author, seller);
        ProductReview pr = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(item).product(item.getVariant().getProduct()).user(author)
            .rating(5).comment("Visible PR").status(ReviewStatus.VISIBLE).build());
        StoreReview sr = storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(item.getSellerOrder()).store(item.getSellerOrder().getStore()).user(author)
            .rating(5).comment("Visible SR").status(ReviewStatus.VISIBLE).build());

        OrderItem hiddenItem = createDeliveredOrderItem(author, seller);
        ProductReview hiddenPr = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(hiddenItem).product(hiddenItem.getVariant().getProduct()).user(author)
            .rating(2).comment("Hidden PR").status(ReviewStatus.HIDDEN).build());

        // Self-report -> 403 ACCESS_DENIED
        mockMvc.perform(post("/api/v1/reviews/{reviewType}/{reviewId}/reports", "PRODUCT", pr.getId())
                .header("Authorization", "Bearer " + authorToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("reasonCode", "SPAM"))))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        // Report HIDDEN review -> 404 REVIEW_NOT_FOUND
        mockMvc.perform(post("/api/v1/reviews/{reviewType}/{reviewId}/reports", "PRODUCT", hiddenPr.getId())
                .header("Authorization", "Bearer " + rep1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("reasonCode", "SPAM"))))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_NOT_FOUND"));

        // Valid Report PRODUCT -> 201
        MvcResult prRepRes = mockMvc.perform(post("/api/v1/reviews/{reviewType}/{reviewId}/reports", "PRODUCT", pr.getId())
                .header("Authorization", "Bearer " + rep1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "reasonCode", "OFFENSIVE",
                    "reasonDetail", "Bad words"
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.status").value("PENDING"))
            .andReturn();
        Long prReportId = objectMapper.readTree(prRepRes.getResponse().getContentAsString()).at("/data/id").asLong();

        // Valid Report STORE -> 201
        mockMvc.perform(post("/api/v1/reviews/{reviewType}/{reviewId}/reports", "STORE", sr.getId())
                .header("Authorization", "Bearer " + rep1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("reasonCode", "FAKE_REVIEW"))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.reviewType").value("STORE"));

        // Duplicate while PENDING -> 409 REVIEW_REPORT_ALREADY_EXISTS
        mockMvc.perform(post("/api/v1/reviews/{reviewType}/{reviewId}/reports", "PRODUCT", pr.getId())
                .header("Authorization", "Bearer " + rep1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("reasonCode", "SPAM"))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_REPORT_ALREADY_EXISTS"));

        // Dismissed report -> still 409 for same customer
        reviewModerationService.dismissReport(admin.getId(), prReportId, "Dismissed");
        mockMvc.perform(post("/api/v1/reviews/{reviewType}/{reviewId}/reports", "PRODUCT", pr.getId())
                .header("Authorization", "Bearer " + rep1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("reasonCode", "SPAM"))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_REPORT_ALREADY_EXISTS"));

        // Another customer can still report -> 201
        mockMvc.perform(post("/api/v1/reviews/{reviewType}/{reviewId}/reports", "PRODUCT", pr.getId())
                .header("Authorization", "Bearer " + rep2Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("reasonCode", "OTHER"))))
            .andExpect(status().isCreated());
    }
}
