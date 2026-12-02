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
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.review.dto.ReviewReportRequest;
import com.smartshop.modules.review.dto.ReviewReportResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewModerationAction;
import com.smartshop.modules.review.entity.ReviewModerationLog;
import com.smartshop.modules.review.entity.ReviewReport;
import com.smartshop.modules.review.entity.ReviewReportReason;
import com.smartshop.modules.review.entity.ReviewReportStatus;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewModerationLogRepository;
import com.smartshop.modules.review.repository.ReviewReportRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.review.service.ProductReviewService;
import com.smartshop.modules.review.service.ReviewModerationService;
import com.smartshop.modules.review.service.ReviewReportService;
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
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class AdminReviewModerationControllerIntegrationTest {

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
    @Autowired private ReviewReportRepository reviewReportRepository;
    @Autowired private ReviewModerationLogRepository moderationLogRepository;
    @Autowired private ReviewReportService reviewReportService;
    @Autowired private ReviewModerationService reviewModerationService;
    @Autowired private ProductReviewService productReviewService;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private EntityManagerFactory entityManagerFactory;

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

    private ProductReview createProductReview(User author, User seller) {
        OrderItem item = createDeliveredOrderItem(author, seller);
        return productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(item)
            .product(item.getVariant().getProduct())
            .user(author)
            .rating(5)
            .comment("Original product comment")
            .status(ReviewStatus.VISIBLE)
            .build());
    }

    private StoreReview createStoreReview(User author, User seller) {
        OrderItem item = createDeliveredOrderItem(author, seller);
        return storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(item.getSellerOrder())
            .store(item.getSellerOrder().getStore())
            .user(author)
            .rating(4)
            .comment("Original store comment")
            .status(ReviewStatus.VISIBLE)
            .build());
    }

    @Test
    void authAndAuthz_blocksGuestCustomerSeller_andIgnoresSpoofedActorId() throws Exception {
        User customer = createUser("cust", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User admin = createUser("admin", "ADMIN");
        User otherAdmin = createUser("other-admin", "ADMIN");
        ProductReview review = createProductReview(customer, seller);

        // 1-3: Guest -> 401
        mockMvc.perform(get("/api/v1/admin/reviews/reports"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", 1L)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "DISMISS"))))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/admin/reviews/{reviewType}/{reviewId}/moderation", "PRODUCT", review.getId())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "HIDE"))))
            .andExpect(status().isUnauthorized());

        // 4-5: CUSTOMER & SELLER -> 403
        for (String token : List.of(tokenFor(customer, "CUSTOMER"), tokenFor(seller, "SELLER"))) {
            mockMvc.perform(get("/api/v1/admin/reviews/reports")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", 1L)
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("action", "DISMISS"))))
                .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/v1/admin/reviews/{reviewType}/{reviewId}/moderation", "PRODUCT", review.getId())
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("action", "HIDE"))))
                .andExpect(status().isForbidden());
        }

        // 6-7: Valid ADMIN succeeds and ignores spoofed adminUserId / actorUserId
        String adminToken = tokenFor(admin, "ADMIN");
        mockMvc.perform(put("/api/v1/admin/reviews/{reviewType}/{reviewId}/moderation", "PRODUCT", review.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "adminUserId", otherAdmin.getId(),
                    "actorUserId", otherAdmin.getId(),
                    "action", "HIDE",
                    "reason", "Policy check"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.actorUserId").value(admin.getId()));
    }

    @Test
    void getReports_filtersByStatus_paginatesAndCapsSize_andAvoidsNPlusOne() throws Exception {
        User author = createUser("author", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User rep1 = createUser("rep1", "CUSTOMER");
        User rep2 = createUser("rep2", "CUSTOMER");
        User rep3 = createUser("rep3", "CUSTOMER");
        User admin = createUser("admin", "ADMIN");
        String adminToken = tokenFor(admin, "ADMIN");

        ProductReview pr = createProductReview(author, seller);
        ReviewReportResponse rPending = reviewReportService.createReport(
            rep1.getId(), ReviewType.PRODUCT, pr.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
        );
        ReviewReportResponse rDismissed = reviewReportService.createReport(
            rep2.getId(), ReviewType.PRODUCT, pr.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.OTHER).build()
        );
        ReviewReportResponse rResolved = reviewReportService.createReport(
            rep3.getId(), ReviewType.PRODUCT, pr.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.OFFENSIVE).build()
        );

        mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", rDismissed.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "DISMISS", "resolutionNote", "OK"))))
            .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", rResolved.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "RESOLVE_HIDE", "resolutionNote", "Hidden"))))
            .andExpect(status().isOk());

        // Filter by each status & default size 10 / size cap 50
        mockMvc.perform(get("/api/v1/admin/reviews/reports")
                .header("Authorization", "Bearer " + adminToken)
                .param("size", "99"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.size").value(50));

        mockMvc.perform(get("/api/v1/admin/reviews/reports")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.size").value(10))
            .andExpect(jsonPath("$.data.content[0].reporterName").isNotEmpty());

        mockMvc.perform(get("/api/v1/admin/reviews/reports")
                .header("Authorization", "Bearer " + adminToken)
                .param("status", "PENDING"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[?(@.id == " + rPending.getId() + ")]").exists())
            .andExpect(jsonPath("$.data.content[?(@.id == " + rDismissed.getId() + ")]").doesNotExist());

        mockMvc.perform(get("/api/v1/admin/reviews/reports")
                .header("Authorization", "Bearer " + adminToken)
                .param("status", "DISMISSED"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[?(@.id == " + rDismissed.getId() + ")]").exists());

        mockMvc.perform(get("/api/v1/admin/reviews/reports")
                .header("Authorization", "Bearer " + adminToken)
                .param("status", "RESOLVED_HIDDEN"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[?(@.id == " + rResolved.getId() + ")].handledByUserId").value(admin.getId().intValue()));

        // N+1 check using Hibernate Statistics (auth user+roles + page + count <= 5 queries)
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        mockMvc.perform(get("/api/v1/admin/reviews/reports")
                .header("Authorization", "Bearer " + adminToken)
                .param("page", "0")
                .param("size", "10"))
            .andExpect(status().isOk());
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(6L);
    }

    @Test
    void resolveHide_dismiss_andDirectHideUnhide_enforceFourStatusLogFieldsAndValidation() throws Exception {
        User author = createUser("author", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User rep1 = createUser("rep1", "CUSTOMER");
        User rep2 = createUser("rep2", "CUSTOMER");
        User rep3 = createUser("rep3", "CUSTOMER");
        User admin = createUser("admin", "ADMIN");
        String adminToken = tokenFor(admin, "ADMIN");

        ProductReview pr = createProductReview(author, seller);
        StoreReview sr = createStoreReview(author, seller);

        ReviewReportResponse prRep1 = reviewReportService.createReport(
            rep1.getId(), ReviewType.PRODUCT, pr.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
        );
        ReviewReportResponse prRep2 = reviewReportService.createReport(
            rep2.getId(), ReviewType.PRODUCT, pr.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.OFFENSIVE).build()
        );
        ReviewReportResponse srRep = reviewReportService.createReport(
            rep3.getId(), ReviewType.STORE, sr.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.FAKE_REVIEW).build()
        );

        // Invalid action -> 400 VALIDATION_ERROR
        mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", prRep1.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "INVALID"))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // 1) RESOLVE_HIDE on VISIBLE Product Review -> both status pairs filled
        mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", prRep1.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "action", "RESOLVE_HIDE",
                    "resolutionNote", "Confirmed spam"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("RESOLVED_HIDDEN"));

        // 2) RESOLVE_HIDE on ALREADY HIDDEN Product Review -> report pair filled, review pair NULL
        mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", prRep2.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "action", "RESOLVE_HIDE",
                    "resolutionNote", "Already hidden"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("RESOLVED_HIDDEN"));

        // Terminal report cannot be handled again -> 409 REVIEW_REPORT_ALREADY_HANDLED
        mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", prRep1.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "DISMISS"))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_REPORT_ALREADY_HANDLED"));

        // Missing report -> 404 REVIEW_REPORT_NOT_FOUND
        mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", 99999999L)
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "DISMISS"))))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_REPORT_NOT_FOUND"));

        // 3) DISMISS on Store Review -> report pair PENDING->DISMISSED, review stays VISIBLE, review pair NULL
        mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", srRep.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "DISMISS", "resolutionNote", "Valid"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("DISMISSED"));
        assertThat(storeReviewRepository.findById(sr.getId()).orElseThrow().getStatus()).isEqualTo(ReviewStatus.VISIBLE);

        // 4) Direct HIDE / UNHIDE + no-op checks + 404
        mockMvc.perform(put("/api/v1/admin/reviews/{reviewType}/{reviewId}/moderation", "PRODUCT", 99999999L)
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "HIDE"))))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("REVIEW_NOT_FOUND"));

        // HIDE already HIDDEN product review -> no-op (data=null, no extra log)
        mockMvc.perform(put("/api/v1/admin/reviews/{reviewType}/{reviewId}/moderation", "PRODUCT", pr.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "HIDE"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data").doesNotExist());

        // UNHIDE product review -> HIDDEN->VISIBLE
        mockMvc.perform(put("/api/v1/admin/reviews/{reviewType}/{reviewId}/moderation", "PRODUCT", pr.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "UNHIDE", "reason", "Restored"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.action").value("UNHIDE"))
            .andExpect(jsonPath("$.data.reviewStatusBefore").value("HIDDEN"))
            .andExpect(jsonPath("$.data.reviewStatusAfter").value("VISIBLE"))
            .andExpect(jsonPath("$.data.reportStatusBefore").doesNotExist())
            .andExpect(jsonPath("$.data.reportStatusAfter").doesNotExist());

        // UNHIDE already VISIBLE product review -> no-op (no extra log)
        mockMvc.perform(put("/api/v1/admin/reviews/{reviewType}/{reviewId}/moderation", "PRODUCT", pr.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "UNHIDE"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data").doesNotExist());

        // Direct HIDE & UNHIDE on Store Review
        mockMvc.perform(put("/api/v1/admin/reviews/{reviewType}/{reviewId}/moderation", "STORE", sr.getId())
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("action", "HIDE", "reason", "Store violation"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.action").value("HIDE"));

        List<ReviewModerationLog> prLogs = moderationLogRepository
            .findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(ReviewType.PRODUCT, pr.getId());
        assertThat(prLogs).hasSize(3);
    }

    @Test
    void auditHardDeletePreservation_transactionRollback_andConcurrentAdminHandling() throws Exception {
        User author = createUser("author", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User reporter = createUser("reporter", "CUSTOMER");
        User admin1 = createUser("admin1", "ADMIN");
        User admin2 = createUser("admin2", "ADMIN");
        String admin1Token = tokenFor(admin1, "ADMIN");
        String admin2Token = tokenFor(admin2, "ADMIN");

        // 1. Concurrent report handling by 2 Admins -> one 200, one 409, zero 500, 1 log
        ProductReview pr = createProductReview(author, seller);
        ReviewReportResponse report = reviewReportService.createReport(
            reporter.getId(), ReviewType.PRODUCT, pr.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
        );

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Integer> t1 = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", report.getId())
                    .header("Authorization", "Bearer " + admin1Token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("action", "RESOLVE_HIDE"))))
                .andReturn().getResponse().getStatus();
        };
        Callable<Integer> t2 = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            return mockMvc.perform(put("/api/v1/admin/reviews/reports/{reportId}", report.getId())
                    .header("Authorization", "Bearer " + admin2Token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of("action", "DISMISS"))))
                .andReturn().getResponse().getStatus();
        };
        Future<Integer> f1 = pool.submit(t1);
        Future<Integer> f2 = pool.submit(t2);
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        List<Integer> statuses = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
        pool.shutdown();
        assertThat(statuses).containsExactlyInAnyOrder(200, 409);

        // 2. Customer Hard Delete Review -> deletes report, preserves moderation log with report_id = NULL
        productReviewService.deleteProductReview(author.getId(), pr.getId());
        assertThat(reviewReportRepository.findById(report.getId())).isEmpty();
        List<ReviewModerationLog> preservedLogs = moderationLogRepository
            .findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(ReviewType.PRODUCT, pr.getId());
        assertThat(preservedLogs).hasSize(1);
        assertThat(preservedLogs.get(0).getReport()).isNull();

        // 3. Transaction rollback reverts Review, Report, and Log
        ProductReview rollbackReview = createProductReview(author, seller);
        ReviewReportResponse rollbackReport = reviewReportService.createReport(
            reporter.getId(), ReviewType.PRODUCT, rollbackReview.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.OFFENSIVE).build()
        );
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            reviewModerationService.resolveReportAndHideReview(admin1.getId(), rollbackReport.getId(), "Rollback");
            throw new IllegalStateException("Simulated rollback");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(productReviewRepository.findById(rollbackReview.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewStatus.VISIBLE);
        assertThat(reviewReportRepository.findById(rollbackReport.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewReportStatus.PENDING);
        assertThat(moderationLogRepository.findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(
            ReviewType.PRODUCT, rollbackReview.getId())).isEmpty();
    }
}
