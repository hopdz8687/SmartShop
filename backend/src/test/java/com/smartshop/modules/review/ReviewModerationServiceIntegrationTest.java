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
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.review.dto.ReviewModerationLogResponse;
import com.smartshop.modules.review.dto.ReviewReplyRequest;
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
import com.smartshop.modules.review.repository.ReviewReplyRepository;
import com.smartshop.modules.review.repository.ReviewReportRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.review.service.ProductReviewService;
import com.smartshop.modules.review.service.ReviewModerationService;
import com.smartshop.modules.review.service.ReviewReplyService;
import com.smartshop.modules.review.service.ReviewReportService;
import com.smartshop.modules.review.service.StoreReviewService;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
class ReviewModerationServiceIntegrationTest {

    @Autowired private ReviewModerationService reviewModerationService;
    @Autowired private ReviewReportService reviewReportService;
    @Autowired private ReviewReplyService reviewReplyService;
    @Autowired private ProductReviewService productReviewService;
    @Autowired private StoreReviewService storeReviewService;
    @Autowired private ProductReviewRepository productReviewRepository;
    @Autowired private StoreReviewRepository storeReviewRepository;
    @Autowired private ReviewReportRepository reviewReportRepository;
    @Autowired private ReviewReplyRepository reviewReplyRepository;
    @Autowired private ReviewModerationLogRepository moderationLogRepository;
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
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaLinkService mediaLinkService;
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
            .comment("Original product comment")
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
            .comment("Original store comment")
            .status(ReviewStatus.VISIBLE)
            .build());
    }

    private MediaFile createUploadedMedia(User owner) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageKey("public/reviews/" + UUID.randomUUID() + ".jpg")
            .originalFilename("photo.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .mediaType(MediaType.IMAGE)
            .purpose(MediaPurpose.PRODUCT_REVIEW)
            .visibility(MediaVisibility.PUBLIC)
            .status(MediaStatus.PENDING_ATTACH)
            .snapshotProtected(false)
            .expiresAt(LocalDateTime.now().plusHours(1))
            .build());
    }

    @Test
    void hideAndUnhide_transitionsStatus_skipsNoOpLogs_andPreservesMediaReplyAndReports() {
        User author = createUser("author", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User reporter = createUser("reporter", "CUSTOMER");
        User admin = createUser("admin", "ADMIN");

        ProductReview review = createProductReview(author, seller);
        MediaFile media = createUploadedMedia(author);
        mediaLinkService.attachMedia(
            author.getId(),
            MediaEntityType.PRODUCT_REVIEW,
            review.getId(),
            List.of(new MediaAttachItem(media.getId(), 0))
        );
        reviewReplyService.createReply(
            seller.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReplyRequest.builder().replyText("Thank you").build()
        );
        ReviewReportResponse pendingReport = reviewReportService.createReport(
            reporter.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
        );

        // UNHIDE while VISIBLE -> no-op, no log
        ReviewModerationLogResponse unhideNoOp = reviewModerationService.unhideReview(
            admin.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            "Already visible"
        );
        assertThat(unhideNoOp).isNull();
        assertThat(moderationLogRepository.findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(
            ReviewType.PRODUCT,
            review.getId()
        )).isEmpty();

        // HIDE while VISIBLE -> transitions to HIDDEN and logs review status pair only
        ReviewModerationLogResponse hideLog = reviewModerationService.hideReview(
            admin.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            "Policy violation"
        );
        assertThat(hideLog).isNotNull();
        assertThat(hideLog.getAction()).isEqualTo(ReviewModerationAction.HIDE);
        assertThat(hideLog.getReviewStatusBefore()).isEqualTo("VISIBLE");
        assertThat(hideLog.getReviewStatusAfter()).isEqualTo("HIDDEN");
        assertThat(hideLog.getReportStatusBefore()).isNull();
        assertThat(hideLog.getReportStatusAfter()).isNull();
        assertThat(hideLog.getReportId()).isNull();
        assertThat(hideLog.getTargetAuthorUserId()).isEqualTo(author.getId());
        assertThat(hideLog.getActorUserId()).isEqualTo(admin.getId());
        assertThat(hideLog.getReason()).isEqualTo("Policy violation");

        // Verify Review, Media, Reply, Report are preserved
        assertThat(productReviewRepository.findById(review.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewStatus.HIDDEN);
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT_REVIEW,
            review.getId()
        )).hasSize(1);
        assertThat(reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.PRODUCT, review.getId())).isPresent();
        assertThat(reviewReportRepository.findById(pendingReport.getId())).isPresent();

        // HIDE while already HIDDEN -> no-op, no duplicate log
        ReviewModerationLogResponse hideNoOp = reviewModerationService.hideReview(
            admin.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            "Already hidden"
        );
        assertThat(hideNoOp).isNull();
        assertThat(moderationLogRepository.findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(
            ReviewType.PRODUCT,
            review.getId()
        )).hasSize(1);

        // UNHIDE while HIDDEN -> transitions to VISIBLE and logs review status pair only
        ReviewModerationLogResponse unhideLog = reviewModerationService.unhideReview(
            admin.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            "Reviewed and restored"
        );
        assertThat(unhideLog).isNotNull();
        assertThat(unhideLog.getAction()).isEqualTo(ReviewModerationAction.UNHIDE);
        assertThat(unhideLog.getReviewStatusBefore()).isEqualTo("HIDDEN");
        assertThat(unhideLog.getReviewStatusAfter()).isEqualTo("VISIBLE");
        assertThat(unhideLog.getReportStatusBefore()).isNull();
        assertThat(unhideLog.getReportStatusAfter()).isNull();
        assertThat(productReviewRepository.findById(review.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewStatus.VISIBLE);
    }

    @Test
    void resolveReportAndHide_andDismissReport_logExactFourStatusFields_forVisibleAndAlreadyHiddenReviews() {
        User author = createUser("author", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User reporter1 = createUser("reporter1", "CUSTOMER");
        User reporter2 = createUser("reporter2", "CUSTOMER");
        User reporter3 = createUser("reporter3", "CUSTOMER");
        User admin = createUser("admin", "ADMIN");

        StoreReview storeReview = createStoreReview(author, seller);

        ReviewReportResponse r1 = reviewReportService.createReport(
            reporter1.getId(),
            ReviewType.STORE,
            storeReview.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.OFFENSIVE).build()
        );
        ReviewReportResponse r2 = reviewReportService.createReport(
            reporter2.getId(),
            ReviewType.STORE,
            storeReview.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
        );
        ReviewReportResponse r3 = reviewReportService.createReport(
            reporter3.getId(),
            ReviewType.STORE,
            storeReview.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.OTHER).build()
        );

        // 1) DISMISS_REPORT -> only report status pair filled, review status pair NULL
        ReviewReportResponse dismissed = reviewModerationService.dismissReport(
            admin.getId(),
            r1.getId(),
            "Not a violation"
        );
        assertThat(dismissed.getStatus()).isEqualTo(ReviewReportStatus.DISMISSED);
        assertThat(dismissed.getHandledByUserId()).isEqualTo(admin.getId());
        assertThat(dismissed.getHandledAt()).isNotNull();
        assertThat(storeReviewRepository.findById(storeReview.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewStatus.VISIBLE);

        // 2) RESOLVE_REPORT_HIDE when Review is VISIBLE -> both pairs filled
        ReviewReportResponse resolvedFirst = reviewModerationService.resolveReportAndHideReview(
            admin.getId(),
            r2.getId(),
            "Confirmed offensive content"
        );
        assertThat(resolvedFirst.getStatus()).isEqualTo(ReviewReportStatus.RESOLVED_HIDDEN);
        assertThat(storeReviewRepository.findById(storeReview.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewStatus.HIDDEN);

        // 3) RESOLVE_REPORT_HIDE when Review is ALREADY HIDDEN -> report pair filled, review pair NULL
        ReviewReportResponse resolvedSecond = reviewModerationService.resolveReportAndHideReview(
            admin.getId(),
            r3.getId(),
            "Duplicate report after already hidden"
        );
        assertThat(resolvedSecond.getStatus()).isEqualTo(ReviewReportStatus.RESOLVED_HIDDEN);
        assertThat(storeReviewRepository.findById(storeReview.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewStatus.HIDDEN);

        List<ReviewModerationLog> logs = moderationLogRepository.findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(
            ReviewType.STORE,
            storeReview.getId()
        );
        assertThat(logs).hasSize(3);

        ReviewModerationLog logDismiss = logs.stream()
            .filter(l -> l.getReport().getId().equals(r1.getId()))
            .findFirst().orElseThrow();
        assertThat(logDismiss.getAction()).isEqualTo(ReviewModerationAction.DISMISS_REPORT);
        assertThat(logDismiss.getReviewStatusBefore()).isNull();
        assertThat(logDismiss.getReviewStatusAfter()).isNull();
        assertThat(logDismiss.getReportStatusBefore()).isEqualTo("PENDING");
        assertThat(logDismiss.getReportStatusAfter()).isEqualTo("DISMISSED");

        ReviewModerationLog logResolveVisible = logs.stream()
            .filter(l -> l.getReport().getId().equals(r2.getId()))
            .findFirst().orElseThrow();
        assertThat(logResolveVisible.getAction()).isEqualTo(ReviewModerationAction.RESOLVE_REPORT_HIDE);
        assertThat(logResolveVisible.getReviewStatusBefore()).isEqualTo("VISIBLE");
        assertThat(logResolveVisible.getReviewStatusAfter()).isEqualTo("HIDDEN");
        assertThat(logResolveVisible.getReportStatusBefore()).isEqualTo("PENDING");
        assertThat(logResolveVisible.getReportStatusAfter()).isEqualTo("RESOLVED_HIDDEN");

        ReviewModerationLog logResolveAlreadyHidden = logs.stream()
            .filter(l -> l.getReport().getId().equals(r3.getId()))
            .findFirst().orElseThrow();
        assertThat(logResolveAlreadyHidden.getAction()).isEqualTo(ReviewModerationAction.RESOLVE_REPORT_HIDE);
        assertThat(logResolveAlreadyHidden.getReviewStatusBefore()).isNull();
        assertThat(logResolveAlreadyHidden.getReviewStatusAfter()).isNull();
        assertThat(logResolveAlreadyHidden.getReportStatusBefore()).isEqualTo("PENDING");
        assertThat(logResolveAlreadyHidden.getReportStatusAfter()).isEqualTo("RESOLVED_HIDDEN");

        // Cannot re-handle terminal reports -> 409
        assertThatThrownBy(() -> reviewModerationService.dismissReport(admin.getId(), r2.getId(), "Retry"))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_REPORT_ALREADY_HANDLED")
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.CONFLICT);
        assertThatThrownBy(() -> reviewModerationService.resolveReportAndHideReview(admin.getId(), r1.getId(), "Retry"))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_REPORT_ALREADY_HANDLED")
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    void moderationAuthorization_missingTargets_andLogPreservedAfterHardDelete() {
        User author = createUser("author", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User noRoleUser = createUser("norole", null);
        User admin = createUser("admin", "ADMIN");
        ProductReview review = createProductReview(author, seller);

        ReviewReportResponse report = reviewReportService.createReport(
            seller.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.FAKE_REVIEW).build()
        );

        // Customer / Seller / no-role -> 403 ACCESS_DENIED
        for (User nonAdmin : List.of(author, seller, noRoleUser)) {
            assertThatThrownBy(() -> reviewModerationService.hideReview(
                nonAdmin.getId(),
                ReviewType.PRODUCT,
                review.getId(),
                "Unauthorized"
            ))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ACCESS_DENIED")
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

            assertThatThrownBy(() -> reviewModerationService.resolveReportAndHideReview(
                nonAdmin.getId(),
                report.getId(),
                "Unauthorized"
            ))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", "ACCESS_DENIED")
                .extracting(ex -> ((BusinessException) ex).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        // Unauthenticated -> 401
        assertThatThrownBy(() -> reviewModerationService.hideReview(null, ReviewType.PRODUCT, review.getId(), "x"))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.UNAUTHORIZED);

        // Missing review / report -> 404
        assertThatThrownBy(() -> reviewModerationService.hideReview(admin.getId(), ReviewType.PRODUCT, 99999999L, "x"))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_NOT_FOUND");
        assertThatThrownBy(() -> reviewModerationService.dismissReport(admin.getId(), 99999999L, "x"))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_REPORT_NOT_FOUND");

        // Resolve report, then Customer hard-deletes review -> moderation log preserved with report_id = NULL
        reviewModerationService.resolveReportAndHideReview(admin.getId(), report.getId(), "Hide before delete");
        productReviewService.deleteProductReview(author.getId(), review.getId());

        assertThat(productReviewRepository.findById(review.getId())).isEmpty();
        assertThat(reviewReportRepository.findById(report.getId())).isEmpty();

        List<ReviewModerationLog> preservedLogs = moderationLogRepository
            .findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(ReviewType.PRODUCT, review.getId());
        assertThat(preservedLogs).hasSize(1);
        ReviewModerationLog preserved = preservedLogs.get(0);
        assertThat(preserved.getReport()).isNull();
        assertThat(preserved.getAction()).isEqualTo(ReviewModerationAction.RESOLVE_REPORT_HIDE);
        assertThat(preserved.getTargetAuthorUser().getId()).isEqualTo(author.getId());
        assertThat(preserved.getReviewStatusBefore()).isEqualTo("VISIBLE");
        assertThat(preserved.getReviewStatusAfter()).isEqualTo("HIDDEN");
        assertThat(preserved.getReportStatusBefore()).isEqualTo("PENDING");
        assertThat(preserved.getReportStatusAfter()).isEqualTo("RESOLVED_HIDDEN");
        // Verify log stores metadata only (no review comment/rating snapshot fields exist or leaked into reason)
        assertThat(preserved.getReason()).isEqualTo("Hide before delete");
    }

    @Test
    void concurrentReportHandling_allowsOnlyOneAdmin_andRollbackRevertsReviewReportAndLog() throws Exception {
        User author = createUser("author", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User reporter = createUser("reporter", "CUSTOMER");
        User admin1 = createUser("admin1", "ADMIN");
        User admin2 = createUser("admin2", "ADMIN");

        StoreReview review = createStoreReview(author, seller);
        ReviewReportResponse report = reviewReportService.createReport(
            reporter.getId(),
            ReviewType.STORE,
            review.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.SPAM).build()
        );

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Throwable> admin1Task = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                reviewModerationService.resolveReportAndHideReview(admin1.getId(), report.getId(), "Admin 1 hide");
                return null;
            } catch (Throwable t) {
                return t;
            }
        };
        Callable<Throwable> admin2Task = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                reviewModerationService.dismissReport(admin2.getId(), report.getId(), "Admin 2 dismiss");
                return null;
            } catch (Throwable t) {
                return t;
            }
        };

        Future<Throwable> f1 = pool.submit(admin1Task);
        Future<Throwable> f2 = pool.submit(admin2Task);
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();

        Throwable r1 = f1.get(15, TimeUnit.SECONDS);
        Throwable r2 = f2.get(15, TimeUnit.SECONDS);
        pool.shutdown();

        long successCount = List.of(r1 == null, r2 == null).stream().filter(Boolean::booleanValue).count();
        assertThat(successCount).isEqualTo(1);
        Throwable failure = r1 != null ? r1 : r2;
        assertThat(failure)
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_REPORT_ALREADY_HANDLED");
        assertThat(moderationLogRepository.findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(
            ReviewType.STORE,
            review.getId()
        )).hasSize(1);

        // Transaction rollback test: review, report, and log must all roll back together
        StoreReview rollbackReview = createStoreReview(author, seller);
        ReviewReportResponse rollbackReport = reviewReportService.createReport(
            reporter.getId(),
            ReviewType.STORE,
            rollbackReview.getId(),
            ReviewReportRequest.builder().reasonCode(ReviewReportReason.OFFENSIVE).build()
        );

        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            reviewModerationService.resolveReportAndHideReview(
                admin1.getId(),
                rollbackReport.getId(),
                "Should roll back"
            );
            throw new IllegalStateException("Simulated rollback");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(storeReviewRepository.findById(rollbackReview.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewStatus.VISIBLE);
        assertThat(reviewReportRepository.findById(rollbackReport.getId()).orElseThrow().getStatus())
            .isEqualTo(ReviewReportStatus.PENDING);
        assertThat(moderationLogRepository.findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(
            ReviewType.STORE,
            rollbackReview.getId()
        )).isEmpty();
    }
}
