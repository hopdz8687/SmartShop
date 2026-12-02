package com.smartshop.modules.review;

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
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewReply;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewReplyRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.review.service.ProductReviewService;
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
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SellerReviewReplyControllerIntegrationTest {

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
    @Autowired private ProductReviewRepository productReviewRepository;
    @Autowired private StoreReviewRepository storeReviewRepository;
    @Autowired private ReviewReplyRepository reviewReplyRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaLinkService mediaLinkService;
    @Autowired private ProductReviewService productReviewService;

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
            .email(prefix + "-secret-" + UUID.randomUUID() + "@test.com")
            .passwordHash("super-secret-hash")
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

    private ProductReview createProductReview(User customer, OrderItem item, ReviewStatus status) {
        return productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(item)
            .product(item.getVariant().getProduct())
            .user(customer)
            .rating(5)
            .comment("Customer product comment")
            .status(status)
            .build());
    }

    private StoreReview createStoreReview(User customer, SellerOrder sellerOrder, ReviewStatus status) {
        return storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(sellerOrder)
            .store(sellerOrder.getStore())
            .user(customer)
            .rating(4)
            .comment("Customer store comment")
            .status(status)
            .build());
    }

    private MediaFile createMedia(User owner) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageKey("public/reply-ctrl/" + UUID.randomUUID() + ".jpg")
            .originalFilename("photo.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .mediaType(com.smartshop.modules.media.entity.MediaType.IMAGE)
            .purpose(MediaPurpose.PRODUCT_REVIEW)
            .visibility(MediaVisibility.PUBLIC)
            .status(MediaStatus.PENDING_ATTACH)
            .snapshotProtected(false)
            .expiresAt(LocalDateTime.now().plusHours(1))
            .build());
    }

    @Test
    void authAndAuthz_blocksGuestCustomerAdmin_andIgnoresSpoofedIdsInBody() throws Exception {
        User customer = createUser("cust", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User otherSeller = createUser("other-seller", "SELLER");
        User admin = createUser("admin", "ADMIN");

        OrderItem item = createDeliveredOrderItem(customer, seller);
        ProductReview review = createProductReview(customer, item, ReviewStatus.VISIBLE);
        String body = objectMapper.writeValueAsString(Map.of("replyText", "Thanks!"));

        // 1-2: Guest -> 401
        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", review.getId())
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", review.getId()))
            .andExpect(status().isUnauthorized());

        // 3-5: CUSTOMER & ADMIN -> 403
        String custToken = tokenFor(customer, "CUSTOMER");
        String adminToken = tokenFor(admin, "ADMIN");

        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", review.getId())
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", review.getId())
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", review.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isForbidden());

        // 6-8: Valid SELLER succeeds and ignores spoofed sellerUserId / storeId / userId
        String sellerToken = tokenFor(seller, "SELLER");
        String spoofedBody = objectMapper.writeValueAsString(Map.of(
            "sellerUserId", otherSeller.getId(),
            "userId", otherSeller.getId(),
            "storeId", 999999L,
            "replyText", "  Official reply  "
        ));

        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", review.getId())
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON).content(spoofedBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.replyText").value("Official reply"))
            .andExpect(content().string(not(containsString(seller.getEmail()))))
            .andExpect(content().string(not(containsString("super-secret-hash"))));

        ReviewReply saved = reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.PRODUCT, review.getId()).orElseThrow();
        assertThat(saved.getSellerUser().getId()).isEqualTo(seller.getId());

        mockMvc.perform(delete("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", review.getId())
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.message").value("Seller reply deleted"));
    }

    @Test
    void productAndStoreReplyUpsert_andValidation_andHiddenStatus_andOwnership() throws Exception {
        User customer = createUser("cust", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User otherSeller = createUser("other", "SELLER");
        String sellerToken = tokenFor(seller, "SELLER");
        String otherToken = tokenFor(otherSeller, "SELLER");

        OrderItem item = createDeliveredOrderItem(customer, seller);
        ProductReview prodReview = createProductReview(customer, item, ReviewStatus.VISIBLE);
        MediaFile media = createMedia(customer);
        mediaLinkService.attachMedia(customer.getId(), MediaEntityType.PRODUCT_REVIEW, prodReview.getId(),
            List.of(new MediaAttachItem(media.getId(), 0)));
        StoreReview storeReview = createStoreReview(customer, item.getSellerOrder(), ReviewStatus.VISIBLE);

        // Validation: blank / > 2000 chars -> 400
        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", prodReview.getId())
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("replyText", "   "))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", prodReview.getId())
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("replyText", "x".repeat(2001)))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // Missing review -> 404 REVIEW_NOT_FOUND
        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", 99999999L)
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("replyText", "Hello"))))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_NOT_FOUND"));

        // Product: PUT #1 creates, PUT #2 updates same row, preserves createdAt & customer review
        MvcResult prodPut1 = mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", prodReview.getId())
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("replyText", "First product reply"))))
            .andExpect(status().isOk())
            .andReturn();
        Long replyId1 = objectMapper.readTree(prodPut1.getResponse().getContentAsString()).at("/data/id").asLong();
        LocalDateTime createdAt1 = reviewReplyRepository.findById(replyId1).orElseThrow().getCreatedAt();

        Thread.sleep(1050);

        MvcResult prodPut2 = mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", prodReview.getId())
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("replyText", "  Updated product reply  "))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(replyId1))
            .andExpect(jsonPath("$.data.replyText").value("Updated product reply"))
            .andReturn();
        ReviewReply afterUpdate = reviewReplyRepository.findById(replyId1).orElseThrow();
        assertThat(afterUpdate.getCreatedAt().truncatedTo(ChronoUnit.SECONDS))
            .isEqualTo(createdAt1.truncatedTo(ChronoUnit.SECONDS));
        assertThat(afterUpdate.getUpdatedAt()).isAfter(afterUpdate.getCreatedAt());

        // Customer review rating, comment, media untouched
        ProductReview refreshedProd = productReviewRepository.findById(prodReview.getId()).orElseThrow();
        assertThat(refreshedProd.getRating()).isEqualTo(5);
        assertThat(refreshedProd.getComment()).isEqualTo("Customer product comment");
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT_REVIEW, prodReview.getId())).hasSize(1);

        // Other seller blocked on PUT & DELETE -> 403
        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", prodReview.getId())
                .header("Authorization", "Bearer " + otherToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("replyText", "Hack"))))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", prodReview.getId())
                .header("Authorization", "Bearer " + otherToken))
            .andExpect(status().isForbidden());

        // Store: PUT #1 creates, PUT #2 updates
        MvcResult storePut1 = mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "STORE", storeReview.getId())
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("replyText", "Store reply 1"))))
            .andExpect(status().isOk())
            .andReturn();
        Long storeReplyId = objectMapper.readTree(storePut1.getResponse().getContentAsString()).at("/data/id").asLong();

        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "STORE", storeReview.getId())
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("replyText", "Store reply 2"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(storeReplyId));

        // HIDDEN blocks PUT (409 REVIEW_HIDDEN) but allows DELETE (200) for both PRODUCT and STORE
        prodReview.setStatus(ReviewStatus.HIDDEN);
        productReviewRepository.saveAndFlush(prodReview);
        storeReview.setStatus(ReviewStatus.HIDDEN);
        storeReviewRepository.saveAndFlush(storeReview);

        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", prodReview.getId())
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("replyText", "On hidden"))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_HIDDEN"));
        mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "STORE", storeReview.getId())
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("replyText", "On hidden"))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_HIDDEN"));

        mockMvc.perform(delete("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", prodReview.getId())
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "STORE", storeReview.getId())
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk());
    }

    @Test
    void concurrency_parallelPutUpsert_parallelDelete_andPutVsCustomerHardDelete_neverProduce500OrDuplicates()
        throws Exception {
        User customer = createUser("cust", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        String sellerToken = tokenFor(seller, "SELLER");

        // 1. Concurrent PUT upsert on same review -> no duplicate reply, both 200
        OrderItem item1 = createDeliveredOrderItem(customer, seller);
        ProductReview r1 = createProductReview(customer, item1, ReviewStatus.VISIBLE);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready1 = new CountDownLatch(2);
        CountDownLatch start1 = new CountDownLatch(1);

        Callable<Integer> putTask1 = () -> {
            ready1.countDown();
            start1.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", r1.getId())
                    .header("Authorization", "Bearer " + sellerToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("replyText", "Concurrent 1"))))
                .andReturn().getResponse().getStatus();
        };
        Callable<Integer> putTask2 = () -> {
            ready1.countDown();
            start1.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", r1.getId())
                    .header("Authorization", "Bearer " + sellerToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("replyText", "Concurrent 2"))))
                .andReturn().getResponse().getStatus();
        };

        Future<Integer> pf1 = pool.submit(putTask1);
        Future<Integer> pf2 = pool.submit(putTask2);
        assertThat(ready1.await(5, TimeUnit.SECONDS)).isTrue();
        start1.countDown();
        assertThat(pf1.get(15, TimeUnit.SECONDS)).isEqualTo(200);
        assertThat(pf2.get(15, TimeUnit.SECONDS)).isEqualTo(200);
        assertThat(reviewReplyRepository.findAll().stream()
            .filter(rep -> rep.getReviewType() == ReviewType.PRODUCT && rep.getReviewId().equals(r1.getId()))
            .toList()).hasSize(1);

        // 2. Concurrent DELETE twice -> one 200, one 404 REVIEW_REPLY_NOT_FOUND, never 500
        CountDownLatch ready2 = new CountDownLatch(2);
        CountDownLatch start2 = new CountDownLatch(1);
        Callable<Integer> delTask = () -> {
            ready2.countDown();
            start2.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(delete("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", r1.getId())
                    .header("Authorization", "Bearer " + sellerToken))
                .andReturn().getResponse().getStatus();
        };
        Future<Integer> df1 = pool.submit(delTask);
        Future<Integer> df2 = pool.submit(delTask);
        assertThat(ready2.await(5, TimeUnit.SECONDS)).isTrue();
        start2.countDown();
        List<Integer> delStatuses = List.of(df1.get(15, TimeUnit.SECONDS), df2.get(15, TimeUnit.SECONDS));
        assertThat(delStatuses).containsExactlyInAnyOrder(200, 404);

        // 3. Concurrent PUT vs Customer Hard Delete Review -> safe (200 or 404, never 500)
        OrderItem item2 = createDeliveredOrderItem(customer, seller);
        ProductReview r2 = createProductReview(customer, item2, ReviewStatus.VISIBLE);
        CountDownLatch ready3 = new CountDownLatch(2);
        CountDownLatch start3 = new CountDownLatch(1);
        Future<Integer> putVsDelFuture = pool.submit(() -> {
            ready3.countDown();
            start3.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(put("/api/v1/seller/reviews/{reviewType}/{reviewId}/reply", "PRODUCT", r2.getId())
                    .header("Authorization", "Bearer " + sellerToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("replyText", "Race with delete"))))
                .andReturn().getResponse().getStatus();
        });
        Future<Void> hardDelFuture = pool.submit(() -> {
            ready3.countDown();
            start3.await(5, TimeUnit.SECONDS);
            productReviewService.deleteProductReview(customer.getId(), r2.getId());
            return null;
        });
        assertThat(ready3.await(5, TimeUnit.SECONDS)).isTrue();
        start3.countDown();
        int raceStatus = putVsDelFuture.get(15, TimeUnit.SECONDS);
        hardDelFuture.get(15, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(raceStatus).isIn(200, 404);
        assertThat(productReviewRepository.findById(r2.getId())).isEmpty();
        assertThat(reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.PRODUCT, r2.getId())).isEmpty();
    }
}
