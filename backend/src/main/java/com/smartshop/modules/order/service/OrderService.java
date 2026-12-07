package com.smartshop.modules.order.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.order.dto.AppliedVoucherResponse;
import com.smartshop.modules.order.dto.CancelOrderRequest;
import com.smartshop.modules.order.dto.CustomerSellerOrderHistoryItemResponse;
import com.smartshop.modules.order.dto.CustomerSellerOrderHistoryPageResponse;
import com.smartshop.modules.order.dto.OrderItemResponse;
import com.smartshop.modules.order.dto.OrderResponse;
import com.smartshop.modules.order.dto.PaymentResponse;
import com.smartshop.modules.order.dto.SellerOrderManageResponse;
import com.smartshop.modules.order.dto.SellerOrderResponse;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.PaymentRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.shipment.dto.ShipmentSummaryResponse;
import com.smartshop.modules.shipment.entity.Shipment;
import com.smartshop.modules.shipment.repository.ShipmentRepository;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.voucher.entity.VoucherUsage;
import com.smartshop.modules.voucher.entity.VoucherUsageStatus;
import com.smartshop.modules.voucher.repository.VoucherRepository;
import com.smartshop.modules.voucher.repository.VoucherUsageRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final SellerOrderRepository sellerOrderRepository;
    private final OrderItemRepository orderItemRepository;
    private final PaymentRepository paymentRepository;
    private final StoreRepository storeRepository;
    private final ProductVariantRepository variantRepository;
    private final UserRepository userRepository;
    private final VoucherRepository voucherRepository;
    private final VoucherUsageRepository voucherUsageRepository;
    private final ShipmentRepository shipmentRepository;

    public OrderService(
        OrderRepository orderRepository,
        SellerOrderRepository sellerOrderRepository,
        OrderItemRepository orderItemRepository,
        PaymentRepository paymentRepository,
        StoreRepository storeRepository,
        ProductVariantRepository variantRepository,
        UserRepository userRepository,
        VoucherRepository voucherRepository,
        VoucherUsageRepository voucherUsageRepository,
        ShipmentRepository shipmentRepository
    ) {
        this.orderRepository = orderRepository;
        this.sellerOrderRepository = sellerOrderRepository;
        this.orderItemRepository = orderItemRepository;
        this.paymentRepository = paymentRepository;
        this.storeRepository = storeRepository;
        this.variantRepository = variantRepository;
        this.userRepository = userRepository;
        this.voucherRepository = voucherRepository;
        this.voucherUsageRepository = voucherUsageRepository;
        this.shipmentRepository = shipmentRepository;
    }

    @Transactional(readOnly = true)
    public Page<OrderResponse> getMyOrders(Long userId, Pageable pageable) {
        Page<Order> ordersPage = orderRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        List<Order> orders = ordersPage.getContent();
        if (orders.isEmpty()) {
            return ordersPage.map(o -> OrderResponse.of(o, List.of()));
        }

        List<Long> orderIds = orders.stream().map(Order::getId).toList();
        Map<Long, List<SellerOrderResponse>> sellerOrdersByOrderId = loadSellerOrdersByOrderIds(orderIds);
        Map<Long, List<AppliedVoucherResponse>> appliedVouchersByOrderId = loadAppliedVouchersByOrderIds(orderIds);

        return ordersPage.map(order -> OrderResponse.of(
            order,
            sellerOrdersByOrderId.getOrDefault(order.getId(), List.of()),
            appliedVouchersByOrderId.getOrDefault(order.getId(), List.of())
        ));
    }

    @Transactional(readOnly = true)
    public CustomerSellerOrderHistoryPageResponse getMySellerOrders(
        Long userId,
        String statusGroup,
        Pageable pageable
    ) {
        List<SellerOrderStatus> filterStatuses = resolveCustomerStatusGroup(statusGroup);
        int safePage = pageable != null ? Math.max(0, pageable.getPageNumber()) : 0;
        int safeSize = pageable != null ? Math.min(50, Math.max(1, pageable.getPageSize())) : 10;
        Pageable safePageable = PageRequest.of(safePage, safeSize);

        Page<SellerOrder> sellerOrdersPage = filterStatuses == null
            ? sellerOrderRepository.findCustomerHistoryAll(userId, safePageable)
            : sellerOrderRepository.findCustomerHistoryByStatuses(userId, filterStatuses, safePageable);

        Map<String, Long> statusCounts = computeCustomerStatusCounts(userId);

        List<SellerOrder> sellerOrders = sellerOrdersPage.getContent();
        if (sellerOrders.isEmpty()) {
            return CustomerSellerOrderHistoryPageResponse.builder()
                .content(List.of())
                .page(sellerOrdersPage.getNumber())
                .size(sellerOrdersPage.getSize())
                .totalElements(sellerOrdersPage.getTotalElements())
                .totalPages(sellerOrdersPage.getTotalPages())
                .first(sellerOrdersPage.isFirst())
                .last(sellerOrdersPage.isLast())
                .statusCounts(statusCounts)
                .build();
        }

        List<Long> sellerOrderIds = sellerOrders.stream().map(SellerOrder::getId).toList();
        List<Long> parentOrderIds = sellerOrders.stream()
            .map(so -> so.getOrder().getId())
            .distinct()
            .toList();

        Map<Long, List<OrderItemResponse>> itemsMap = loadItemsMap(sellerOrderIds);
        Map<Long, PaymentResponse> paymentsMap = loadPaymentsMap(sellerOrderIds);
        Map<Long, ShipmentSummaryResponse> shipmentsMap = new HashMap<>();
        for (Shipment shipment : shipmentRepository.findBySellerOrderIdIn(sellerOrderIds)) {
            shipmentsMap.put(shipment.getSellerOrder().getId(), ShipmentSummaryResponse.from(shipment));
        }
        Map<Long, Long> siblingCountsByOrderId = loadSiblingCountsByOrderIds(parentOrderIds);

        List<CustomerSellerOrderHistoryItemResponse> content = sellerOrders.stream()
            .map(so -> CustomerSellerOrderHistoryItemResponse.of(
                so,
                siblingCountsByOrderId.getOrDefault(so.getOrder().getId(), 1L),
                itemsMap.getOrDefault(so.getId(), List.of()),
                paymentsMap.get(so.getId()),
                shipmentsMap.get(so.getId())
            ))
            .toList();

        return CustomerSellerOrderHistoryPageResponse.builder()
            .content(content)
            .page(sellerOrdersPage.getNumber())
            .size(sellerOrdersPage.getSize())
            .totalElements(sellerOrdersPage.getTotalElements())
            .totalPages(sellerOrdersPage.getTotalPages())
            .first(sellerOrdersPage.isFirst())
            .last(sellerOrdersPage.isLast())
            .statusCounts(statusCounts)
            .build();
    }

    private List<SellerOrderStatus> resolveCustomerStatusGroup(String statusGroup) {
        if (statusGroup == null || statusGroup.isBlank()) {
            return null;
        }
        String normalized = statusGroup.trim().toUpperCase();
        return switch (normalized) {
            case "ALL" -> null;
            case "PENDING" -> List.of(SellerOrderStatus.PENDING);
            case "AWAITING_PICKUP" -> List.of(SellerOrderStatus.CONFIRMED, SellerOrderStatus.PROCESSING);
            case "SHIPPED" -> List.of(SellerOrderStatus.SHIPPED);
            case "DELIVERED" -> List.of(SellerOrderStatus.DELIVERED);
            case "CANCELLED" -> List.of(SellerOrderStatus.CANCELLED);
            default -> throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_STATUS_GROUP",
                "Invalid statusGroup: " + statusGroup
            );
        };
    }

    private Map<String, Long> computeCustomerStatusCounts(Long userId) {
        return aggregateStatusCounts(sellerOrderRepository.countByStatusForUser(userId));
    }

    @Transactional(readOnly = true)
    public Map<String, Long> getSellerOrderStatusCounts(Long sellerUserId) {
        Store store = resolveSellerStore(sellerUserId);
        return aggregateStatusCounts(sellerOrderRepository.countByStatusForStore(store.getId()));
    }

    private Map<String, Long> aggregateStatusCounts(List<Object[]> rows) {
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("ALL", 0L);
        counts.put("PENDING", 0L);
        counts.put("AWAITING_PICKUP", 0L);
        counts.put("SHIPPED", 0L);
        counts.put("DELIVERED", 0L);
        counts.put("CANCELLED", 0L);

        long total = 0L;
        for (Object[] row : rows) {
            SellerOrderStatus status = (SellerOrderStatus) row[0];
            long count = ((Number) row[1]).longValue();
            total += count;
            switch (status) {
                case PENDING -> counts.merge("PENDING", count, Long::sum);
                case CONFIRMED, PROCESSING -> counts.merge("AWAITING_PICKUP", count, Long::sum);
                case SHIPPED -> counts.merge("SHIPPED", count, Long::sum);
                case DELIVERED -> counts.merge("DELIVERED", count, Long::sum);
                case CANCELLED -> counts.merge("CANCELLED", count, Long::sum);
            }
        }
        counts.put("ALL", total);
        return counts;
    }

    private Map<Long, Long> loadSiblingCountsByOrderIds(List<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : sellerOrderRepository.countByOrderIdIn(orderIds)) {
            Long orderId = ((Number) row[0]).longValue();
            Long count = ((Number) row[1]).longValue();
            counts.put(orderId, count);
        }
        return counts;
    }

    @Transactional(readOnly = true)
    public OrderResponse getMyOrderDetail(Long userId, Long orderId) {
        Order order = orderRepository.findById(orderId)
            .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));

        if (!order.getUser().getId().equals(userId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to view this order"
            );
        }

        Map<Long, List<SellerOrderResponse>> sellerOrdersByOrderId = loadSellerOrdersByOrderIds(List.of(orderId));
        Map<Long, List<AppliedVoucherResponse>> appliedVouchersByOrderId = loadAppliedVouchersByOrderIds(List.of(orderId));
        return OrderResponse.of(
            order,
            sellerOrdersByOrderId.getOrDefault(orderId, List.of()),
            appliedVouchersByOrderId.getOrDefault(orderId, List.of())
        );
    }

    private Map<Long, List<AppliedVoucherResponse>> loadAppliedVouchersByOrderIds(List<Long> orderIds) {
        if (orderIds == null || orderIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<AppliedVoucherResponse>> result = new HashMap<>();
        for (VoucherUsage usage : voucherUsageRepository.findWithDetailsByOrderIdInAndStatus(
            orderIds,
            VoucherUsageStatus.APPLIED
        )) {
            Long storeId = usage.getSellerOrder() != null && usage.getSellerOrder().getStore() != null
                ? usage.getSellerOrder().getStore().getId()
                : null;
            AppliedVoucherResponse dto = AppliedVoucherResponse.builder()
                .voucherCode(usage.getVoucherCode())
                .voucherName(usage.getVoucher() != null ? usage.getVoucher().getName() : null)
                .scopeType(usage.getVoucher() != null ? usage.getVoucher().getScopeType() : null)
                .storeId(storeId)
                .discountAmount(usage.getDiscountAmount())
                .build();
            result.computeIfAbsent(usage.getOrder().getId(), k -> new ArrayList<>()).add(dto);
        }
        return result;
    }

    private Map<Long, List<SellerOrderResponse>> loadSellerOrdersByOrderIds(List<Long> orderIds) {
        List<SellerOrder> sellerOrders = sellerOrderRepository.findWithStoreByOrderIdInOrderByIdAsc(orderIds);
        if (sellerOrders.isEmpty()) {
            return Map.of();
        }

        List<Long> sellerOrderIds = sellerOrders.stream().map(SellerOrder::getId).toList();

        Map<Long, List<OrderItemResponse>> itemsBySellerOrderId = new HashMap<>();
        for (OrderItem item : orderItemRepository.findBySellerOrderIdInOrderByIdAsc(sellerOrderIds)) {
            itemsBySellerOrderId
                .computeIfAbsent(item.getSellerOrder().getId(), k -> new ArrayList<>())
                .add(OrderItemResponse.from(item));
        }

        Map<Long, PaymentResponse> paymentBySellerOrderId = new HashMap<>();
        for (Payment payment : paymentRepository.findBySellerOrderIdIn(sellerOrderIds)) {
            paymentBySellerOrderId.put(payment.getSellerOrder().getId(), PaymentResponse.from(payment));
        }

        Map<Long, ShipmentSummaryResponse> shipmentBySellerOrderId = new HashMap<>();
        for (Shipment shipment : shipmentRepository.findBySellerOrderIdIn(sellerOrderIds)) {
            shipmentBySellerOrderId.put(
                shipment.getSellerOrder().getId(),
                ShipmentSummaryResponse.from(shipment)
            );
        }

        Map<Long, List<SellerOrderResponse>> result = new HashMap<>();
        for (SellerOrder so : sellerOrders) {
            SellerOrderResponse response = SellerOrderResponse.of(
                so,
                itemsBySellerOrderId.getOrDefault(so.getId(), List.of()),
                paymentBySellerOrderId.get(so.getId()),
                shipmentBySellerOrderId.get(so.getId())
            );
            result.computeIfAbsent(so.getOrder().getId(), k -> new ArrayList<>()).add(response);
        }
        return result;
    }

    // ─── Seller Order Management ────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Page<SellerOrderManageResponse> getSellerOrders(Long sellerUserId, Pageable pageable) {
        return getSellerOrders(sellerUserId, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<SellerOrderManageResponse> getSellerOrders(
        Long sellerUserId,
        String statusGroup,
        Pageable pageable
    ) {
        Store store = resolveSellerStore(sellerUserId);
        List<SellerOrderStatus> filterStatuses = resolveCustomerStatusGroup(statusGroup);
        int safePage = pageable != null ? Math.max(0, pageable.getPageNumber()) : 0;
        int safeSize = pageable != null ? Math.min(50, Math.max(1, pageable.getPageSize())) : 10;
        Pageable safePageable = PageRequest.of(safePage, safeSize);

        Page<SellerOrder> page = filterStatuses == null
            ? sellerOrderRepository.findByStoreIdOrderByCreatedAtDesc(store.getId(), safePageable)
            : sellerOrderRepository.findByStoreIdAndStatusInOrderByCreatedAtDesc(
                store.getId(), filterStatuses, safePageable
            );
        List<SellerOrder> sellerOrders = page.getContent();
        if (sellerOrders.isEmpty()) {
            return page.map(so -> SellerOrderManageResponse.of(so, List.of(), null));
        }

        List<Long> ids = sellerOrders.stream().map(SellerOrder::getId).toList();
        Map<Long, List<OrderItemResponse>> itemsMap = loadItemsMap(ids);
        Map<Long, PaymentResponse> paymentsMap = loadPaymentsMap(ids);
        Map<Long, ShipmentSummaryResponse> shipmentsMap = loadShipmentsMap(ids);

        return page.map(so -> SellerOrderManageResponse.of(
            so,
            itemsMap.getOrDefault(so.getId(), List.of()),
            paymentsMap.get(so.getId()),
            shipmentsMap.get(so.getId())
        ));
    }

    @Transactional(readOnly = true)
    public SellerOrderManageResponse getSellerOrderDetail(Long sellerUserId, Long sellerOrderId) {
        Store store = resolveSellerStore(sellerUserId);
        SellerOrder so = findOwnedSellerOrder(sellerOrderId, store.getId());
        return buildSellerOrderManageResponse(so);
    }

    @Transactional
    public SellerOrderManageResponse confirmSellerOrder(Long sellerUserId, Long sellerOrderId) {
        return transitionSellerOrderStatus(
            sellerUserId,
            sellerOrderId,
            SellerOrderStatus.PENDING,
            SellerOrderStatus.CONFIRMED
        );
    }

    @Transactional
    public SellerOrderManageResponse startProcessingSellerOrder(Long sellerUserId, Long sellerOrderId) {
        return transitionSellerOrderStatus(
            sellerUserId,
            sellerOrderId,
            SellerOrderStatus.CONFIRMED,
            SellerOrderStatus.PROCESSING
        );
    }

    @Transactional
    public void markSellerOrderShipped(Long sellerOrderId, Long storeId, Long parentOrderId) {
        int updated = sellerOrderRepository.transitionStatusIfExpected(
            sellerOrderId,
            storeId,
            SellerOrderStatus.PROCESSING,
            SellerOrderStatus.SHIPPED,
            LocalDateTime.now()
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_ORDER_STATE",
                "Order must be in PROCESSING status to be shipped"
            );
        }
        recalculateParentOrderStatus(parentOrderId);
    }

    @Transactional
    public void markSellerOrderDelivered(Long sellerOrderId, Long storeId, Long parentOrderId) {
        int updated = sellerOrderRepository.transitionStatusIfExpected(
            sellerOrderId,
            storeId,
            SellerOrderStatus.SHIPPED,
            SellerOrderStatus.DELIVERED,
            LocalDateTime.now()
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_ORDER_STATE",
                "Order must be in SHIPPED status to be marked delivered"
            );
        }
        recalculateParentOrderStatus(parentOrderId);
    }

    // ─── Order Cancellation & Stock Restoration ─────────────────────────────────

    @Transactional
    public SellerOrderResponse cancelSellerOrderByCustomer(
        Long customerUserId,
        Long sellerOrderId,
        CancelOrderRequest request
    ) {
        SellerOrder existing = sellerOrderRepository.findWithOrderAndStoreById(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SELLER_ORDER_NOT_FOUND", "Seller order not found"));

        if (!existing.getOrder().getUser().getId().equals(customerUserId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You can only cancel your own order"
            );
        }

        executeCancellation(
            existing,
            customerUserId,
            List.of(SellerOrderStatus.PENDING),
            request != null ? request.getReason() : null
        );

        SellerOrder refreshed = sellerOrderRepository.findWithOrderAndStoreById(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SELLER_ORDER_NOT_FOUND", "Seller order not found"));
        List<OrderItemResponse> items = loadItemsMap(List.of(sellerOrderId)).getOrDefault(sellerOrderId, List.of());
        PaymentResponse payment = loadPaymentsMap(List.of(sellerOrderId)).get(sellerOrderId);
        return SellerOrderResponse.of(refreshed, items, payment);
    }

    @Transactional
    public SellerOrderManageResponse cancelSellerOrderBySeller(
        Long sellerUserId,
        Long sellerOrderId,
        CancelOrderRequest request
    ) {
        Store store = resolveSellerStore(sellerUserId);
        SellerOrder existing = findOwnedSellerOrder(sellerOrderId, store.getId());

        executeCancellation(
            existing,
            sellerUserId,
            List.of(SellerOrderStatus.PENDING, SellerOrderStatus.CONFIRMED),
            request != null ? request.getReason() : null
        );

        SellerOrder refreshed = sellerOrderRepository.findWithOrderAndStoreById(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SELLER_ORDER_NOT_FOUND", "Seller order not found"));
        return buildSellerOrderManageResponse(refreshed);
    }

    private void executeCancellation(
        SellerOrder existing,
        Long actorUserId,
        List<SellerOrderStatus> allowedStatuses,
        String rawReason
    ) {
        Long sellerOrderId = existing.getId();
        Long parentOrderId = existing.getOrder().getId();

        if (!allowedStatuses.contains(existing.getStatus())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_ORDER_STATE",
                "Order cannot be cancelled from its current status"
            );
        }

        Payment payment = paymentRepository.findBySellerOrderId(sellerOrderId).orElse(null);
        if (payment != null) {
            if (payment.getPaymentStatus() == PaymentStatus.PAID) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_ALREADY_PAID",
                    "Cannot cancel an order whose COD payment is already PAID; refund workflow is required"
                );
            }
            if (payment.getPaymentStatus() != PaymentStatus.PENDING) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INVALID_PAYMENT_STATE",
                    "Cannot cancel order with payment status: " + payment.getPaymentStatus()
                );
            }
        }

        LocalDateTime now = LocalDateTime.now();
        String reason = rawReason != null && !rawReason.trim().isEmpty() ? rawReason.trim() : null;
        User actor = userRepository.getReferenceById(actorUserId);

        int updated = sellerOrderRepository.cancelIfStatusIn(
            sellerOrderId,
            allowedStatuses,
            actor,
            now,
            reason
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_ORDER_STATE",
                "Order cannot be cancelled from its current status"
            );
        }

        // Restore stock only after conditional status update succeeds, in ascending variantId order
        List<OrderItem> items = orderItemRepository.findBySellerOrderIdOrderByIdAsc(sellerOrderId);
        Map<Long, Integer> qtyByVariantAsc = new TreeMap<>();
        for (OrderItem item : items) {
            qtyByVariantAsc.merge(item.getVariant().getId(), item.getQuantity(), Integer::sum);
        }
        for (Map.Entry<Long, Integer> entry : qtyByVariantAsc.entrySet()) {
            variantRepository.incrementStock(entry.getKey(), entry.getValue());
        }

        if (payment != null) {
            int paymentUpdated = paymentRepository.cancelPendingPayment(sellerOrderId, now);
            if (paymentUpdated == 0) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INVALID_PAYMENT_STATE",
                    "Payment could not be cancelled"
                );
            }
        }

        // Release STORE voucher usage tied to this cancelled SellerOrder
        releaseVoucherUsages(
            voucherUsageRepository.findBySellerOrderIdAndStatus(sellerOrderId, VoucherUsageStatus.APPLIED),
            now
        );

        OrderStatus derivedStatus = recalculateParentOrderStatus(parentOrderId);
        if (derivedStatus == OrderStatus.CANCELLED) {
            // Release PLATFORM voucher usage only when all SellerOrders in the parent Order are cancelled
            releaseVoucherUsages(
                voucherUsageRepository.findByOrderIdAndSellerOrderIdIsNullAndStatus(
                    parentOrderId,
                    VoucherUsageStatus.APPLIED
                ),
                now
            );
        }
    }

    private void releaseVoucherUsages(List<VoucherUsage> usages, LocalDateTime now) {
        for (VoucherUsage usage : usages) {
            int released = voucherUsageRepository.releaseIfApplied(usage.getId(), now);
            if (released > 0) {
                voucherRepository.decrementUsedCountIfPositive(usage.getVoucher().getId(), now);
            }
        }
    }

    /**
     * Cancels eligible PENDING SellerOrders of an expired unpaid VNPay Order,
     * restoring variant stock, cancelling PENDING VNPay payments, releasing STORE/PLATFORM vouchers,
     * and recalculating the parent Order status. Caller must hold the Order FOR UPDATE lock.
     */
    @Transactional
    public int cancelExpiredUnpaidSellerOrders(Long orderId, LocalDateTime now, String reason) {
        List<SellerOrder> sellerOrders = sellerOrderRepository.findByOrderId(orderId).stream()
            .sorted(java.util.Comparator.comparing(SellerOrder::getId))
            .toList();

        int cancelledCount = 0;
        for (SellerOrder so : sellerOrders) {
            if (so.getStatus() != SellerOrderStatus.PENDING) {
                continue;
            }
            Long sellerOrderId = so.getId();
            Payment payment = paymentRepository.findBySellerOrderId(sellerOrderId).orElse(null);
            if (payment == null
                || payment.getPaymentMethod() != PaymentMethod.VNPAY
                || payment.getPaymentStatus() != PaymentStatus.PENDING) {
                continue;
            }

            int updated = sellerOrderRepository.cancelIfStatusIn(
                sellerOrderId,
                List.of(SellerOrderStatus.PENDING),
                null,
                now,
                reason
            );
            if (updated == 0) {
                continue;
            }

            List<OrderItem> items = orderItemRepository.findBySellerOrderIdOrderByIdAsc(sellerOrderId);
            Map<Long, Integer> qtyByVariantAsc = new TreeMap<>();
            for (OrderItem item : items) {
                qtyByVariantAsc.merge(item.getVariant().getId(), item.getQuantity(), Integer::sum);
            }
            for (Map.Entry<Long, Integer> entry : qtyByVariantAsc.entrySet()) {
                variantRepository.incrementStock(entry.getKey(), entry.getValue());
            }

            int paymentUpdated = paymentRepository.cancelPendingPayment(sellerOrderId, now);
            if (paymentUpdated != 1) {
                throw new IllegalStateException(
                    "Failed to cancel PENDING VNPay payment for expired sellerOrderId=" + sellerOrderId
                );
            }

            releaseVoucherUsages(
                voucherUsageRepository.findBySellerOrderIdAndStatus(sellerOrderId, VoucherUsageStatus.APPLIED),
                now
            );
            cancelledCount++;
        }

        if (cancelledCount > 0) {
            OrderStatus derivedStatus = recalculateParentOrderStatus(orderId);
            if (derivedStatus == OrderStatus.CANCELLED) {
                releaseVoucherUsages(
                    voucherUsageRepository.findByOrderIdAndSellerOrderIdIsNullAndStatus(
                        orderId,
                        VoucherUsageStatus.APPLIED
                    ),
                    now
                );
            }
        }
        return cancelledCount;
    }

    private SellerOrderManageResponse transitionSellerOrderStatus(
        Long sellerUserId,
        Long sellerOrderId,
        SellerOrderStatus expectedStatus,
        SellerOrderStatus targetStatus
    ) {
        Store store = resolveSellerStore(sellerUserId);
        SellerOrder existing = findOwnedSellerOrder(sellerOrderId, store.getId());
        Long parentOrderId = existing.getOrder().getId();

        int updated = sellerOrderRepository.transitionStatusIfExpected(
            sellerOrderId,
            store.getId(),
            expectedStatus,
            targetStatus,
            LocalDateTime.now()
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_ORDER_STATE",
                "Order must be in " + expectedStatus + " status to transition to " + targetStatus
            );
        }

        recalculateParentOrderStatus(parentOrderId);

        SellerOrder refreshed = sellerOrderRepository.findWithOrderAndStoreById(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SELLER_ORDER_NOT_FOUND", "Seller order not found"));
        return buildSellerOrderManageResponse(refreshed);
    }

    /**
     * Derives parent {@code orders.order_status} centrally from child {@code seller_orders}.
     */
    public OrderStatus recalculateParentOrderStatus(Long orderId) {
        Order parent = orderRepository.findById(orderId)
            .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));
        List<SellerOrder> children = sellerOrderRepository.findByOrderId(orderId);
        if (children.isEmpty()) {
            return parent.getOrderStatus();
        }

        List<SellerOrder> activeChildren = children.stream()
            .filter(so -> so.getStatus() != SellerOrderStatus.CANCELLED)
            .toList();

        OrderStatus derivedStatus;
        if (activeChildren.isEmpty()) {
            derivedStatus = OrderStatus.CANCELLED;
        } else if (activeChildren.stream().allMatch(so -> so.getStatus() == SellerOrderStatus.DELIVERED)) {
            derivedStatus = OrderStatus.DELIVERED;
        } else if (activeChildren.stream().allMatch(
            so -> so.getStatus() == SellerOrderStatus.SHIPPED || so.getStatus() == SellerOrderStatus.DELIVERED
        )) {
            derivedStatus = OrderStatus.SHIPPED;
        } else if (activeChildren.stream().anyMatch(
            so -> so.getStatus() == SellerOrderStatus.SHIPPED || so.getStatus() == SellerOrderStatus.DELIVERED
        )) {
            derivedStatus = OrderStatus.PARTIALLY_SHIPPED;
        } else if (activeChildren.stream().allMatch(so -> so.getStatus() == SellerOrderStatus.PENDING)) {
            derivedStatus = OrderStatus.PENDING;
        } else {
            derivedStatus = OrderStatus.PROCESSING;
        }

        if (parent.getOrderStatus() != derivedStatus) {
            parent.setOrderStatus(derivedStatus);
            orderRepository.saveAndFlush(parent);
        }
        return derivedStatus;
    }

    private Store resolveSellerStore(Long sellerUserId) {
        return storeRepository.findByUserId(sellerUserId)
            .filter(s -> s.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found for current seller"));
    }

    private SellerOrder findOwnedSellerOrder(Long sellerOrderId, Long storeId) {
        SellerOrder so = sellerOrderRepository.findWithOrderAndStoreById(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SELLER_ORDER_NOT_FOUND", "Seller order not found"));
        if (!so.getStore().getId().equals(storeId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to access this seller order"
            );
        }
        return so;
    }

    private SellerOrderManageResponse buildSellerOrderManageResponse(SellerOrder so) {
        List<Long> ids = List.of(so.getId());
        Map<Long, List<OrderItemResponse>> itemsMap = loadItemsMap(ids);
        Map<Long, PaymentResponse> paymentsMap = loadPaymentsMap(ids);
        Map<Long, ShipmentSummaryResponse> shipmentsMap = loadShipmentsMap(ids);
        return SellerOrderManageResponse.of(
            so,
            itemsMap.getOrDefault(so.getId(), List.of()),
            paymentsMap.get(so.getId()),
            shipmentsMap.get(so.getId())
        );
    }

    private Map<Long, List<OrderItemResponse>> loadItemsMap(List<Long> sellerOrderIds) {
        Map<Long, List<OrderItemResponse>> map = new HashMap<>();
        for (OrderItem item : orderItemRepository.findBySellerOrderIdInOrderByIdAsc(sellerOrderIds)) {
            map.computeIfAbsent(item.getSellerOrder().getId(), k -> new ArrayList<>())
                .add(OrderItemResponse.from(item));
        }
        return map;
    }

    private Map<Long, PaymentResponse> loadPaymentsMap(List<Long> sellerOrderIds) {
        Map<Long, PaymentResponse> map = new HashMap<>();
        for (Payment payment : paymentRepository.findBySellerOrderIdIn(sellerOrderIds)) {
            map.put(payment.getSellerOrder().getId(), PaymentResponse.from(payment));
        }
        return map;
    }

    private Map<Long, ShipmentSummaryResponse> loadShipmentsMap(List<Long> sellerOrderIds) {
        Map<Long, ShipmentSummaryResponse> map = new HashMap<>();
        for (Shipment shipment : shipmentRepository.findBySellerOrderIdIn(sellerOrderIds)) {
            map.put(shipment.getSellerOrder().getId(), ShipmentSummaryResponse.from(shipment));
        }
        return map;
    }
}
