package com.smartshop.modules.review;

import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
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
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewModerationAction;
import com.smartshop.modules.review.entity.ReviewReply;
import com.smartshop.modules.review.entity.ReviewReport;
import com.smartshop.modules.review.entity.ReviewReportReason;
import com.smartshop.modules.review.entity.ReviewReportStatus;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewModerationLogRepository;
import com.smartshop.modules.review.repository.ReviewReplyRepository;
import com.smartshop.modules.review.repository.ReviewReportRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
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
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AdminReviewIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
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
    @Autowired private ReviewReplyRepository replyRepository;
    @Autowired private ReviewReportRepository reportRepository;
    @Autowired private ReviewModerationLogRepository logRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private JdbcTemplate jdbcTemplate;

    @MockitoBean private StorageProvider storageProvider;

    private MockMvc mockMvc;

    private final List<Long> createdOrderIds = new ArrayList<>();
    private final List<Long> createdProductIds = new ArrayList<>();
    private final List<Long> createdMediaIds = new ArrayList<>();
    private final List<Long> createdStoreIds = new ArrayList<>();
    private final List<Long> createdCategoryIds = new ArrayList<>();
    private final List<Long> createdUserIds = new ArrayList<>();

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0));
    }

    @AfterEach
    void tearDown() {
        for (Long uid : createdUserIds) {
            jdbcTemplate.update("DELETE FROM review_moderation_logs WHERE actor_user_id = ? OR target_author_user_id = ?", uid, uid);
            jdbcTemplate.update("DELETE FROM review_reports WHERE reporter_user_id = ? OR handled_by_user_id = ?", uid, uid);
            jdbcTemplate.update("DELETE FROM review_replies WHERE seller_user_id = ?", uid);
            jdbcTemplate.update("DELETE FROM store_reviews WHERE user_id = ?", uid);
            jdbcTemplate.update("DELETE FROM reviews WHERE user_id = ?", uid);
        }
        for (Long orderId : createdOrderIds) {
            jdbcTemplate.update(
                "DELETE oi FROM order_items oi JOIN seller_orders so ON oi.seller_order_id = so.id WHERE so.order_id = ?",
                orderId
            );
            jdbcTemplate.update("DELETE FROM seller_orders WHERE order_id = ?", orderId);
            jdbcTemplate.update("DELETE FROM orders WHERE id = ?", orderId);
        }
        createdOrderIds.clear();

        for (Long mediaId : createdMediaIds) {
            jdbcTemplate.update("DELETE FROM media_delete_outbox WHERE media_id = ?", mediaId);
            jdbcTemplate.update("DELETE FROM media_links WHERE media_id = ?", mediaId);
            jdbcTemplate.update("DELETE FROM media_files WHERE id = ?", mediaId);
        }
        createdMediaIds.clear();

        for (Long productId : createdProductIds) {
            jdbcTemplate.update("DELETE FROM product_variants WHERE product_id = ?", productId);
            jdbcTemplate.update("DELETE FROM products WHERE id = ?", productId);
        }
        createdProductIds.clear();

        for (Long storeId : createdStoreIds) {
            jdbcTemplate.update("DELETE FROM stores WHERE id = ?", storeId);
        }
        createdStoreIds.clear();

        for (Long catId : createdCategoryIds) {
            jdbcTemplate.update("DELETE FROM categories WHERE id = ?", catId);
        }
        createdCategoryIds.clear();

        if (!createdUserIds.isEmpty()) {
            userRoleRepository.deleteAll(
                userRoleRepository.findAll().stream()
                    .filter(ur -> createdUserIds.contains(ur.getUser().getId()))
                    .toList()
            );
            userRepository.deleteAllById(createdUserIds);
            createdUserIds.clear();
        }
    }

    private User createUser(String roleName, String fullName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email("admin-rev-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Pass@1234"))
            .fullName(fullName)
            .status(UserStatus.ACTIVE)
            .build());
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        createdUserIds.add(user.getId());
        return user;
    }

    private String tokenFor(User user, String roleName) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roleName));
    }

    private OrderItem createDeliveredOrderItem(User buyer, Store store, ProductVariant variant) {
        Order order = orderRepository.saveAndFlush(Order.builder()
            .user(buyer)
            .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 8))
            .orderStatus(OrderStatus.DELIVERED)
            .recipientName(buyer.getFullName())
            .recipientPhone("0900000000")
            .shippingProvince("HCM")
            .shippingDistrict("Q1")
            .shippingWard("Ben Nghe")
            .shippingAddress("Test Addr")
            .subtotal(variant.getPrice())
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(variant.getPrice())
            .build());
        createdOrderIds.add(order.getId());

        SellerOrder sellerOrder = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(order)
            .store(store)
            .sellerOrderCode("SO-" + UUID.randomUUID().toString().substring(0, 8))
            .status(SellerOrderStatus.DELIVERED)
            .subtotal(variant.getPrice())
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(variant.getPrice())
            .build());

        return orderItemRepository.saveAndFlush(OrderItem.builder()
            .sellerOrder(sellerOrder)
            .variant(variant)
            .productName(variant.getProduct().getName())
            .sku(variant.getSku())
            .unitPrice(variant.getPrice())
            .quantity(1)
            .subtotal(variant.getPrice())
            .build());
    }

    @Test
    void customerAndSellerCannotAccessNewAdminReviewEndpoints() throws Exception {
        User customer = createUser("CUSTOMER", "Cust");
        User seller = createUser("SELLER", "Sell");

        for (String token : List.of(tokenFor(customer, "CUSTOMER"), tokenFor(seller, "SELLER"))) {
            mockMvc.perform(get("/api/v1/admin/reviews").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/v1/admin/reviews/PRODUCT/1").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/admin/reviews/moderation-logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
        }
    }

    @Test
    void listDeleteReviewClosesPendingReportsKeepsReplyDetachesMediaExcludesRatingAndBlocksHideUnhide() throws Exception {
        User admin = createUser("ADMIN", "Admin Reviewer");
        User seller = createUser("SELLER", "Seller Rev");
        User buyer1 = createUser("CUSTOMER", "Buyer One");
        User buyer2 = createUser("CUSTOMER", "Buyer Two");
        String adminToken = tokenFor(admin, "ADMIN");

        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("Rev Store " + UUID.randomUUID())
            .slug("rev-store-" + UUID.randomUUID())
            .status(StoreStatus.ACTIVE)
            .build());
        createdStoreIds.add(store.getId());

        Category cat = categoryRepository.saveAndFlush(Category.builder()
            .name("Rev Cat " + UUID.randomUUID())
            .slug("rev-cat-" + UUID.randomUUID())
            .status(CategoryStatus.ACTIVE)
            .build());
        createdCategoryIds.add(cat.getId());

        Product product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(cat)
            .name("Review Target Item")
            .slug("rev-prod-" + UUID.randomUUID())
            .status(ProductStatus.ACTIVE)
            .build());
        createdProductIds.add(product.getId());

        ProductVariant variant = variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .sku("SKU-REV-" + UUID.randomUUID().toString().substring(0, 6))
            .price(new BigDecimal("100000"))
            .stockQuantity(5)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());

        OrderItem oi1 = createDeliveredOrderItem(buyer1, store, variant);
        OrderItem oi2 = createDeliveredOrderItem(buyer2, store, variant);

        ProductReview revToDelete = productReviewRepository.saveAndFlush(ProductReview.builder()
            .user(buyer1)
            .product(product)
            .orderItem(oi1)
            .rating(1)
            .comment("Abusive review keyword123")
            .status(ReviewStatus.VISIBLE)
            .build());

        ProductReview revGood = productReviewRepository.saveAndFlush(ProductReview.builder()
            .user(buyer2)
            .product(product)
            .orderItem(oi2)
            .rating(5)
            .comment("Great product!")
            .status(ReviewStatus.VISIBLE)
            .build());

        StoreReview storeReview = storeReviewRepository.saveAndFlush(StoreReview.builder()
            .user(buyer1)
            .store(store)
            .sellerOrder(oi1.getSellerOrder())
            .rating(4)
            .comment("Good store service")
            .status(ReviewStatus.VISIBLE)
            .build());

        // Seller reply + Pending report + Media on revToDelete
        ReviewReply reply = replyRepository.saveAndFlush(ReviewReply.builder()
            .reviewType(ReviewType.PRODUCT)
            .reviewId(revToDelete.getId())
            .store(store)
            .sellerUser(seller)
            .replyText("Thank you for feedback")
            .build());

        ReviewReport pendingReport = reportRepository.saveAndFlush(ReviewReport.builder()
            .reviewType(ReviewType.PRODUCT)
            .reviewId(revToDelete.getId())
            .reporterUser(buyer2)
            .reasonCode(ReviewReportReason.OFFENSIVE)
            .status(ReviewReportStatus.PENDING)
            .build());

        MediaFile reviewMedia = mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(buyer1)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(MediaVisibility.PUBLIC)
            .purpose(MediaPurpose.PRODUCT_REVIEW)
            .mediaType(com.smartshop.modules.media.entity.MediaType.IMAGE)
            .storageKey("public/reviews/" + UUID.randomUUID() + ".jpg")
            .originalFilename("proof.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(512L)
            .snapshotProtected(false)
            .status(MediaStatus.ATTACHED)
            .build());
        createdMediaIds.add(reviewMedia.getId());
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(reviewMedia)
            .entityType(MediaEntityType.PRODUCT_REVIEW)
            .entityId(revToDelete.getId())
            .displayOrder(0)
            .build());

        // List PRODUCT & STORE reviews
        mockMvc.perform(get("/api/v1/admin/reviews")
                .param("reviewType", "PRODUCT")
                .param("keyword", "keyword123")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(revToDelete.getId()))
            .andExpect(jsonPath("$.data.content[0].pendingReportCount").value(1));

        mockMvc.perform(get("/api/v1/admin/reviews")
                .param("reviewType", "STORE")
                .param("storeId", String.valueOf(store.getId()))
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(storeReview.getId()));

        // Concurrent delete requests on revToDelete -> 1 succeeds (200), 1 fails (409)
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(executor.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(delete("/api/v1/admin/reviews/PRODUCT/" + revToDelete.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Offensive language\"}")
                        .header("Authorization", "Bearer " + adminToken))
                    .andReturn()
                    .getResponse()
                    .getStatus();
            }));
        }
        ready.await(5, TimeUnit.SECONDS);
        go.countDown();
        List<Integer> statuses = List.of(futures.get(0).get(), futures.get(1).get());
        executor.shutdownNow();
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);

        // Row preserved with status DELETED
        assertThat(productReviewRepository.findById(revToDelete.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewStatus.DELETED);

        // Pending report closed automatically
        assertThat(reportRepository.findById(pendingReport.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewReportStatus.RESOLVED_HIDDEN);

        // Seller reply preserved
        assertThat(replyRepository.findById(reply.getId())).isPresent();

        // Media detached & outbox enqueued
        assertThat(mediaLinkRepository.existsByMediaId(reviewMedia.getId())).isFalse();
        assertThat(outboxRepository.findByMediaId(reviewMedia.getId()))
            .isPresent()
            .get()
            .extracting(o -> o.getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.PENDING);

        // Public reviews & rating summary exclude DELETED review -> only revGood (5.0)
        mockMvc.perform(get("/api/v1/products/" + product.getId() + "/reviews"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(revGood.getId()));

        mockMvc.perform(get("/api/v1/products/" + product.getId() + "/reviews/summary"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalVisibleReviews").value(1))
            .andExpect(jsonPath("$.data.averageRating").value(5.0));

        // HIDE & UNHIDE after DELETED return 409 REVIEW_ALREADY_DELETED
        mockMvc.perform(put("/api/v1/admin/reviews/PRODUCT/" + revToDelete.getId() + "/moderation")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"HIDE\",\"reason\":\"Try hide\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_ALREADY_DELETED"));

        mockMvc.perform(put("/api/v1/admin/reviews/PRODUCT/" + revToDelete.getId() + "/moderation")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"action\":\"UNHIDE\",\"reason\":\"Try unhide\"}")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_ALREADY_DELETED"));

        // Moderation logs query returns exactly 1 ADMIN_DELETE with names
        assertThat(logRepository.findForAdmin(
            ReviewType.PRODUCT, revToDelete.getId(), null, null, ReviewModerationAction.ADMIN_DELETE, PageRequest.of(0, 10)
        ).getContent()).hasSize(1);

        mockMvc.perform(get("/api/v1/admin/reviews/moderation-logs")
                .param("reviewType", "PRODUCT")
                .param("reviewId", String.valueOf(revToDelete.getId()))
                .param("action", "ADMIN_DELETE")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].actorName").value("Admin Reviewer"))
            .andExpect(jsonPath("$.data.content[0].targetAuthorName").value("Buyer One"));
    }
}
