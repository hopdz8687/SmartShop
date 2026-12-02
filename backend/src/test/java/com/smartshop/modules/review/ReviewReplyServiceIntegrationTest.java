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
import com.smartshop.modules.review.dto.ReviewReplyRequest;
import com.smartshop.modules.review.dto.ReviewReplyResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewModerationAction;
import com.smartshop.modules.review.entity.ReviewModerationLog;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.ReviewModerationLogRepository;
import com.smartshop.modules.review.repository.ReviewReplyRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.review.service.ReviewReplyService;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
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
class ReviewReplyServiceIntegrationTest {

    @Autowired private ReviewReplyService reviewReplyService;
    @Autowired private ReviewReplyRepository reviewReplyRepository;
    @Autowired private ProductReviewRepository productReviewRepository;
    @Autowired private StoreReviewRepository storeReviewRepository;
    @Autowired private ReviewModerationLogRepository moderationLogRepository;
    @Autowired private UserRepository userRepository;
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

    private User createUser(String prefix) {
        return userRepository.saveAndFlush(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@test.com")
            .passwordHash("hash")
            .fullName("User " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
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
            .user(customer)
            .product(item.getVariant().getProduct())
            .orderItem(item)
            .rating(5)
            .comment("Great product")
            .status(status)
            .build());
    }

    private StoreReview createStoreReview(User customer, SellerOrder sellerOrder, ReviewStatus status) {
        return storeReviewRepository.saveAndFlush(StoreReview.builder()
            .user(customer)
            .store(sellerOrder.getStore())
            .sellerOrder(sellerOrder)
            .rating(4)
            .comment("Good shop")
            .status(status)
            .build());
    }

    @Test
    void createReply_succeedsForProductAndStoreReviews_andValidatesOwnershipHiddenDuplicateAndInput() {
        User customer = createUser("rcust");
        User seller = createUser("rseller");
        User otherSeller = createUser("rother");
        OrderItem item = createDeliveredOrderItem(customer, seller);
        ProductReview productReview = createProductReview(customer, item, ReviewStatus.VISIBLE);
        StoreReview storeReview = createStoreReview(customer, item.getSellerOrder(), ReviewStatus.VISIBLE);

        // Create for PRODUCT review
        ReviewReplyResponse prodReply = reviewReplyService.createReply(
            seller.getId(),
            ReviewType.PRODUCT,
            productReview.getId(),
            ReviewReplyRequest.builder().replyText("  Thank you for buying!  ").build()
        );
        assertThat(prodReply.getId()).isNotNull();
        assertThat(prodReply.getReviewType()).isEqualTo(ReviewType.PRODUCT);
        assertThat(prodReply.getReplyText()).isEqualTo("Thank you for buying!");
        assertThat(prodReply.getCreatedAt()).isNotNull();
        assertThat(prodReply.getUpdatedAt()).isNotNull();

        // Create for STORE review
        ReviewReplyResponse storeReply = reviewReplyService.createReply(
            seller.getId(),
            ReviewType.STORE,
            storeReview.getId(),
            ReviewReplyRequest.builder().replyText("Welcome back!").build()
        );
        assertThat(storeReply.getReviewType()).isEqualTo(ReviewType.STORE);
        assertThat(storeReply.getStoreId()).isEqualTo(item.getSellerOrder().getStore().getId());

        // Duplicate rejected with 409, existing reply unchanged
        assertThatThrownBy(() -> reviewReplyService.createReply(
            seller.getId(),
            ReviewType.PRODUCT,
            productReview.getId(),
            ReviewReplyRequest.builder().replyText("Overwrite attempt").build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_REPLY_ALREADY_EXISTS");
        assertThat(reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.PRODUCT, productReview.getId())
            .orElseThrow().getReplyText()).isEqualTo("Thank you for buying!");

        // Cross-seller rejected with 403
        OrderItem item2 = createDeliveredOrderItem(customer, seller);
        ProductReview review2 = createProductReview(customer, item2, ReviewStatus.VISIBLE);
        assertThatThrownBy(() -> reviewReplyService.createReply(
            otherSeller.getId(),
            ReviewType.PRODUCT,
            review2.getId(),
            ReviewReplyRequest.builder().replyText("Not my store").build()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        // Non-existent review -> 404
        assertThatThrownBy(() -> reviewReplyService.createReply(
            seller.getId(),
            ReviewType.PRODUCT,
            999999L,
            ReviewReplyRequest.builder().replyText("Missing").build()
        ))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_NOT_FOUND");

        // Blank & >2000 rejected with 400
        assertThatThrownBy(() -> reviewReplyService.createReply(
            seller.getId(),
            ReviewType.PRODUCT,
            review2.getId(),
            ReviewReplyRequest.builder().replyText("   ").build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REPLY_TEXT_REQUIRED");

        assertThatThrownBy(() -> reviewReplyService.createReply(
            seller.getId(),
            ReviewType.PRODUCT,
            review2.getId(),
            ReviewReplyRequest.builder().replyText("a".repeat(2001)).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REPLY_TEXT_TOO_LONG");

        // HIDDEN review blocked -> 409
        review2.setStatus(ReviewStatus.HIDDEN);
        productReviewRepository.saveAndFlush(review2);
        assertThatThrownBy(() -> reviewReplyService.createReply(
            seller.getId(),
            ReviewType.PRODUCT,
            review2.getId(),
            ReviewReplyRequest.builder().replyText("Reply on hidden").build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_HIDDEN");
    }

    @Test
    void concurrentCreateReply_allowsOnlyOneWinner() throws Exception {
        User customer = createUser("rconc-c");
        User seller = createUser("rconc-s");
        OrderItem item = createDeliveredOrderItem(customer, seller);
        ProductReview review = createProductReview(customer, item, ReviewStatus.VISIBLE);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        Callable<Boolean> task = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                reviewReplyService.createReply(
                    seller.getId(),
                    ReviewType.PRODUCT,
                    review.getId(),
                    ReviewReplyRequest.builder().replyText("Concurrent reply").build()
                );
                return true;
            } catch (BusinessException ex) {
                if ("REVIEW_REPLY_ALREADY_EXISTS".equals(ex.getErrorCode())) {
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
        assertThat(reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.PRODUCT, review.getId())).isPresent();
    }

    @Test
    void updateReply_allowsUnlimitedEdits_preservesCreatedAt_andBlocksOtherSellerHiddenAndMissing() throws Exception {
        User customer = createUser("redit-c");
        User seller = createUser("redit-s");
        User otherSeller = createUser("redit-o");
        OrderItem item = createDeliveredOrderItem(customer, seller);
        ProductReview review = createProductReview(customer, item, ReviewStatus.VISIBLE);

        // Missing reply -> 404
        assertThatThrownBy(() -> reviewReplyService.updateReply(
            seller.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReplyRequest.builder().replyText("No reply yet").build()
        ))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_REPLY_NOT_FOUND");

        ReviewReplyResponse created = reviewReplyService.createReply(
            seller.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReplyRequest.builder().replyText("First reply").build()
        );
        Thread.sleep(15);

        ReviewReplyResponse edit1 = reviewReplyService.updateReply(
            seller.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReplyRequest.builder().replyText("Second reply").build()
        );
        Thread.sleep(15);

        ReviewReplyResponse edit2 = reviewReplyService.updateReply(
            seller.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReplyRequest.builder().replyText("Third reply").build()
        );

        assertThat(edit2.getId()).isEqualTo(created.getId());
        assertThat(edit2.getReplyText()).isEqualTo("Third reply");
        assertThat(edit2.getCreatedAt().truncatedTo(ChronoUnit.SECONDS))
            .isEqualTo(created.getCreatedAt().truncatedTo(ChronoUnit.SECONDS));
        assertThat(edit2.getUpdatedAt()).isAfterOrEqualTo(edit1.getUpdatedAt().truncatedTo(ChronoUnit.SECONDS));

        // Customer rating & comment remain untouched
        ProductReview refreshed = productReviewRepository.findById(review.getId()).orElseThrow();
        assertThat(refreshed.getRating()).isEqualTo(5);
        assertThat(refreshed.getComment()).isEqualTo("Great product");

        // Other seller -> 403
        assertThatThrownBy(() -> reviewReplyService.updateReply(
            otherSeller.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReplyRequest.builder().replyText("Hack").build()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        // Invalid text -> 400
        assertThatThrownBy(() -> reviewReplyService.updateReply(
            seller.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReplyRequest.builder().replyText(" ").build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REPLY_TEXT_REQUIRED");

        // HIDDEN review blocks EDIT -> 409
        refreshed.setStatus(ReviewStatus.HIDDEN);
        productReviewRepository.saveAndFlush(refreshed);
        assertThatThrownBy(() -> reviewReplyService.updateReply(
            seller.getId(),
            ReviewType.PRODUCT,
            review.getId(),
            ReviewReplyRequest.builder().replyText("Edit on hidden").build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_HIDDEN");
    }

    @Test
    void deleteReply_succeedsForVisibleAndHidden_preservesReviewMediaAndLogs_andHandlesMissingOrCrossSeller() {
        User customer = createUser("rdel-c");
        User seller = createUser("rdel-s");
        User otherSeller = createUser("rdel-o");
        User admin = createUser("rdel-a");
        OrderItem item = createDeliveredOrderItem(customer, seller);

        // 1. Delete on VISIBLE review
        ProductReview visibleReview = createProductReview(customer, item, ReviewStatus.VISIBLE);
        MediaFile media = mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(customer)
            .purpose(MediaPurpose.PRODUCT_REVIEW)
            .mediaType(MediaType.IMAGE)
            .visibility(MediaVisibility.PUBLIC)
            .status(MediaStatus.PENDING_ATTACH)
            .storageKey("public/reply-test/" + UUID.randomUUID() + ".jpg")
            .originalFilename("img.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .snapshotProtected(false)
            .expiresAt(LocalDateTime.now().plusHours(12))
            .build());
        mediaLinkService.attachMedia(customer.getId(), MediaEntityType.PRODUCT_REVIEW, visibleReview.getId(),
            List.of(new MediaAttachItem(media.getId(), 0)));

        reviewReplyService.createReply(
            seller.getId(),
            ReviewType.PRODUCT,
            visibleReview.getId(),
            ReviewReplyRequest.builder().replyText("Visible reply").build()
        );

        // Cross-seller delete blocked -> 403
        assertThatThrownBy(() -> reviewReplyService.deleteReply(otherSeller.getId(), ReviewType.PRODUCT, visibleReview.getId()))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        reviewReplyService.deleteReply(seller.getId(), ReviewType.PRODUCT, visibleReview.getId());
        assertThat(reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.PRODUCT, visibleReview.getId())).isEmpty();
        assertThat(productReviewRepository.findById(visibleReview.getId())).isPresent();
        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.PRODUCT_REVIEW, visibleReview.getId())).hasSize(1);

        // Delete again -> 404
        assertThatThrownBy(() -> reviewReplyService.deleteReply(seller.getId(), ReviewType.PRODUCT, visibleReview.getId()))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_REPLY_NOT_FOUND");

        // 2. Delete on HIDDEN review succeeds and preserves ModerationLog
        StoreReview hiddenStoreReview = createStoreReview(customer, item.getSellerOrder(), ReviewStatus.VISIBLE);
        reviewReplyService.createReply(
            seller.getId(),
            ReviewType.STORE,
            hiddenStoreReview.getId(),
            ReviewReplyRequest.builder().replyText("Reply before hidden").build()
        );
        hiddenStoreReview.setStatus(ReviewStatus.HIDDEN);
        storeReviewRepository.saveAndFlush(hiddenStoreReview);
        ReviewModerationLog modLog = moderationLogRepository.saveAndFlush(ReviewModerationLog.builder()
            .reviewType(ReviewType.STORE)
            .reviewId(hiddenStoreReview.getId())
            .targetAuthorUser(customer)
            .actorUser(admin)
            .action(ReviewModerationAction.HIDE)
            .reviewStatusBefore("VISIBLE")
            .reviewStatusAfter("HIDDEN")
            .reason("Hidden by admin")
            .build());

        reviewReplyService.deleteReply(seller.getId(), ReviewType.STORE, hiddenStoreReview.getId());
        assertThat(reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.STORE, hiddenStoreReview.getId())).isEmpty();
        assertThat(storeReviewRepository.findById(hiddenStoreReview.getId())).isPresent();
        assertThat(moderationLogRepository.findById(modLog.getId())).isPresent();
    }
}
