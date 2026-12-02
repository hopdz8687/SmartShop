package com.smartshop.modules.review;

import com.smartshop.common.exception.BusinessException;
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
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.returns.entity.ReturnReasonType;
import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.review.dto.StoreReviewRequest;
import com.smartshop.modules.review.dto.StoreReviewResponse;
import com.smartshop.modules.review.entity.ReviewModerationAction;
import com.smartshop.modules.review.entity.ReviewModerationLog;
import com.smartshop.modules.review.entity.ReviewReply;
import com.smartshop.modules.review.entity.ReviewReport;
import com.smartshop.modules.review.entity.ReviewReportReason;
import com.smartshop.modules.review.entity.ReviewReportStatus;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ReviewModerationLogRepository;
import com.smartshop.modules.review.repository.ReviewReplyRepository;
import com.smartshop.modules.review.repository.ReviewReportRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.review.service.StoreReviewService;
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
class StoreReviewServiceIntegrationTest {

    @Autowired private StoreReviewService storeReviewService;
    @Autowired private StoreReviewRepository storeReviewRepository;
    @Autowired private ReviewReplyRepository reviewReplyRepository;
    @Autowired private ReviewReportRepository reviewReportRepository;
    @Autowired private ReviewModerationLogRepository moderationLogRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private SellerOrderRepository sellerOrderRepository;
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

    private SellerOrder createSellerOrder(User customer, User seller, SellerOrderStatus status) {
        Store store = storeRepository.findByUserId(seller.getId())
            .orElseGet(() -> storeRepository.saveAndFlush(Store.builder()
                .user(seller)
                .storeName("Store " + UUID.randomUUID())
                .slug("store-" + UUID.randomUUID())
                .status(StoreStatus.ACTIVE)
                .build()));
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
        return sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(order)
            .store(store)
            .sellerOrderCode("SORD-" + UUID.randomUUID().toString().substring(0, 12))
            .subtotal(new BigDecimal("100000.00"))
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(new BigDecimal("100000.00"))
            .status(status)
            .build());
    }

    private ReturnRequest createReturnRequest(SellerOrder sellerOrder, User customer, ReturnRequestStatus status) {
        return returnRequestRepository.saveAndFlush(ReturnRequest.builder()
            .returnCode("RET-" + UUID.randomUUID().toString().substring(0, 12))
            .sellerOrder(sellerOrder)
            .customer(customer)
            .store(sellerOrder.getStore())
            .reasonType(ReturnReasonType.DEFECTIVE)
            .reasonDetail("Defective order")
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
            .storageKey("public/store-review/" + UUID.randomUUID() + (mediaType == MediaType.VIDEO ? ".mp4" : ".jpg"))
            .originalFilename(mediaType == MediaType.VIDEO ? "clip.mp4" : "photo.jpg")
            .mimeType(mediaType == MediaType.VIDEO ? "video/mp4" : "image/jpeg")
            .sizeBytes(2048L)
            .snapshotProtected(false)
            .expiresAt(LocalDateTime.now().plusHours(12))
            .build());
    }

    @Test
    void createStoreReview_validWithMedia_succeedsAndAttachesToCorrectStore() {
        User customer = createUser("scust");
        User seller = createUser("sseller");
        SellerOrder sellerOrder = createSellerOrder(customer, seller, SellerOrderStatus.DELIVERED);
        MediaFile img = createPendingMedia(customer, MediaPurpose.STORE_REVIEW, MediaType.IMAGE);
        MediaFile vid = createPendingMedia(customer, MediaPurpose.STORE_REVIEW, MediaType.VIDEO);

        StoreReviewResponse res = storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder()
                .sellerOrderId(sellerOrder.getId())
                .rating(5)
                .comment("  Friendly shop!  ")
                .mediaIds(List.of(img.getId(), vid.getId()))
                .build()
        );

        assertThat(res.getId()).isNotNull();
        assertThat(res.getStoreId()).isEqualTo(sellerOrder.getStore().getId());
        assertThat(res.getSellerOrderId()).isEqualTo(sellerOrder.getId());
        assertThat(res.getStatus()).isEqualTo(ReviewStatus.VISIBLE);
        assertThat(res.getEdited()).isFalse();
        assertThat(res.getComment()).isEqualTo("Friendly shop!");
        assertThat(res.getMedia()).hasSize(2);
        assertThat(mediaFileRepository.findById(img.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.ATTACHED);
    }

    @Test
    void createStoreReview_rejectsNonOwnerNonDeliveredInvalidInputReturnLocksAndDuplicate() {
        User customer = createUser("scust2");
        User other = createUser("sother2");
        User seller = createUser("sseller2");

        SellerOrder shippedOrder = createSellerOrder(customer, seller, SellerOrderStatus.SHIPPED);
        assertThatThrownBy(() -> storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder().sellerOrderId(shippedOrder.getId()).rating(5).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "INVALID_ORDER_STATE");

        SellerOrder deliveredOrder = createSellerOrder(customer, seller, SellerOrderStatus.DELIVERED);
        assertThatThrownBy(() -> storeReviewService.createStoreReview(
            other.getId(),
            StoreReviewRequest.builder().sellerOrderId(deliveredOrder.getId()).rating(5).build()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        // Invalid rating & comment length
        assertThatThrownBy(() -> storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder().sellerOrderId(deliveredOrder.getId()).rating(0).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "INVALID_RATING");

        assertThatThrownBy(() -> storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder()
                .sellerOrderId(deliveredOrder.getId())
                .rating(5)
                .comment("x".repeat(2001))
                .build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "COMMENT_TOO_LONG");

        // All locking ReturnRequest statuses
        ReturnRequest ret = createReturnRequest(deliveredOrder, customer, ReturnRequestStatus.REQUESTED);
        for (ReturnRequestStatus lockStatus : List.of(
            ReturnRequestStatus.REQUESTED,
            ReturnRequestStatus.APPROVED,
            ReturnRequestStatus.DISPUTED,
            ReturnRequestStatus.RETURN_SHIPPED,
            ReturnRequestStatus.RETURN_RECEIVED,
            ReturnRequestStatus.REFUNDED
        )) {
            ret.setStatus(lockStatus);
            returnRequestRepository.saveAndFlush(ret);
            assertThatThrownBy(() -> storeReviewService.createStoreReview(
                customer.getId(),
                StoreReviewRequest.builder().sellerOrderId(deliveredOrder.getId()).rating(5).build()
            ))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", "REVIEW_LOCKED_BY_RETURN");
        }

        // REJECTED / CANCELLED do not lock
        ret.setStatus(ReturnRequestStatus.REJECTED);
        returnRequestRepository.saveAndFlush(ret);
        storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder().sellerOrderId(deliveredOrder.getId()).rating(4).build()
        );

        // Duplicate rejected
        assertThatThrownBy(() -> storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder().sellerOrderId(deliveredOrder.getId()).rating(5).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_ALREADY_EXISTS");
    }

    @Test
    void createStoreReview_mediaOwnershipPurposeLimitRollback_andConcurrentCreate() throws Exception {
        User customer = createUser("scust3");
        User other = createUser("sother3");
        User seller = createUser("sseller3");
        SellerOrder order = createSellerOrder(customer, seller, SellerOrderStatus.DELIVERED);

        // Foreign media -> 403 + rollback
        MediaFile foreignMedia = createPendingMedia(other, MediaPurpose.STORE_REVIEW, MediaType.IMAGE);
        assertThatThrownBy(() -> storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder()
                .sellerOrderId(order.getId())
                .rating(5)
                .mediaIds(List.of(foreignMedia.getId()))
                .build()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(storeReviewRepository.existsBySellerOrderId(order.getId())).isFalse();

        // Wrong purpose -> 400 + rollback
        MediaFile wrongPurpose = createPendingMedia(customer, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        assertThatThrownBy(() -> storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder()
                .sellerOrderId(order.getId())
                .rating(5)
                .mediaIds(List.of(wrongPurpose.getId()))
                .build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_PURPOSE_ENTITY_MISMATCH");
        assertThat(storeReviewRepository.existsBySellerOrderId(order.getId())).isFalse();

        // > 5 images -> rollback
        List<Long> sixImages = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            sixImages.add(createPendingMedia(customer, MediaPurpose.STORE_REVIEW, MediaType.IMAGE).getId());
        }
        assertThatThrownBy(() -> storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder().sellerOrderId(order.getId()).rating(5).mediaIds(sixImages).build()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "MEDIA_ATTACHMENT_LIMIT_EXCEEDED");
        assertThat(storeReviewRepository.existsBySellerOrderId(order.getId())).isFalse();

        // Concurrent create -> only 1 winner
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        Callable<Boolean> task = () -> {
            ready.countDown();
            start.await(5, TimeUnit.SECONDS);
            try {
                storeReviewService.createStoreReview(
                    customer.getId(),
                    StoreReviewRequest.builder().sellerOrderId(order.getId()).rating(5).comment("Race").build()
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
        assertThat(storeReviewRepository.existsBySellerOrderId(order.getId())).isTrue();
    }

    @Test
    void updateStoreReview_reconcilesMediaOrder_rollsBackInvalidMedia_andBlocksNonOwnerHiddenReturn() {
        User customer = createUser("scust4");
        User other = createUser("sother4");
        User seller = createUser("sseller4");
        SellerOrder order = createSellerOrder(customer, seller, SellerOrderStatus.DELIVERED);

        MediaFile m1 = createPendingMedia(customer, MediaPurpose.STORE_REVIEW, MediaType.IMAGE);
        MediaFile m2 = createPendingMedia(customer, MediaPurpose.STORE_REVIEW, MediaType.IMAGE);
        MediaFile m3 = createPendingMedia(customer, MediaPurpose.STORE_REVIEW, MediaType.IMAGE);

        StoreReviewResponse created = storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder()
                .sellerOrderId(order.getId())
                .rating(4)
                .comment("Initial")
                .mediaIds(List.of(m1.getId(), m2.getId()))
                .build()
        );

        // Reconcile media: remove m1, keep m2, add m3 first
        StoreReviewResponse updated = storeReviewService.updateStoreReview(
            customer.getId(),
            created.getId(),
            5,
            "Updated store review",
            List.of(m3.getId(), m2.getId())
        );
        assertThat(updated.getId()).isEqualTo(created.getId());
        assertThat(updated.getEdited()).isTrue();
        assertThat(updated.getEditedAt()).isNotNull();
        assertThat(updated.getRating()).isEqualTo(5);
        assertThat(updated.getMedia()).extracting(m -> m.getMediaId()).containsExactly(m3.getId(), m2.getId());
        assertThat(mediaFileRepository.findById(m1.getId()).orElseThrow().getStatus()).isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(m1.getId())).isTrue();

        // Invalid media on edit rolls back rating/comment change
        MediaFile foreignMedia = createPendingMedia(other, MediaPurpose.STORE_REVIEW, MediaType.IMAGE);
        assertThatThrownBy(() -> storeReviewService.updateStoreReview(
            customer.getId(), created.getId(), 1, "Should rollback", List.of(foreignMedia.getId())
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);
        StoreReview persisted = storeReviewRepository.findById(created.getId()).orElseThrow();
        assertThat(persisted.getRating()).isEqualTo(5);
        assertThat(persisted.getComment()).isEqualTo("Updated store review");

        // Non-owner blocked
        assertThatThrownBy(() -> storeReviewService.updateStoreReview(
            other.getId(), created.getId(), 2, "Hack", List.of()
        ))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        // Active ReturnRequest blocks EDIT
        ReturnRequest ret = createReturnRequest(order, customer, ReturnRequestStatus.RETURN_SHIPPED);
        assertThatThrownBy(() -> storeReviewService.updateStoreReview(
            customer.getId(), created.getId(), 2, "Return active", List.of()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_LOCKED_BY_RETURN");

        ret.setStatus(ReturnRequestStatus.CANCELLED);
        returnRequestRepository.saveAndFlush(ret);

        // HIDDEN blocks EDIT
        persisted.setStatus(ReviewStatus.HIDDEN);
        storeReviewRepository.saveAndFlush(persisted);
        assertThatThrownBy(() -> storeReviewService.updateStoreReview(
            customer.getId(), created.getId(), 2, "Edit hidden", List.of()
        ))
            .isInstanceOf(BusinessException.class)
            .hasFieldOrPropertyWithValue("errorCode", "REVIEW_HIDDEN");
    }

    @Test
    void deleteStoreReview_hardDeletesVisibleAndHidden_allowedDuringReturn_preservesLogsAndAllowsRereview() {
        User customer = createUser("scust5");
        User other = createUser("sother5");
        User reporter = createUser("srep5");
        User admin = createUser("sadm5");
        User seller = createUser("sseller5");
        SellerOrder order = createSellerOrder(customer, seller, SellerOrderStatus.DELIVERED);

        // 1. Delete VISIBLE review -> then re-review allowed
        StoreReviewResponse first = storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder().sellerOrderId(order.getId()).rating(4).comment("First").build()
        );
        // Non-owner cannot delete
        assertThatThrownBy(() -> storeReviewService.deleteStoreReview(other.getId(), first.getId()))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus())
            .isEqualTo(HttpStatus.FORBIDDEN);

        storeReviewService.deleteStoreReview(customer.getId(), first.getId());
        assertThat(storeReviewRepository.findById(first.getId())).isEmpty();

        // 2. Re-create after hard delete, attach media/reply/report/log, hide & REFUNDED -> delete succeeds
        MediaFile img = createPendingMedia(customer, MediaPurpose.STORE_REVIEW, MediaType.IMAGE);
        StoreReviewResponse second = storeReviewService.createStoreReview(
            customer.getId(),
            StoreReviewRequest.builder()
                .sellerOrderId(order.getId())
                .rating(2)
                .comment("Second")
                .mediaIds(List.of(img.getId()))
                .build()
        );
        reviewReplyRepository.saveAndFlush(ReviewReply.builder()
            .reviewType(ReviewType.STORE)
            .reviewId(second.getId())
            .store(order.getStore())
            .sellerUser(seller)
            .replyText("Apologies")
            .build());
        ReviewReport report = reviewReportRepository.saveAndFlush(ReviewReport.builder()
            .reviewType(ReviewType.STORE)
            .reviewId(second.getId())
            .reporterUser(reporter)
            .reasonCode(ReviewReportReason.SPAM)
            .status(ReviewReportStatus.RESOLVED_HIDDEN)
            .handledByUser(admin)
            .build());
        ReviewModerationLog log = moderationLogRepository.saveAndFlush(ReviewModerationLog.builder()
            .reviewType(ReviewType.STORE)
            .reviewId(second.getId())
            .targetAuthorUser(customer)
            .report(report)
            .actorUser(admin)
            .action(ReviewModerationAction.RESOLVE_REPORT_HIDE)
            .reviewStatusBefore("VISIBLE")
            .reviewStatusAfter("HIDDEN")
            .reportStatusBefore("PENDING")
            .reportStatusAfter("RESOLVED_HIDDEN")
            .build());

        StoreReview entity = storeReviewRepository.findById(second.getId()).orElseThrow();
        entity.setStatus(ReviewStatus.HIDDEN);
        storeReviewRepository.saveAndFlush(entity);

        createReturnRequest(order, customer, ReturnRequestStatus.REFUNDED);

        storeReviewService.deleteStoreReview(customer.getId(), second.getId());

        assertThat(storeReviewRepository.findById(second.getId())).isEmpty();
        assertThat(reviewReplyRepository.findByReviewTypeAndReviewId(ReviewType.STORE, second.getId())).isEmpty();
        assertThat(reviewReportRepository.findById(report.getId())).isEmpty();

        ReviewModerationLog preserved = moderationLogRepository.findById(log.getId()).orElseThrow();
        assertThat(preserved.getReviewId()).isEqualTo(second.getId());
        assertThat(preserved.getReport()).isNull();

        assertThat(mediaLinkRepository.findByEntityTypeAndEntityIdOrderByDisplayOrderAscIdAsc(
            MediaEntityType.STORE_REVIEW, second.getId())).isEmpty();
        assertThat(mediaFileRepository.findById(img.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.PENDING_DELETE);
        assertThat(outboxRepository.existsByMediaId(img.getId())).isTrue();
    }
}
