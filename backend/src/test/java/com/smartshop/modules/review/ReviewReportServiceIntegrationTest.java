package com.smartshop.modules.review;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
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
import com.smartshop.modules.review.entity.ReviewReport;
import com.smartshop.modules.review.entity.ReviewReportReason;
import com.smartshop.modules.review.entity.ReviewReportStatus;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewReportRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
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
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class ReviewReportServiceIntegrationTest {

    @Autowired private ReviewReportService reviewReportService;
    @Autowired private ReviewModerationService reviewModerationService;
    @Autowired private ReviewReportRepository reviewReportRepository;
    @Autowired private ProductReviewRepository productReviewRepository;
    @Autowired private StoreReviewRepository storeReviewRepository;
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
    @Autowired private TransactionTemplate transactionTemplate;

    private User createUser(String prefix, String roleName) {
        User user = userRepository.saveAndFlush(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@test.com")
            .passwordHash("hash")
            .fullName("User " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
        if (roleName != null) {
            Role role = roleRepository.findByName(roleName)
                .orElseGet(() -> roleRepository.saveAndFlush(Role.builder().name(roleName).build()));
            userRoleRepository.saveAndFlush(UserRole.builder()
                .id(new UserRoleId(user.getId(), role.getId()))
                .user(user)
                .role(role)
                .build());
        }
        return user;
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
            .comment("Good product")
            .status(ReviewStatus.VISIBLE)
            .build());
    }

    private StoreReview createStoreReview(User author, User seller) {
        OrderItem item = createDeliveredOrderItem(author, seller);
        SellerOrder so = item.getSellerOrder();
        return storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(so)
            .store(so.getStore())
            .user(author)
            .rating(4)
            .comment("Good store")
            .status(ReviewStatus.VISIBLE)
            .build());
    }

    @Test
    void createReport_succeedsForProductAndStoreReviews_withoutChangingReviewStatus() {
        User author = createUser("author", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User reporter1 = createUser("reporter1", "CUSTOMER");
        User reporter2 = createUser("reporter2", "CUSTOMER");

        ProductReview productReview = createProductReview(author, seller);
        StoreReview storeReview = createStoreReview(author, seller);

        ReviewReportResponse productReport = reviewReportService.createReport(
            reporter1.getId(),
            ReviewType.PRODUCT,
            productReview.getId(),
            ReviewReportRequest.builder()
                .reasonCode(ReviewReportReason.SPAM)
                .reasonDetail("  Contains spam links  ")
                .build()
        );

        assertThat(productReport.getId()).isNotNull();
        assertThat(productReport.getReviewType()).isEqualTo(ReviewType.PRODUCT);
        assertThat(productReport.getReviewId()).isEqualTo(productReview.getId());
        assertThat(productReport.getReporterUserId()).isEqualTo(reporter1.getId());
        assertThat(productReport.getReasonCode()).isEqualTo(ReviewReportReason.SPAM);
        assertThat(productReport.getReasonDetail()).isEqualTo("Contains spam links");
        assertThat(productReport.getStatus()).isEqualTo(ReviewReportStatus.PENDING);

        ReviewReportResponse storeReport = reviewReportService.createReport(
            reporter1.getId(),
            ReviewType.STORE,
            storeReview.getId(),
            ReviewReportRequest.builder()
                .reasonCode(ReviewReportReason.OFFENSIVE)
                .reasonDetail("Rude language")
                .build()
        );

        assertThat(storeReport.getReviewType()).isEqualTo(ReviewType.STORE);
        assertThat(storeReport.getReviewId()).isEqualTo(storeReview.getId());
        assertThat(storeReport.getReporterUserId()).isEqualTo(reporter1.getId());
        assertThat(storeReport.getStatus()).isEqualTo(ReviewReportStatus.PENDING);

        // Different customer can report the same review
        ReviewReportResponse otherCustomerReport = reviewReportService.createReport(
            reporter2.getId(),
            ReviewType.PRODUCT,
            productReview.getId(),
            ReviewReportRequest.builder()
                .reasonCode(ReviewReportReason.FAKE_REVIEW)
                .build()
        );
        assertThat(otherCustomerReport.getReporterUserId()).isEqualTo(reporter2.getId());

        // Review status remains VISIBLE after reports
        assertThat(productReviewRepository.findById(productReview.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewStatus.VISIBLE);
        assertThat(storeReviewRepository.findById(storeReview.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewStatus.VISIBLE);
    }

    @Test
    void createReport_blocksDuplicateEvenAfterDismissed_andValidatesTargetAndInputAndIdentity() {
        User author = createUser("author", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User reporter = createUser("reporter", "CUSTOMER");
        User admin = createUser("admin", "ADMIN");

        ProductReview review = createProductReview(author, seller);

        // Missing review -> 404
        assertThatThrownBy(() -> reviewReportService.createReport(
            reporter.getId(),
            ReviewType.PRODUCT,
            99999999L,
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
        ))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_NOT_FOUND");

        // Unauthenticated / unknown user -> 401
        assertThatThrownBy(() -> reviewReportService.createReport(
            null,
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThatThrownBy(() -> reviewReportService.createReport(
            99999999L,
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.UNAUTHORIZED);

        // Invalid reasonCode (null) -> 400
        assertThatThrownBy(() -> reviewReportService.createReport(
            reporter.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReportRequest.builder().reasonCode(null).build()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        // reasonDetail > 1000 chars -> 400
        assertThatThrownBy(() -> reviewReportService.createReport(
            reporter.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReportRequest.builder()
                .reasonCode(ReviewReportReason.OTHER)
                .reasonDetail("x".repeat(1001))
                .build()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        // Valid first report
        ReviewReportResponse first = reviewReportService.createReport(
            reporter.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
        );
        assertThat(first.getReporterUserId()).isEqualTo(reporter.getId());

        // Duplicate while PENDING -> 409
        assertThatThrownBy(() -> reviewReportService.createReport(
            reporter.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.OFFENSIVE).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_REPORT_ALREADY_EXISTS")
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.CONFLICT);

        // Dismiss report, then re-report by same customer -> still 409
        reviewModerationService.dismissReport(admin.getId(), first.getId(), "Not spam");

        assertThatThrownBy(() -> reviewReportService.createReport(
            reporter.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.FAKE_REVIEW).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_REPORT_ALREADY_EXISTS")
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void concurrentCreateReport_allowsOnlyOneReportPerCustomerAndRollsBackOnFailure() throws Exception {
        User author = createUser("author", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User reporter = createUser("reporter", "CUSTOMER");
        ProductReview review = createProductReview(author, seller);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Throwable> task = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                reviewReportService.createReport(
                    reporter.getId(),
                    ReviewType.PRODUCT,
                    review.getId(),
                    ReviewReportRequest.builder()
                        .reasonCode(ReviewReportReason.INAPPROPRIATE_MEDIA)
                        .reasonDetail("Concurrent report")
                        .build()
                );
                return null;
            } catch (Throwable t) {
                return t;
            }
        };

        Future<Throwable> f1 = pool.submit(task);
        Future<Throwable> f2 = pool.submit(task);
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        Throwable r1 = f1.get(15, TimeUnit.SECONDS);
        Throwable r2 = f2.get(15, TimeUnit.SECONDS);
        pool.shutdown();

        List<Throwable> errors = List.of(r1 == null ? new RuntimeException("OK") : r1, r2 == null ? new RuntimeException("OK") : r2);
        long successCount = List.of(r1 == null, r2 == null).stream().filter(Boolean::booleanValue).count();
        assertThat(successCount).isEqualTo(1);
        Throwable failure = r1 != null ? r1 : r2;
        assertThat(failure)
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_REPORT_ALREADY_EXISTS");

        List<ReviewReport> savedReports = reviewReportRepository.findAll().stream()
            .filter(r -> r.getReviewType() == ReviewType.PRODUCT
                && r.getReviewId().equals(review.getId())
                && r.getReporterUser().getId().equals(reporter.getId()))
            .toList();
        assertThat(savedReports).hasSize(1);

        // Verify rollback when transaction fails
        User reporter2 = createUser("reporter2", "CUSTOMER");
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            reviewReportService.createReport(
                reporter2.getId(),
                ReviewType.PRODUCT,
                review.getId(),
                ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
            );
            throw new IllegalStateException("Simulated downstream failure");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(reviewReportRepository.existsByReviewTypeAndReviewIdAndReporterUserId(
            ReviewType.PRODUCT,
            review.getId(),
            reporter2.getId()
        )).isFalse();
    }

    @Test
    void duplicateConstraintDetection_matchesOnlyUniqueReporterConstraint() {
        DataIntegrityViolationException exactMessage = new DataIntegrityViolationException(
            "Duplicate entry 'PRODUCT-1-2' for key 'uk_review_reports_unique_reporter'"
        );
        DataIntegrityViolationException exactHibernateConstraint = new DataIntegrityViolationException(
            "could not execute statement",
            new ConstraintViolationException(
                "Duplicate entry",
                new java.sql.SQLException("Duplicate entry"),
                "review_reports.uk_review_reports_unique_reporter"
            )
        );
        DataIntegrityViolationException otherDuplicateConstraint = new DataIntegrityViolationException(
            "Duplicate entry 'abc' for key 'uk_some_other_constraint'"
        );
        DataIntegrityViolationException otherConstraint = new DataIntegrityViolationException(
            "could not execute statement",
            new ConstraintViolationException(
                "FK violation",
                new java.sql.SQLException("Cannot add or update a child row"),
                "fk_review_reports_reporter"
            )
        );

        assertThat(reviewReportService.isDuplicateReportConstraint(exactMessage)).isTrue();
        assertThat(reviewReportService.isDuplicateReportConstraint(exactHibernateConstraint)).isTrue();
        assertThat(reviewReportService.isDuplicateReportConstraint(otherDuplicateConstraint)).isFalse();
        assertThat(reviewReportService.isDuplicateReportConstraint(otherConstraint)).isFalse();
    }
}
