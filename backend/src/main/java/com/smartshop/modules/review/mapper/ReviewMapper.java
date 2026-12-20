package com.smartshop.modules.review.mapper;

import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.review.dto.ProductReviewResponse;
import com.smartshop.modules.review.dto.ReviewMediaResponse;
import com.smartshop.modules.review.dto.ReviewModerationLogResponse;
import com.smartshop.modules.review.dto.ReviewReplyResponse;
import com.smartshop.modules.review.dto.ReviewReportResponse;
import com.smartshop.modules.review.dto.StoreReviewResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewModerationLog;
import com.smartshop.modules.review.entity.ReviewReply;
import com.smartshop.modules.review.entity.ReviewReport;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.user.entity.User;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class ReviewMapper {

    public ProductReviewResponse toProductReviewResponse(
        ProductReview review,
        List<ReviewMediaResponse> media,
        ReviewReplyResponse sellerReply
    ) {
        if (review == null) {
            return null;
        }
        User author = review.getUser();
        OrderItem orderItem = review.getOrderItem();

        return ProductReviewResponse.builder()
            .id(review.getId())
            .productId(review.getProduct() != null ? review.getProduct().getId() : null)
            .orderItemId(orderItem != null ? orderItem.getId() : null)
            .authorUserId(author != null ? author.getId() : null)
            .authorName(author != null ? author.getFullName() : null)
            .authorAvatarUrl(author != null ? author.getAvatarUrl() : null)
            .variantDescription(orderItem != null ? orderItem.getVariantDescription() : null)
            .rating(review.getRating())
            .comment(review.getComment())
            .status(review.getStatus())
            .edited(review.getEditedAt() != null)
            .editedAt(review.getEditedAt())
            .createdAt(review.getCreatedAt())
            .media(media == null ? List.of() : media)
            .sellerReply(sellerReply)
            .build();
    }

    public StoreReviewResponse toStoreReviewResponse(
        StoreReview review,
        List<ReviewMediaResponse> media,
        ReviewReplyResponse sellerReply
    ) {
        if (review == null) {
            return null;
        }
        User author = review.getUser();

        return StoreReviewResponse.builder()
            .id(review.getId())
            .storeId(review.getStore() != null ? review.getStore().getId() : null)
            .sellerOrderId(review.getSellerOrder() != null ? review.getSellerOrder().getId() : null)
            .authorUserId(author != null ? author.getId() : null)
            .authorName(author != null ? author.getFullName() : null)
            .authorAvatarUrl(author != null ? author.getAvatarUrl() : null)
            .rating(review.getRating())
            .comment(review.getComment())
            .status(review.getStatus())
            .edited(review.getEditedAt() != null)
            .editedAt(review.getEditedAt())
            .createdAt(review.getCreatedAt())
            .media(media == null ? List.of() : media)
            .sellerReply(sellerReply)
            .build();
    }

    public ReviewReplyResponse toReplyResponse(ReviewReply reply) {
        if (reply == null) {
            return null;
        }
        Store store = reply.getStore();
        return ReviewReplyResponse.builder()
            .id(reply.getId())
            .reviewType(reply.getReviewType())
            .reviewId(reply.getReviewId())
            .storeId(store != null ? store.getId() : null)
            .storeName(store != null ? store.getStoreName() : null)
            .storeLogoUrl(store != null ? store.getLogoUrl() : null)
            .replyText(reply.getReplyText())
            .createdAt(reply.getCreatedAt())
            .updatedAt(reply.getUpdatedAt())
            .build();
    }

    public ReviewMediaResponse toMediaResponse(MediaLink link, String publicUrl) {
        if (link == null || link.getMedia() == null) {
            return null;
        }
        MediaFile media = link.getMedia();
        return ReviewMediaResponse.builder()
            .mediaId(media.getId())
            .mediaType(media.getMediaType())
            .url(publicUrl)
            .originalFilename(media.getOriginalFilename())
            .mimeType(media.getMimeType())
            .sizeBytes(media.getSizeBytes())
            .displayOrder(link.getDisplayOrder())
            .build();
    }

    public ReviewReportResponse toReportResponse(ReviewReport report) {
        if (report == null) {
            return null;
        }
        User reporter = report.getReporterUser();
        User handler = report.getHandledByUser();
        return ReviewReportResponse.builder()
            .id(report.getId())
            .reviewType(report.getReviewType())
            .reviewId(report.getReviewId())
            .reporterUserId(reporter != null ? reporter.getId() : null)
            .reporterName(reporter != null ? reporter.getFullName() : null)
            .reasonCode(report.getReasonCode())
            .reasonDetail(report.getReasonDetail())
            .status(report.getStatus())
            .handledByUserId(handler != null ? handler.getId() : null)
            .resolutionNote(report.getResolutionNote())
            .handledAt(report.getHandledAt())
            .createdAt(report.getCreatedAt())
            .build();
    }

    public ReviewModerationLogResponse toModerationLogResponse(ReviewModerationLog log) {
        if (log == null) {
            return null;
        }
        User actor = log.getActorUser();
        User targetAuthor = log.getTargetAuthorUser();
        return ReviewModerationLogResponse.builder()
            .id(log.getId())
            .reviewType(log.getReviewType())
            .reviewId(log.getReviewId())
            .targetAuthorUserId(targetAuthor != null ? targetAuthor.getId() : null)
            .targetAuthorName(targetAuthor != null ? targetAuthor.getFullName() : null)
            .reportId(log.getReport() != null ? log.getReport().getId() : null)
            .actorUserId(actor != null ? actor.getId() : null)
            .actorName(actor != null ? actor.getFullName() : null)
            .action(log.getAction())
            .reviewStatusBefore(log.getReviewStatusBefore())
            .reviewStatusAfter(log.getReviewStatusAfter())
            .reportStatusBefore(log.getReportStatusBefore())
            .reportStatusAfter(log.getReportStatusAfter())
            .reason(log.getReason())
            .createdAt(log.getCreatedAt())
            .build();
    }
}
