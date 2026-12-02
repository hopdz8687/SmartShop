package com.smartshop.modules.review.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.review.dto.OrderItemReviewStatusResponse;
import com.smartshop.modules.review.dto.OrderReviewStatusResponse;
import com.smartshop.modules.review.dto.ReviewEligibilityResponse;
import com.smartshop.modules.review.dto.SellerOrderReviewStatusResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class OrderReviewEligibilityService {

    private static final Set<ReturnRequestStatus> LOCKING_RETURN_STATUSES = EnumSet.of(
        ReturnRequestStatus.REQUESTED,
        ReturnRequestStatus.APPROVED,
        ReturnRequestStatus.DISPUTED,
        ReturnRequestStatus.RETURN_SHIPPED,
        ReturnRequestStatus.RETURN_RECEIVED,
        ReturnRequestStatus.REFUNDED
    );

    private final OrderRepository orderRepository;
    private final SellerOrderRepository sellerOrderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ProductReviewRepository productReviewRepository;
    private final StoreReviewRepository storeReviewRepository;
    private final ReturnRequestRepository returnRequestRepository;

    public OrderReviewEligibilityService(
        OrderRepository orderRepository,
        SellerOrderRepository sellerOrderRepository,
        OrderItemRepository orderItemRepository,
        ProductReviewRepository productReviewRepository,
        StoreReviewRepository storeReviewRepository,
        ReturnRequestRepository returnRequestRepository
    ) {
        this.orderRepository = orderRepository;
        this.sellerOrderRepository = sellerOrderRepository;
        this.orderItemRepository = orderItemRepository;
        this.productReviewRepository = productReviewRepository;
        this.storeReviewRepository = storeReviewRepository;
        this.returnRequestRepository = returnRequestRepository;
    }

    @Transactional(readOnly = true)
    public OrderReviewStatusResponse getOrderReviewStatus(Long customerUserId, Long orderId) {
        if (customerUserId == null) {
            throw new BusinessException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Authentication is required");
        }
        orderRepository.findByIdAndUserId(orderId, customerUserId)
            .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));

        List<SellerOrder> sellerOrders = sellerOrderRepository.findWithStoreByOrderIdOrderByIdAsc(orderId);
        if (sellerOrders.isEmpty()) {
            return OrderReviewStatusResponse.builder()
                .orderId(orderId)
                .sellerOrders(List.of())
                .build();
        }

        List<Long> sellerOrderIds = sellerOrders.stream().map(SellerOrder::getId).toList();
        List<OrderItem> allItems = orderItemRepository.findWithVariantAndProductBySellerOrderIdInOrderByIdAsc(sellerOrderIds);

        Map<Long, List<OrderItem>> itemsBySellerOrderId = new HashMap<>();
        List<Long> orderItemIds = new ArrayList<>(allItems.size());
        for (OrderItem item : allItems) {
            itemsBySellerOrderId
                .computeIfAbsent(item.getSellerOrder().getId(), ignored -> new ArrayList<>())
                .add(item);
            orderItemIds.add(item.getId());
        }

        Map<Long, StoreReview> storeReviewsBySellerOrderId = new HashMap<>();
        for (StoreReview sr : storeReviewRepository.findBySellerOrderIdIn(sellerOrderIds)) {
            storeReviewsBySellerOrderId.put(sr.getSellerOrder().getId(), sr);
        }

        Map<Long, ProductReview> productReviewsByOrderItemId = new HashMap<>();
        if (!orderItemIds.isEmpty()) {
            for (ProductReview pr : productReviewRepository.findByOrderItemIdIn(orderItemIds)) {
                productReviewsByOrderItemId.put(pr.getOrderItem().getId(), pr);
            }
        }

        Set<Long> lockedSellerOrderIds = returnRequestRepository.findLockedSellerOrderIds(
            sellerOrderIds,
            LOCKING_RETURN_STATUSES
        );

        List<SellerOrderReviewStatusResponse> sellerOrderResponses = new ArrayList<>(sellerOrders.size());
        for (SellerOrder sellerOrder : sellerOrders) {
            boolean delivered = sellerOrder.getStatus() == SellerOrderStatus.DELIVERED;
            boolean lockedByReturn = lockedSellerOrderIds.contains(sellerOrder.getId());

            StoreReview existingStoreReview = storeReviewsBySellerOrderId.get(sellerOrder.getId());
            ReviewEligibilityResponse storeEligibility = computeEligibility(
                delivered,
                lockedByReturn,
                existingStoreReview != null ? existingStoreReview.getId() : null,
                existingStoreReview != null ? existingStoreReview.getStatus() : null
            );

            List<OrderItem> sellerItems = itemsBySellerOrderId.getOrDefault(sellerOrder.getId(), List.of());
            List<OrderItemReviewStatusResponse> itemResponses = new ArrayList<>(sellerItems.size());
            for (OrderItem item : sellerItems) {
                ProductReview existingProductReview = productReviewsByOrderItemId.get(item.getId());
                ReviewEligibilityResponse productEligibility = computeEligibility(
                    delivered,
                    lockedByReturn,
                    existingProductReview != null ? existingProductReview.getId() : null,
                    existingProductReview != null ? existingProductReview.getStatus() : null
                );

                Long productId = item.getVariant() != null && item.getVariant().getProduct() != null
                    ? item.getVariant().getProduct().getId()
                    : null;

                itemResponses.add(OrderItemReviewStatusResponse.builder()
                    .orderItemId(item.getId())
                    .productId(productId)
                    .productName(item.getProductName())
                    .variantDescription(item.getVariantDescription())
                    .productReview(productEligibility)
                    .build());
            }

            sellerOrderResponses.add(SellerOrderReviewStatusResponse.builder()
                .sellerOrderId(sellerOrder.getId())
                .storeId(sellerOrder.getStore() != null ? sellerOrder.getStore().getId() : null)
                .storeName(sellerOrder.getStore() != null ? sellerOrder.getStore().getStoreName() : null)
                .sellerOrderStatus(sellerOrder.getStatus())
                .storeReview(storeEligibility)
                .items(itemResponses)
                .build());
        }

        return OrderReviewStatusResponse.builder()
            .orderId(orderId)
            .sellerOrders(sellerOrderResponses)
            .build();
    }

    private ReviewEligibilityResponse computeEligibility(
        boolean delivered,
        boolean lockedByReturn,
        Long reviewId,
        ReviewStatus reviewStatus
    ) {
        if (reviewId != null) {
            boolean canEdit = delivered && !lockedByReturn && reviewStatus == ReviewStatus.VISIBLE;
            String lockReason = null;
            if (!delivered) {
                lockReason = "ORDER_NOT_DELIVERED";
            } else if (reviewStatus == ReviewStatus.HIDDEN) {
                lockReason = "REVIEW_HIDDEN";
            } else if (lockedByReturn) {
                lockReason = "REVIEW_LOCKED_BY_RETURN";
            }
            return ReviewEligibilityResponse.builder()
                .canCreate(false)
                .canEdit(canEdit)
                .canDelete(true)
                .lockReason(lockReason)
                .reviewId(reviewId)
                .reviewStatus(reviewStatus)
                .build();
        }

        boolean canCreate = delivered && !lockedByReturn;
        String lockReason = null;
        if (!delivered) {
            lockReason = "ORDER_NOT_DELIVERED";
        } else if (lockedByReturn) {
            lockReason = "REVIEW_LOCKED_BY_RETURN";
        }
        return ReviewEligibilityResponse.builder()
            .canCreate(canCreate)
            .canEdit(false)
            .canDelete(false)
            .lockReason(lockReason)
            .reviewId(null)
            .reviewStatus(null)
            .build();
    }
}
