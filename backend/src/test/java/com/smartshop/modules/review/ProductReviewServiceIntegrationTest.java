package com.smartshop.modules.review;

import com.smartshop.common.exception.BusinessException;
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
import com.smartshop.modules.media.entity.MediaType;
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
import com.smartshop.modules.review.dto.ProductReviewRequest;
import com.smartshop.modules.review.dto.ProductReviewResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewModerationAction;
import com.smartshop.modules.review.entity.ReviewModerationLog;
import com.smartshop.modules.review.entity.ReviewReply;
import com.smartshop.modules.review.entity.ReviewReport;
import com.smartshop.modules.review.entity.ReviewReportReason;
import com.smartshop.modules.review.entity.ReviewReportStatus;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewModerationLogRepository;
import com.smartshop.modules.review.repository.ReviewReplyRepository;
import com.smartshop.modules.review.repository.ReviewReportRepository;
import com.smartshop.modules.review.service.ProductReviewService;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@SpringBootTest
class ProductReviewServiceIntegrationTest {

    @Autowired private ProductReviewService productReviewService;
    @Autowired private ProductReviewRepository productReviewRepository;
    @Autowired private ReviewReplyRepository reviewReplyRepository;
    @Autowired private ReviewReportRepository reviewReportRepository;
    @Autowired private ReviewModerationLogRepository moderationLogRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private SellerOrderRepository sellerOrderRepository;
    @Autowired private OrderItemRepository orderItemRepository;
    @Autowired private ReturnRequestRepository returnRequestRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;

    @MockitoBean
    private StorageProvider storageProvider;

    @BeforeEach
    void setUp() {
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0));
    }

    private User createUser(String prefix) {
        return userRepository.saveAndFlush(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@test.com")
            .passwordHash("hash")
            .fullName("User " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
    }

    private OrderItem createOrderItem(User customer, User seller, SellerOrderStatus status) {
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
            .variantName("Black")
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
            .orderStatus(status == SellerOrderStatus.DELIVERED ? OrderStatus.DELIVERED : OrderStatus.SHIPPED)
            .build());
        SellerOrder sellerOrder = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(order)
            .store(store)
            .sellerOrderCode("SORD-" + UUID.randomUUID().toString().substring(0, 12))
            .subtotal(new BigDecimal("100000.00"))
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(new BigDecimal("100000.00"))
            .status(status)
            .build());
        return orderItemRepository.saveAndFlush(OrderItem.builder()
            .sellerOrder(sellerOrder)
            .variant(variant)
            .productName(product.getName())
            .variantDescription("Black")
            .sku(variant.getSku())
            .unitPrice(variant.getPrice())
            .quantity(1)
            .subtotal(variant.getPrice())
            .build());
    }

    private ReturnRequest createReturnRequest(SellerOrder sellerOrder, User customer, ReturnRequestStatus status) {
        return returnRequestRepository.saveAndFlush(ReturnRequest.builder()
            .returnCode("RET-" + UUID.randomUUID().toString().substring(0, 12))
            .sellerOrder(sellerOrder)
            .customer(customer)
            .store(sellerOrder.getStore())
            .reasonType(ReturnReasonType.DEFECTIVE)
            .reasonDetail("Defective item")
            .refundAmount(new BigDecimal("100000.00"))
            .includeShippingFee(false)
            .status(status)
            .build());
    }

    private MediaFile createPendingMedia(User owner, MediaPurpose purpose, MediaType mediaType) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .purpose(purpose)
            .mediaType(mediaType)
            .visibility(MediaVisibility.PUBLIC)
            .status(MediaStatus.PENDING_ATTACH)
            .storageKey("public/review/" + UUID.randomUUID() + (mediaType == MediaType.VIDEO ? ".mp4" : ".jpg"))
            .originalFilename(mediaType == MediaType.VIDEO ? "clip.mp4" : "photo.jpg")
            .mimeType(mediaType == MediaType.VIDEO ? "video/mp4" : "image/jpeg")
            .sizeBytes(2048L)
            .snapshotProtected(false)
            .expiresAt(LocalDateTime.now().plusHours(12))
            .build());
    }

    @Test
    void createProductReview_validWithMedia_succeedsAndAttachesMedia() {
        User customer = createUser("cust");
        User seller = createUser("seller");
        OrderItem item = createOrderItem(customer, seller, SellerOrderStatus.DELIVERED);
        MediaFile img1 = createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        MediaFile vid1 = createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.VIDEO);

        ProductReviewResponse res = productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder()
                .orderItemId(item.getId())
                .rating(5)
                .comment("  Excellent quality!  ")
                .mediaIds(List.of(img1.getId(), vid1.getId()))
                .build()
        );

        assertThat(res.getId()).isNotNull();
        assertThat(res.getStatus()).isEqualTo(ReviewStatus.VISIBLE);
        assertThat(res.getEdited()).isFalse();
        assertThat(res.getComment()).isEqualTo("Excellent quality!");
        assertThat(res.getMedia()).hasSize(2);
        assertThat(res.getMedia().get(0).getMediaId()).isEqualTo(img1.getId());
        assertThat(res.getMedia().get(1).getMediaId()).isEqualTo(vid1.getId());
        assertThat(mediaFileRepository.findById(img1.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
    }

    @Test
    void createProductReview_rejectsNonOwnerNonDeliveredDuplicateAndLockedReturn() {
        User customer = createUser("cust2");
        User other = createUser("other2");
        User seller = createUser("seller2");

        // Non-delivered
        OrderItem shippedItem = createOrderItem(customer, seller, SellerOrderStatus.SHIPPED);
        assertThatThrownBy(() -> productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder().orderItemId(shippedItem.getId()).rating(5).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "INVALID_ORDER_STATE");

        // Cross-customer
        OrderItem deliveredItem = createOrderItem(customer, seller, SellerOrderStatus.DELIVERED);
        assertThatThrownBy(() -> productReviewService.createProductReview(
            other.getId(),
            ProductReviewRequest.builder().orderItemId(deliveredItem.getId()).rating(5).build()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        // ReturnRequest REQUESTED locks CREATE
        ReturnRequest ret = createReturnRequest(deliveredItem.getSellerOrder(), customer, ReturnRequestStatus.REQUESTED);
        assertThatThrownBy(() -> productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder().orderItemId(deliveredItem.getId()).rating(5).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_LOCKED_BY_RETURN");

        // ReturnRequest REFUNDED locks CREATE
        ret.setStatus(ReturnRequestStatus.REFUNDED);
        returnRequestRepository.saveAndFlush(ret);
        assertThatThrownBy(() -> productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder().orderItemId(deliveredItem.getId()).rating(5).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_LOCKED_BY_RETURN");

        // CANCELLED allows CREATE, then duplicate rejected
        ret.setStatus(ReturnRequestStatus.CANCELLED);
        returnRequestRepository.saveAndFlush(ret);
        productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder().orderItemId(deliveredItem.getId()).rating(4).build()
        );
        assertThatThrownBy(() -> productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder().orderItemId(deliveredItem.getId()).rating(5).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_ALREADY_EXISTS");
    }

    @Test
    void updateProductReview_reconcilesMediaDiffAndBlocksNonOwnerHiddenAndReturnLock() {
        User customer = createUser("cust3");
        User other = createUser("other3");
        User seller = createUser("seller3");
        OrderItem item = createOrderItem(customer, seller, SellerOrderStatus.DELIVERED);

        MediaFile m1 = createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        MediaFile m2 = createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        MediaFile m3 = createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);

        ProductReviewResponse created = productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder()
                .orderItemId(item.getId())
                .rating(4)
                .comment("Initial")
                .mediaIds(List.of(m1.getId(), m2.getId()))
                .build()
        );

        // Edit: drop m1, keep m2, add m3, put m3 first
        ProductReviewResponse updated = productReviewService.updateProductReview(
            customer.getId(),
            created.getId(),
            3,
            "Updated comment",
            List.of(m3.getId(), m2.getId())
        );
        assertThat(updated.getId()).isEqualTo(created.getId());
        assertThat(updated.getEdited()).isTrue();
        assertThat(updated.getEditedAt()).isNotNull();
        assertThat(updated.getRating()).isEqualTo(3);
        assertThat(updated.getMedia()).extracting(m -> m.getMediaId())
            .containsExactly(m3.getId(), m2.getId());
        assertThat(mediaFileRepository.findById(m1.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(m1.getId())).isTrue();

        // Cross-customer blocked
        assertThatThrownBy(() -> productReviewService.updateProductReview(
            other.getId(), created.getId(), 5, "Hack", List.of()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        // Active ReturnRequest blocks EDIT
        ReturnRequest ret = createReturnRequest(item.getSellerOrder(), customer, ReturnRequestStatus.APPROVED);
        assertThatThrownBy(() -> productReviewService.updateProductReview(
            customer.getId(), created.getId(), 5, "During return", List.of()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_LOCKED_BY_RETURN");

        ret.setStatus(ReturnRequestStatus.REJECTED);
        returnRequestRepository.saveAndFlush(ret);

        // HIDDEN review blocks EDIT
        ProductReview entity = productReviewRepository.findById(created.getId()).orElseThrow();
        entity.setStatus(ReviewStatus.HIDDEN);
        productReviewRepository.saveAndFlush(entity);

        assertThatThrownBy(() -> productReviewService.updateProductReview(
            customer.getId(), created.getId(), 5, "Edit hidden", List.of()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_HIDDEN");
    }

    @Test
    void deleteProductReview_hardDeletesHiddenDuringRefunded_preservesLogsAndAllowsRereview() {
        User customer = createUser("cust4");
        User reporter = createUser("rep4");
        User admin = createUser("adm4");
        User seller = createUser("seller4");
        OrderItem item = createOrderItem(customer, seller, SellerOrderStatus.DELIVERED);

        MediaFile m1 = createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        ProductReviewResponse created = productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder()
                .orderItemId(item.getId())
                .rating(2)
                .comment("To be deleted")
                .mediaIds(List.of(m1.getId()))
                .build()
        );

        // Attach reply, report, moderation log and hide review
        reviewReplyRepository.saveAndFlush(ReviewReply.builder()
            .reviewType(ReviewType.PRODUCT)
            .reviewId(created.getId())
            .store(item.getSellerOrder().getStore())
            .sellerUser(seller)
            .replyText("Sorry")
            .build());
        ReviewReport report = reviewReportRepository.saveAndFlush(ReviewReport.builder()
            .reviewType(ReviewType.PRODUCT)
            .reviewId(created.getId())
            .reporterUser(reporter)
            .reasonCode(ReviewReportReason.OFFENSIVE)
            .status(ReviewReportStatus.RESOLVED_HIDDEN)
            .handledByUser(admin)
            .build());
        ReviewModerationLog log = moderationLogRepository.saveAndFlush(ReviewModerationLog.builder()
            .reviewType(ReviewType.PRODUCT)
            .reviewId(created.getId())
            .targetAuthorUser(customer)
            .report(report)
            .actorUser(admin)
            .action(ReviewModerationAction.RESOLVE_REPORT_HIDE)
            .reviewStatusBefore("VISIBLE")
            .reviewStatusAfter("HIDDEN")
            .reportStatusBefore("PENDING")
            .reportStatusAfter("RESOLVED_HIDDEN")
            .build());
        ProductReview reviewEntity = productReviewRepository.findById(created.getId()).orElseThrow();
        reviewEntity.setStatus(ReviewStatus.HIDDEN);
        productReviewRepository.saveAndFlush(reviewEntity);

        // Even with ReturnRequest = REFUNDED, DELETE is allowed!
        ReturnRequest ret = createReturnRequest(item.getSellerOrder(), customer, ReturnRequestStatus.REFUNDED);

        productReviewService.deleteProductReview(customer.getId(), created.getId());

        assertThat(productReviewRepository.findById(created.getId())).isEmpty();
        assertThat(reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.PRODUCT, created.getId())).isEmpty();
        assertThat(reviewReportRepository.findById(report.getId())).isEmpty();

        // Moderation log preserved with report = null
        ReviewModerationLog preserved = moderationLogRepository.findById(log.getId()).orElseThrow();
        assertThat(preserved.getReviewId()).isEqualTo(created.getId());
        assertThat(preserved.getReport()).isNull();

        // Media detached -> PENDING_DELETE + outbox
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT_REVIEW, created.getId())).isEmpty();
        assertThat(mediaFileRepository.findById(m1.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(m1.getId())).isTrue();

        // Cancel return to simulate normal re-review eligibility after hard delete
        ret.setStatus(ReturnRequestStatus.CANCELLED);
        returnRequestRepository.saveAndFlush(ret);
        ProductReviewResponse rereview = productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder()
                .orderItemId(item.getId())
                .rating(5)
                .comment("New review after hard delete")
                .build()
        );
        assertThat(rereview.getId()).isNotEqualTo(created.getId());
        assertThat(rereview.getStatus()).isEqualTo(ReviewStatus.VISIBLE);
    }

    @Test
    void mediaFailuresOnCreate_rollbackProductReview_andLimitEnforced() {
        User customer = createUser("cust5");
        User other = createUser("other5");
        User seller = createUser("seller5");
        OrderItem item = createOrderItem(customer, seller, SellerOrderStatus.DELIVERED);

        // Foreign media -> 403 and rollback ProductReview
        MediaFile foreignMedia = createPendingMedia(other, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        assertThatThrownBy(() -> productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder()
                .orderItemId(item.getId())
                .rating(5)
                .mediaIds(List.of(foreignMedia.getId()))
                .build()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(productReviewRepository.existsByOrderItemId(item.getId())).isFalse();

        // 6 images (> 5 limit) -> 400 MEDIA_ATTACHMENT_LIMIT_EXCEEDED and rollback
        List<Long> sixImages = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            sixImages.add(createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE).getId());
        }
        assertThatThrownBy(() -> productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder()
                .orderItemId(item.getId())
                .rating(5)
                .mediaIds(sixImages)
                .build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_ATTACHMENT_LIMIT_EXCEEDED");
        assertThat(productReviewRepository.existsByOrderItemId(item.getId())).isFalse();

        // 2 videos (> 1 limit) -> 400 MEDIA_ATTACHMENT_LIMIT_EXCEEDED and rollback
        MediaFile v1 = createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.VIDEO);
        MediaFile v2 = createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.VIDEO);
        assertThatThrownBy(() -> productReviewService.createProductReview(
            customer.getId(),
            ProductReviewRequest.builder()
                .orderItemId(item.getId())
                .rating(5)
                .mediaIds(List.of(v1.getId(), v2.getId()))
                .build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_ATTACHMENT_LIMIT_EXCEEDED");
        assertThat(productReviewRepository.existsByOrderItemId(item.getId())).isFalse();
    }

    @Test
    void concurrentCreateProductReview_allowsOnlyOneWinner() throws Exception {
        User customer = createUser("cust-conc");
        User seller = createUser("seller-conc");
        OrderItem item = createOrderItem(customer, seller, SellerOrderStatus.DELIVERED);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Boolean> task = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                productReviewService.createProductReview(
                    customer.getId(),
                    ProductReviewRequest.builder()
                        .orderItemId(item.getId())
                        .rating(5)
                        .comment("Concurrent")
                        .build()
                );
                return true;
            } catch (BusinessException ex) {
                if ("REVIEW_ALREADY_EXISTS".equals(ex.getErrorCode())) {
                    return false;
                }
                throw ex;
            }
        };

        Future<Boolean> f1 = pool.submit(task);
        Future<Boolean> f2 = pool.submit(task);
        ready.await(5, TimeUnit.SECONDS);
        start.countDown();

        boolean r1 = f1.get(15, TimeUnit.SECONDS);
        boolean r2 = f2.get(15, TimeUnit.SECONDS);
        pool.shutdown();

        assertThat(r1 ^ r2).isTrue();
        assertThat(productReviewRepository.existsByOrderItemId(item.getId())).isTrue();
    }
}
