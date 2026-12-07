package com.smartshop.modules.review;

import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.review.dto.ProductReviewRequest;
import com.smartshop.modules.review.dto.ProductReviewResponse;
import com.smartshop.modules.review.dto.ReviewMediaResponse;
import com.smartshop.modules.review.dto.ReviewModerationLogResponse;
import com.smartshop.modules.review.dto.ReviewReplyRequest;
import com.smartshop.modules.review.dto.ReviewReplyResponse;
import com.smartshop.modules.review.dto.ReviewReportRequest;
import com.smartshop.modules.review.dto.ReviewReportResponse;
import com.smartshop.modules.review.dto.StoreReviewRequest;
import com.smartshop.modules.review.dto.StoreReviewResponse;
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
import com.smartshop.modules.review.mapper.ReviewMapper;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.user.entity.User;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewDtoAndMapperTest {

    private static Validator validator;
    private final ReviewMapper mapper = new ReviewMapper();

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void mapsProductReviewToResponse_andSetsEditedFromEditedAt() {
        User author = User.builder().id(10L).fullName("Nguyen Van A").avatarUrl("https://cdn/avatar.jpg").build();
        Product product = Product.builder().id(20L).name("Phone").build();
        OrderItem orderItem = OrderItem.builder().id(30L).variantDescription("Black / 128GB").build();
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 2, 10, 0);
        LocalDateTime editedAt = LocalDateTime.of(2026, 12, 2, 11, 0);

        ProductReview unedited = ProductReview.builder()
            .id(1L)
            .user(author)
            .product(product)
            .orderItem(orderItem)
            .rating(5)
            .comment("Great product")
            .status(ReviewStatus.VISIBLE)
            .editedAt(null)
            .createdAt(createdAt)
            .build();

        MediaFile mediaFile = MediaFile.builder()
            .id(50L)
            .mediaType(MediaType.IMAGE)
            .originalFilename("pic.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(1024L)
            .build();
        MediaLink link = MediaLink.builder().id(60L).media(mediaFile).displayOrder(0).build();
        ReviewMediaResponse mediaDto = mapper.toMediaResponse(link, "https://cdn/pic.jpg");
        ReviewReplyResponse replyDto = ReviewReplyResponse.builder()
            .id(70L)
            .reviewType(ReviewType.PRODUCT)
            .reviewId(1L)
            .storeId(5L)
            .storeName("Smart Store")
            .replyText("Thank you!")
            .build();

        ProductReviewResponse resUnedited = mapper.toProductReviewResponse(unedited, List.of(mediaDto), replyDto);
        assertThat(resUnedited.getId()).isEqualTo(1L);
        assertThat(resUnedited.getProductId()).isEqualTo(20L);
        assertThat(resUnedited.getOrderItemId()).isEqualTo(30L);
        assertThat(resUnedited.getAuthorUserId()).isEqualTo(10L);
        assertThat(resUnedited.getAuthorName()).isEqualTo("Nguyen Van A");
        assertThat(resUnedited.getAuthorAvatarUrl()).isEqualTo("https://cdn/avatar.jpg");
        assertThat(resUnedited.getVariantDescription()).isEqualTo("Black / 128GB");
        assertThat(resUnedited.getRating()).isEqualTo(5);
        assertThat(resUnedited.getStatus()).isEqualTo(ReviewStatus.VISIBLE);
        assertThat(resUnedited.getEdited()).isFalse();
        assertThat(resUnedited.getEditedAt()).isNull();
        assertThat(resUnedited.getMedia()).hasSize(1);
        assertThat(resUnedited.getMedia().get(0).getUrl()).isEqualTo("https://cdn/pic.jpg");
        assertThat(resUnedited.getSellerReply().getReplyText()).isEqualTo("Thank you!");

        unedited.setEditedAt(editedAt);
        ProductReviewResponse resEdited = mapper.toProductReviewResponse(unedited, null, null);
        assertThat(resEdited.getEdited()).isTrue();
        assertThat(resEdited.getEditedAt()).isEqualTo(editedAt);
        assertThat(resEdited.getMedia()).isEmpty();
    }

    @Test
    void mapsStoreReviewToResponse_andSetsEditedFromEditedAt() {
        User author = User.builder().id(11L).fullName("Tran Thi B").avatarUrl("https://cdn/b.jpg").build();
        Store store = Store.builder().id(21L).storeName("Tech Shop").build();
        SellerOrder sellerOrder = SellerOrder.builder().id(31L).build();
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 2, 12, 0);

        StoreReview review = StoreReview.builder()
            .id(2L)
            .user(author)
            .store(store)
            .sellerOrder(sellerOrder)
            .rating(4)
            .comment("Good service")
            .status(ReviewStatus.VISIBLE)
            .editedAt(createdAt.plusHours(1))
            .createdAt(createdAt)
            .build();

        StoreReviewResponse res = mapper.toStoreReviewResponse(review, List.of(), null);
        assertThat(res.getId()).isEqualTo(2L);
        assertThat(res.getStoreId()).isEqualTo(21L);
        assertThat(res.getSellerOrderId()).isEqualTo(31L);
        assertThat(res.getAuthorUserId()).isEqualTo(11L);
        assertThat(res.getAuthorName()).isEqualTo("Tran Thi B");
        assertThat(res.getRating()).isEqualTo(4);
        assertThat(res.getStatus()).isEqualTo(ReviewStatus.VISIBLE);
        assertThat(res.getEdited()).isTrue();
    }

    @Test
    void handlesNullAuthorSafelyForProductAndStoreReviews() {
        ProductReview productReview = ProductReview.builder()
            .id(101L)
            .product(Product.builder().id(20L).build())
            .orderItem(OrderItem.builder().id(30L).build())
            .user(null)
            .rating(5)
            .status(ReviewStatus.VISIBLE)
            .build();
        ProductReviewResponse productRes = mapper.toProductReviewResponse(productReview, null, null);
        assertThat(productRes.getAuthorUserId()).isNull();
        assertThat(productRes.getAuthorName()).isNull();
        assertThat(productRes.getAuthorAvatarUrl()).isNull();

        StoreReview storeReview = StoreReview.builder()
            .id(102L)
            .store(Store.builder().id(21L).build())
            .sellerOrder(SellerOrder.builder().id(31L).build())
            .user(null)
            .rating(5)
            .status(ReviewStatus.VISIBLE)
            .build();
        StoreReviewResponse storeRes = mapper.toStoreReviewResponse(storeReview, null, null);
        assertThat(storeRes.getAuthorUserId()).isNull();
        assertThat(storeRes.getAuthorName()).isNull();
        assertThat(storeRes.getAuthorAvatarUrl()).isNull();
    }

    @Test
    void mapsReplyReportAndNullableModerationLog() {
        Store store = Store.builder().id(5L).storeName("Smart Store").logoUrl("https://cdn/store-logo.png").build();
        ReviewReply reply = ReviewReply.builder()
            .id(100L)
            .reviewType(ReviewType.STORE)
            .reviewId(2L)
            .store(store)
            .replyText("Thanks for supporting us")
            .build();
        ReviewReplyResponse replyRes = mapper.toReplyResponse(reply);
        assertThat(replyRes.getReviewType()).isEqualTo(ReviewType.STORE);
        assertThat(replyRes.getStoreId()).isEqualTo(5L);
        assertThat(replyRes.getStoreName()).isEqualTo("Smart Store");
        assertThat(replyRes.getStoreLogoUrl()).isEqualTo("https://cdn/store-logo.png");

        User reporter = User.builder().id(15L).fullName("Reporter").build();
        User admin = User.builder().id(1L).fullName("Admin").build();
        ReviewReport report = ReviewReport.builder()
            .id(200L)
            .reviewType(ReviewType.PRODUCT)
            .reviewId(1L)
            .reporterUser(reporter)
            .reasonCode(ReviewReportReason.SPAM)
            .reasonDetail("Duplicate spam")
            .status(ReviewReportStatus.DISMISSED)
            .handledByUser(admin)
            .resolutionNote("Valid review")
            .build();
        ReviewReportResponse reportRes = mapper.toReportResponse(report);
        assertThat(reportRes.getReporterUserId()).isEqualTo(15L);
        assertThat(reportRes.getHandledByUserId()).isEqualTo(1L);
        assertThat(reportRes.getStatus()).isEqualTo(ReviewReportStatus.DISMISSED);

        ReviewModerationLog log = ReviewModerationLog.builder()
            .id(300L)
            .reviewType(ReviewType.PRODUCT)
            .reviewId(1L)
            .targetAuthorUser(User.builder().id(10L).build())
            .report(null)
            .actorUser(admin)
            .action(ReviewModerationAction.DISMISS_REPORT)
            .reviewStatusBefore(null)
            .reviewStatusAfter(null)
            .reportStatusBefore("PENDING")
            .reportStatusAfter("DISMISSED")
            .reason("Not a violation")
            .build();
        ReviewModerationLogResponse logRes = mapper.toModerationLogResponse(log);
        assertThat(logRes.getReportId()).isNull();
        assertThat(logRes.getReviewStatusBefore()).isNull();
        assertThat(logRes.getReviewStatusAfter()).isNull();
        assertThat(logRes.getReportStatusBefore()).isEqualTo("PENDING");
        assertThat(logRes.getReportStatusAfter()).isEqualTo("DISMISSED");
        assertThat(logRes.getAction()).isEqualTo(ReviewModerationAction.DISMISS_REPORT);
    }

    @Test
    void validatesRatingBoundsCommentReplyLengthAndMediaIdsLimit() {
        // Rating out of 1-5
        ProductReviewRequest lowRating = ProductReviewRequest.builder().orderItemId(1L).rating(0).build();
        ProductReviewRequest highRating = ProductReviewRequest.builder().orderItemId(1L).rating(6).build();
        assertThat(hasFieldError(lowRating, "rating")).isTrue();
        assertThat(hasFieldError(highRating, "rating")).isTrue();

        StoreReviewRequest storeHighRating = StoreReviewRequest.builder().sellerOrderId(1L).rating(6).build();
        assertThat(hasFieldError(storeHighRating, "rating")).isTrue();

        // Comment > 2000
        String tooLong2001 = "a".repeat(2001);
        ProductReviewRequest longComment = ProductReviewRequest.builder()
            .orderItemId(1L)
            .rating(5)
            .comment(tooLong2001)
            .build();
        assertThat(hasFieldError(longComment, "comment")).isTrue();

        // Reply blank or > 2000
        assertThat(hasFieldError(ReviewReplyRequest.builder().replyText("   ").build(), "replyText")).isTrue();
        assertThat(hasFieldError(ReviewReplyRequest.builder().replyText(tooLong2001).build(), "replyText")).isTrue();

        // Report reasonDetail > 1000
        ReviewReportRequest longReason = ReviewReportRequest.builder()
            .reasonCode(ReviewReportReason.OTHER)
            .reasonDetail("b".repeat(1001))
            .build();
        assertThat(hasFieldError(longReason, "reasonDetail")).isTrue();

        // mediaIds > 6 rejected, <= 6 accepted
        ProductReviewRequest sevenMedia = ProductReviewRequest.builder()
            .orderItemId(1L)
            .rating(5)
            .mediaIds(List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L))
            .build();
        assertThat(hasFieldError(sevenMedia, "mediaIds")).isTrue();

        ProductReviewRequest sixMedia = ProductReviewRequest.builder()
            .orderItemId(1L)
            .rating(5)
            .mediaIds(List.of(1L, 2L, 3L, 4L, 5L, 6L))
            .build();
        assertThat(validator.validate(sixMedia)).isEmpty();
    }

    private <T> boolean hasFieldError(T dto, String field) {
        Set<ConstraintViolation<T>> violations = validator.validate(dto);
        return violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals(field));
    }
}
