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
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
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
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewModerationAction;
import com.smartshop.modules.review.entity.ReviewModerationLog;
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
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class ReviewPersistenceAndMediaIntegrationTest {

    @Autowired private EntityManager entityManager;
    @Autowired private UserRepository userRepository;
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
    @Autowired private ReviewReportRepository reviewReportRepository;
    @Autowired private ReviewModerationLogRepository moderationLogRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkRepository mediaLinkRepository;
    @Autowired private MediaDeleteOutboxRepository outboxRepository;
    @Autowired private MediaLinkService mediaLinkService;

    private User createUser(String prefix) {
        return userRepository.saveAndFlush(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@test.com")
            .passwordHash("hash")
            .fullName("User " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
    }

    private OrderItem createDeliveredOrderItem(User customer, User seller, User[] outSeller) {
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("Store " + UUID.randomUUID())
            .slug("store-" + UUID.randomUUID())
            .status(StoreStatus.ACTIVE)
            .build());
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
        if (outSeller != null && outSeller.length > 0) {
            outSeller[0] = seller;
        }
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
    void entitiesRepositoriesAndNullableModerationLog_mapCleanlyToSchemaV7AndV8() {
        User customer = createUser("cust");
        User seller = createUser("seller");
        User admin = createUser("admin");
        OrderItem orderItem = createDeliveredOrderItem(customer, seller, null);
        SellerOrder sellerOrder = orderItem.getSellerOrder();

        // Verify OrderItemRepository.findWithOrderContextById
        OrderItem loadedItem = orderItemRepository.findWithOrderContextById(orderItem.getId()).orElseThrow();
        assertThat(loadedItem.getSellerOrder().getOrder().getUser().getId()).isEqualTo(customer.getId());
        assertThat(loadedItem.getVariant().getProduct().getId()).isEqualTo(orderItem.getVariant().getProduct().getId());

        // ProductReview + lock + batch lookup
        ProductReview productReview = productReviewRepository.saveAndFlush(ProductReview.builder()
            .user(customer)
            .product(orderItem.getVariant().getProduct())
            .orderItem(orderItem)
            .rating(5)
            .comment("Great quality")
            .status(ReviewStatus.VISIBLE)
            .build());
        assertThat(productReviewRepository.existsByOrderItemId(orderItem.getId())).isTrue();
        assertThat(productReviewRepository.lockByIdForUpdate(productReview.getId())).isPresent();
        assertThat(productReviewRepository.findByOrderItemIdIn(List.of(orderItem.getId()))).hasSize(1);

        // StoreReview + lock + batch lookup
        StoreReview storeReview = storeReviewRepository.saveAndFlush(StoreReview.builder()
            .user(customer)
            .store(sellerOrder.getStore())
            .sellerOrder(sellerOrder)
            .rating(4)
            .comment("Fast shipping")
            .status(ReviewStatus.VISIBLE)
            .build());
        assertThat(storeReviewRepository.existsBySellerOrderId(sellerOrder.getId())).isTrue();
        assertThat(storeReviewRepository.lockByIdForUpdate(storeReview.getId())).isPresent();
        assertThat(storeReviewRepository.findBySellerOrderIdIn(List.of(sellerOrder.getId()))).hasSize(1);

        // ReviewReply
        ReviewReply reply = reviewReplyRepository.saveAndFlush(ReviewReply.builder()
            .reviewType(ReviewType.PRODUCT)
            .reviewId(productReview.getId())
            .store(sellerOrder.getStore())
            .sellerUser(seller)
            .replyText("Thank you!")
            .build());
        assertThat(reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.PRODUCT, productReview.getId())).isPresent();

        // ReviewReport
        User reporter = createUser("reporter");
        ReviewReport report = reviewReportRepository.saveAndFlush(ReviewReport.builder()
            .reviewType(ReviewType.PRODUCT)
            .reviewId(productReview.getId())
            .reporterUser(reporter)
            .reasonCode(ReviewReportReason.SPAM)
            .reasonDetail("Looks like spam")
            .status(ReviewReportStatus.PENDING)
            .build());
        assertThat(reviewReportRepository.lockByIdForUpdate(report.getId())).isPresent();
        assertThat(reviewReportRepository.existsByReviewTypeAndReviewIdAndReporterUserId(
            ReviewType.PRODUCT, productReview.getId(), reporter.getId())).isTrue();

        // ReviewModerationLog with nullable reviewStatusBefore & reviewStatusAfter (V8)
        ReviewModerationLog log = moderationLogRepository.saveAndFlush(ReviewModerationLog.builder()
            .reviewType(ReviewType.PRODUCT)
            .reviewId(productReview.getId())
            .targetAuthorUser(customer)
            .report(report)
            .actorUser(admin)
            .action(ReviewModerationAction.DISMISS_REPORT)
            .reviewStatusBefore(null)
            .reviewStatusAfter(null)
            .reportStatusBefore("PENDING")
            .reportStatusAfter("DISMISSED")
            .reason("Not a violation")
            .build());

        // Delete report -> ON DELETE SET NULL preserves moderation log with report = null
        reviewReportRepository.deleteByReviewTypeAndReviewId(ReviewType.PRODUCT, productReview.getId());
        entityManager.clear();

        ReviewModerationLog persistedLog = moderationLogRepository.findById(log.getId()).orElseThrow();
        assertThat(persistedLog.getReviewStatusBefore()).isNull();
        assertThat(persistedLog.getReviewStatusAfter()).isNull();
        assertThat(persistedLog.getReportStatusBefore()).isEqualTo("PENDING");
        assertThat(persistedLog.getReportStatusAfter()).isEqualTo("DISMISSED");
        assertThat(persistedLog.getReport()).isNull();
        assertThat(persistedLog.getTargetAuthorUser().getId()).isEqualTo(customer.getId());

        // Delete reply works cleanly
        int deletedReplies = reviewReplyRepository.deleteByReviewTypeAndReviewId(ReviewType.PRODUCT, productReview.getId());
        assertThat(deletedReplies).isEqualTo(1);
        assertThat(reply.getId()).isNotNull();
    }

    @Test
    void mediaLinkService_supportsProductAndStoreReviewAttachDetachAndOwnership() {
        User customer = createUser("cust-media");
        User otherUser = createUser("other-media");
        User seller = createUser("seller-media");
        OrderItem orderItem = createDeliveredOrderItem(customer, seller, null);
        SellerOrder sellerOrder = orderItem.getSellerOrder();

        ProductReview productReview = productReviewRepository.saveAndFlush(ProductReview.builder()
            .user(customer)
            .product(orderItem.getVariant().getProduct())
            .orderItem(orderItem)
            .rating(5)
            .build());
        StoreReview storeReview = storeReviewRepository.saveAndFlush(StoreReview.builder()
            .user(customer)
            .store(sellerOrder.getStore())
            .sellerOrder(sellerOrder)
            .rating(5)
            .build());

        MediaFile prodImg = createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        MediaFile storeVid = createPendingMedia(customer, MediaPurpose.STORE_REVIEW, MediaType.VIDEO);
        MediaFile otherUserImg = createPendingMedia(otherUser, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);

        // Attach to ProductReview & StoreReview
        mediaLinkService.attachMedia(customer.getId(), MediaEntityType.PRODUCT_REVIEW, productReview.getId(),
            List.of(new MediaAttachItem(prodImg.getId(), 0)));
        mediaLinkService.attachMedia(customer.getId(), MediaEntityType.STORE_REVIEW, storeReview.getId(),
            List.of(new MediaAttachItem(storeVid.getId(), 0)));

        assertThat(mediaFileRepository.findById(prodImg.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(mediaFileRepository.findById(storeVid.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT_REVIEW, productReview.getId())).hasSize(1);

        // Cross-user attach rejected with 403
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            otherUser.getId(), MediaEntityType.PRODUCT_REVIEW, productReview.getId(),
            List.of(new MediaAttachItem(otherUserImg.getId(), 0))))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        // Purpose mismatch rejected with 400
        MediaFile wrongPurpose = createPendingMedia(customer, MediaPurpose.STORE_REVIEW, MediaType.IMAGE);
        assertThatThrownBy(() -> mediaLinkService.attachMedia(
            customer.getId(), MediaEntityType.PRODUCT_REVIEW, productReview.getId(),
            List.of(new MediaAttachItem(wrongPurpose.getId(), 0))))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.BAD_REQUEST);

        // Detach transitions to PENDING_DELETE + MediaDeleteOutbox
        mediaLinkService.detachMedia(customer.getId(), MediaEntityType.PRODUCT_REVIEW, productReview.getId(),
            List.of(prodImg.getId()));
        assertThat(mediaFileRepository.findById(prodImg.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(prodImg.getId())).isTrue();
    }
}
