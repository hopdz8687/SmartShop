package com.smartshop.modules.returns.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.DuplicateResourceException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.order.dto.OrderItemResponse;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.PaymentRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.returns.dto.ConfirmRefundRequest;
import com.smartshop.modules.returns.dto.CreateReturnRequest;
import com.smartshop.modules.returns.dto.DisputeReturnRequest;
import com.smartshop.modules.returns.dto.ReceiveReturnRequest;
import com.smartshop.modules.returns.dto.RejectReturnRequest;
import com.smartshop.modules.returns.dto.ResolveDisputeRequest;
import com.smartshop.modules.returns.dto.ReturnActionNoteRequest;
import com.smartshop.modules.returns.dto.ReturnRequestResponse;
import com.smartshop.modules.returns.dto.ShipReturnRequest;
import com.smartshop.modules.returns.entity.ReturnReasonType;
import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.shipment.entity.Shipment;
import com.smartshop.modules.shipment.entity.ShippingProvider;
import com.smartshop.modules.shipment.entity.ShippingProviderStatus;
import com.smartshop.modules.shipment.repository.ShipmentRepository;
import com.smartshop.modules.shipment.repository.ShippingProviderRepository;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ReturnService {

    public static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    public static final long RETURN_WINDOW_DAYS = 15L;
    public static final long DISPUTE_WINDOW_HOURS = 48L;

    private static final Set<ReturnRequestStatus> NON_REOPEN_STATUSES = EnumSet.of(
        ReturnRequestStatus.REQUESTED,
        ReturnRequestStatus.APPROVED,
        ReturnRequestStatus.REJECTED,
        ReturnRequestStatus.DISPUTED,
        ReturnRequestStatus.RETURN_SHIPPED,
        ReturnRequestStatus.RETURN_RECEIVED,
        ReturnRequestStatus.REFUNDED
    );

    private static final Set<ReturnReasonType> SHOP_FAULT_REASONS = EnumSet.of(
        ReturnReasonType.DEFECTIVE,
        ReturnReasonType.WRONG_ITEM,
        ReturnReasonType.MISSING_ITEM,
        ReturnReasonType.DAMAGED_IN_TRANSIT
    );

    private final ReturnRequestRepository returnRequestRepository;
    private final SellerOrderRepository sellerOrderRepository;
    private final OrderItemRepository orderItemRepository;
    private final PaymentRepository paymentRepository;
    private final ShipmentRepository shipmentRepository;
    private final ShippingProviderRepository providerRepository;
    private final ProductVariantRepository variantRepository;
    private final StoreRepository storeRepository;
    private final UserRepository userRepository;
    private final MediaLinkService mediaLinkService;

    public ReturnService(
        ReturnRequestRepository returnRequestRepository,
        SellerOrderRepository sellerOrderRepository,
        OrderItemRepository orderItemRepository,
        PaymentRepository paymentRepository,
        ShipmentRepository shipmentRepository,
        ShippingProviderRepository providerRepository,
        ProductVariantRepository variantRepository,
        StoreRepository storeRepository,
        UserRepository userRepository,
        MediaLinkService mediaLinkService
    ) {
        this.returnRequestRepository = returnRequestRepository;
        this.sellerOrderRepository = sellerOrderRepository;
        this.orderItemRepository = orderItemRepository;
        this.paymentRepository = paymentRepository;
        this.shipmentRepository = shipmentRepository;
        this.providerRepository = providerRepository;
        this.variantRepository = variantRepository;
        this.storeRepository = storeRepository;
        this.userRepository = userRepository;
        this.mediaLinkService = mediaLinkService;
    }

    @Transactional
    public ReturnRequestResponse createReturnRequest(
        Long customerId,
        Long sellerOrderId,
        CreateReturnRequest request
    ) {
        sellerOrderRepository.lockByIdForUpdate(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SELLER_ORDER_NOT_FOUND", "Seller order not found"));
        SellerOrder sellerOrder = sellerOrderRepository.findWithOrderAndStoreById(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SELLER_ORDER_NOT_FOUND", "Seller order not found"));

        if (!sellerOrder.getOrder().getUser().getId().equals(customerId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You can only request a return for your own order"
            );
        }

        if (sellerOrder.getStatus() != SellerOrderStatus.DELIVERED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_ORDER_STATE",
                "Return request is only allowed for DELIVERED orders"
            );
        }

        Shipment shipment = shipmentRepository.findWithDetailsBySellerOrderId(sellerOrderId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.CONFLICT,
                "SHIPMENT_NOT_DELIVERED",
                "Delivered shipment record is required before requesting a return"
            ));

        LocalDateTime deliveredAt = shipment.getDeliveredAt();
        if (deliveredAt == null) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "SHIPMENT_NOT_DELIVERED",
                "Shipment delivery timestamp is missing"
            );
        }

        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        if (now.isAfter(deliveredAt.plusDays(RETURN_WINDOW_DAYS))) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "RETURN_WINDOW_EXPIRED",
                "Return window of 15 days from delivery has expired"
            );
        }

        if (returnRequestRepository.existsBySellerOrderIdAndStatusIn(sellerOrderId, NON_REOPEN_STATUSES)) {
            throw new DuplicateResourceException(
                "RETURN_ALREADY_EXISTS",
                "A return request already exists for this seller order"
            );
        }

        Payment payment = paymentRepository.findBySellerOrderId(sellerOrderId).orElse(null);
        BigDecimal refundAmount = calculateRefundAmount(sellerOrder, payment, false);

        User customerRef = userRepository.getReferenceById(customerId);

        ReturnRequest entity = ReturnRequest.builder()
            .returnCode("RET-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase())
            .sellerOrder(sellerOrder)
            .customer(customerRef)
            .store(sellerOrder.getStore())
            .reasonType(request.getReasonType())
            .reasonDetail(request.getReasonDetail().trim())
            .evidenceUrls(trimToNull(request.getEvidenceUrls()))
            .refundAmount(refundAmount)
            .includeShippingFee(Boolean.FALSE)
            .refundBankName(trimToNull(request.getRefundBankName()))
            .refundBankAccount(trimToNull(request.getRefundBankAccount()))
            .refundAccountHolder(trimToNull(request.getRefundAccountHolder()))
            .status(ReturnRequestStatus.REQUESTED)
            .build();

        ReturnRequest saved = returnRequestRepository.saveAndFlush(entity);

        List<Long> mediaIds = request.getMediaIds();
        if (mediaIds != null && !mediaIds.isEmpty()) {
            List<MediaAttachItem> attachItems = new ArrayList<>(mediaIds.size());
            for (int i = 0; i < mediaIds.size(); i++) {
                attachItems.add(new MediaAttachItem(mediaIds.get(i), i));
            }
            mediaLinkService.attachMedia(
                customerId,
                MediaEntityType.RETURN_REQUEST,
                saved.getId(),
                attachItems
            );
        }

        ReturnRequest reloaded = returnRequestRepository.findWithDetailsById(saved.getId())
            .orElseThrow(() -> new ResourceNotFoundException("RETURN_NOT_FOUND", "Return request not found"));
        return ReturnRequestResponse.from(reloaded, true);
    }

    @Transactional(readOnly = true)
    public Page<ReturnRequestResponse> getMyReturnRequests(Long customerId, Pageable pageable) {
        Page<ReturnRequest> page = returnRequestRepository.findByCustomerIdOrderByCreatedAtDescIdDesc(customerId, pageable);
        List<Long> sellerOrderIds = page.getContent().stream()
            .map(r -> r.getSellerOrder().getId())
            .distinct()
            .toList();

        Map<Long, List<OrderItemResponse>> itemsBySellerOrderId = loadOrderItemsBySellerOrderIds(sellerOrderIds);

        return page.map(r -> ReturnRequestResponse.from(
            r,
            true,
            itemsBySellerOrderId.getOrDefault(r.getSellerOrder().getId(), List.of())
        ));
    }

    @Transactional(readOnly = true)
    public ReturnRequestResponse getMyReturnRequestDetail(Long customerId, Long returnId) {
        ReturnRequest r = findReturnWithDetails(returnId);
        if (!r.getCustomer().getId().equals(customerId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Access denied");
        }
        Long sellerOrderId = r.getSellerOrder().getId();
        List<OrderItemResponse> items = loadOrderItemsBySellerOrderIds(List.of(sellerOrderId))
            .getOrDefault(sellerOrderId, List.of());
        return ReturnRequestResponse.from(r, true, items);
    }

    private Map<Long, List<OrderItemResponse>> loadOrderItemsBySellerOrderIds(List<Long> sellerOrderIds) {
        if (sellerOrderIds == null || sellerOrderIds.isEmpty()) {
            return Map.of();
        }
        return orderItemRepository.findBySellerOrderIdInOrderByIdAsc(sellerOrderIds).stream()
            .collect(Collectors.groupingBy(
                oi -> oi.getSellerOrder().getId(),
                Collectors.mapping(OrderItemResponse::from, Collectors.toList())
            ));
    }

    @Transactional
    public ReturnRequestResponse cancelReturnRequest(Long customerId, Long returnId) {
        ReturnRequest existing = findReturnWithDetails(returnId);
        if (!existing.getCustomer().getId().equals(customerId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Access denied");
        }

        if (existing.getStatus() != ReturnRequestStatus.REQUESTED
            && existing.getStatus() != ReturnRequestStatus.APPROVED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Return request cannot be cancelled from its current status"
            );
        }

        int updated = returnRequestRepository.cancelByCustomerIfAllowed(
            returnId,
            customerId,
            LocalDateTime.now(APP_ZONE)
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Return request cannot be cancelled from its current status"
            );
        }

        return ReturnRequestResponse.from(findReturnWithDetails(returnId), true);
    }

    @Transactional
    public ReturnRequestResponse disputeReturnRequest(
        Long customerId,
        Long returnId,
        DisputeReturnRequest request
    ) {
        ReturnRequest existing = findReturnWithDetails(returnId);
        if (!existing.getCustomer().getId().equals(customerId)) {
            throw new BusinessException(HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Access denied");
        }

        if (existing.getStatus() != ReturnRequestStatus.REJECTED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Only REJECTED return requests can be disputed"
            );
        }

        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        LocalDateTime rejectedAt = existing.getRejectedAt();
        if (rejectedAt == null || now.isAfter(rejectedAt.plusHours(DISPUTE_WINDOW_HOURS))) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "DISPUTE_WINDOW_EXPIRED",
                "Dispute window of 48 hours from rejection has expired"
            );
        }

        int updated = returnRequestRepository.disputeByCustomerIfRejected(
            returnId,
            customerId,
            request.getReason().trim(),
            now
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Return request could not be disputed from its current status"
            );
        }

        return ReturnRequestResponse.from(findReturnWithDetails(returnId), true);
    }

    @Transactional(readOnly = true)
    public Page<ReturnRequestResponse> getSellerReturnRequests(
        Long sellerUserId,
        ReturnRequestStatus status,
        Pageable pageable
    ) {
        Store store = resolveSellerStore(sellerUserId);
        Page<ReturnRequest> page = returnRequestRepository.findByStoreIdAndOptionalStatus(store.getId(), status, pageable);
        List<Long> sellerOrderIds = page.getContent().stream()
            .map(r -> r.getSellerOrder().getId())
            .distinct()
            .toList();
        Map<Long, List<OrderItemResponse>> itemsBySellerOrderId = loadOrderItemsBySellerOrderIds(sellerOrderIds);

        return page.map(r -> ReturnRequestResponse.from(
            r,
            false,
            itemsBySellerOrderId.getOrDefault(r.getSellerOrder().getId(), List.of())
        ));
    }

    @Transactional(readOnly = true)
    public ReturnRequestResponse getSellerReturnRequestDetail(Long sellerUserId, Long returnId) {
        Store store = resolveSellerStore(sellerUserId);
        ReturnRequest r = findOwnedSellerReturn(returnId, store.getId());
        Long sellerOrderId = r.getSellerOrder().getId();
        List<OrderItemResponse> items = loadOrderItemsBySellerOrderIds(List.of(sellerOrderId))
            .getOrDefault(sellerOrderId, List.of());
        return ReturnRequestResponse.from(r, false, items);
    }

    @Transactional
    public ReturnRequestResponse approveReturnRequest(
        Long sellerUserId,
        Long returnId,
        ReturnActionNoteRequest request
    ) {
        Store store = resolveSellerStore(sellerUserId);
        findOwnedSellerReturn(returnId, store.getId());

        String note = request != null ? trimToNull(request.getNote()) : null;
        int updated = returnRequestRepository.approveBySellerIfRequested(
            returnId,
            store.getId(),
            sellerUserId,
            note,
            LocalDateTime.now(APP_ZONE)
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Return request must be in REQUESTED status to approve"
            );
        }

        return ReturnRequestResponse.from(findReturnWithDetails(returnId), false);
    }

    @Transactional
    public ReturnRequestResponse rejectReturnRequest(
        Long sellerUserId,
        Long returnId,
        RejectReturnRequest request
    ) {
        Store store = resolveSellerStore(sellerUserId);
        findOwnedSellerReturn(returnId, store.getId());

        int updated = returnRequestRepository.rejectBySellerIfRequested(
            returnId,
            store.getId(),
            sellerUserId,
            request.getReason().trim(),
            LocalDateTime.now(APP_ZONE)
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Return request must be in REQUESTED status to reject"
            );
        }

        return ReturnRequestResponse.from(findReturnWithDetails(returnId), false);
    }

    @Transactional
    public ReturnRequestResponse shipReturnBySeller(
        Long sellerUserId,
        Long returnId,
        ShipReturnRequest request
    ) {
        Store store = resolveSellerStore(sellerUserId);
        findOwnedSellerReturn(returnId, store.getId());

        ShippingProvider provider = providerRepository.findByIdAndStatus(
                request.getReturnProviderId(),
                ShippingProviderStatus.ACTIVE
            )
            .orElseThrow(() -> new ResourceNotFoundException(
                "PROVIDER_NOT_FOUND",
                "Active shipping provider not found"
            ));

        LocalDateTime now = LocalDateTime.now(APP_ZONE);

        int updated = returnRequestRepository.markReturnShippedIfApproved(
            returnId,
            store.getId(),
            provider.getId(),
            request.getReturnTrackingCode().trim(),
            now,
            trimToNull(request.getNote()),
            now
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Return request must be in APPROVED status before updating return shipment"
            );
        }

        return ReturnRequestResponse.from(findReturnWithDetails(returnId), false);
    }

    @Transactional
    public ReturnRequestResponse receiveReturnBySeller(
        Long sellerUserId,
        Long returnId,
        ReceiveReturnRequest request
    ) {
        Store store = resolveSellerStore(sellerUserId);
        ReturnRequest r = findOwnedSellerReturn(returnId, store.getId());
        return executeReceiveReturn(r, sellerUserId, request, false);
    }

    @Transactional
    public ReturnRequestResponse receiveReturnByAdmin(
        Long adminUserId,
        Long returnId,
        ReceiveReturnRequest request
    ) {
        ReturnRequest r = findReturnWithDetails(returnId);
        return executeReceiveReturn(r, adminUserId, request, true);
    }

    @Transactional(readOnly = true)
    public Page<ReturnRequestResponse> getAllReturnRequestsForAdmin(
        ReturnRequestStatus status,
        String keyword,
        Pageable pageable
    ) {
        return returnRequestRepository.findAllForAdmin(status, trimToNull(keyword), pageable)
            .map(r -> ReturnRequestResponse.from(r, true));
    }

    @Transactional(readOnly = true)
    public ReturnRequestResponse getReturnRequestDetailForAdmin(Long returnId) {
        return ReturnRequestResponse.from(findReturnWithDetails(returnId), true);
    }

    @Transactional
    public ReturnRequestResponse resolveDisputeByAdmin(
        Long adminUserId,
        Long returnId,
        ResolveDisputeRequest request
    ) {
        ReturnRequest r = findReturnWithDetails(returnId);
        if (r.getStatus() != ReturnRequestStatus.DISPUTED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Only DISPUTED return requests can be resolved by Admin"
            );
        }

        boolean approved = Boolean.TRUE.equals(request.getApproved());
        boolean includeShipping = approved && Boolean.TRUE.equals(request.getIncludeShippingFee());
        if (includeShipping && !SHOP_FAULT_REASONS.contains(r.getReasonType())) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_SHIPPING_REFUND",
                "Shipping fee refund is only allowed for shop or transit fault reasons"
            );
        }

        SellerOrder so = r.getSellerOrder();
        Payment payment = paymentRepository.findBySellerOrderId(so.getId()).orElse(null);
        BigDecimal refundAmount = calculateRefundAmount(so, payment, includeShipping);

        ReturnRequestStatus targetStatus = approved
            ? ReturnRequestStatus.APPROVED
            : ReturnRequestStatus.REJECTED;

        int updated = returnRequestRepository.resolveDisputeIfDisputed(
            returnId,
            targetStatus,
            includeShipping,
            refundAmount,
            adminUserId,
            request.getNote().trim(),
            LocalDateTime.now(APP_ZONE)
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Dispute could not be resolved from its current status"
            );
        }

        return ReturnRequestResponse.from(findReturnWithDetails(returnId), true);
    }

    @Transactional
    public ReturnRequestResponse confirmRefundByAdmin(
        Long adminUserId,
        Long returnId,
        ConfirmRefundRequest request
    ) {
        ReturnRequest r = findReturnWithDetails(returnId);
        if (r.getStatus() != ReturnRequestStatus.RETURN_RECEIVED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Return request must be in RETURN_RECEIVED status before confirming refund"
            );
        }

        SellerOrder so = r.getSellerOrder();
        Payment payment = paymentRepository.findBySellerOrderId(so.getId())
            .orElseThrow(() -> new ResourceNotFoundException("PAYMENT_NOT_FOUND", "Payment not found"));

        if (payment.getPaymentStatus() != PaymentStatus.PAID) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PAYMENT_NOT_PAID",
                "COD payment must be PAID before confirming refund"
            );
        }

        boolean includeShipping = Boolean.TRUE.equals(r.getIncludeShippingFee());
        if (request != null && request.getIncludeShippingFee() != null) {
            includeShipping = Boolean.TRUE.equals(request.getIncludeShippingFee());
            if (includeShipping && !SHOP_FAULT_REASONS.contains(r.getReasonType())) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_SHIPPING_REFUND",
                    "Shipping fee refund is only allowed for shop or transit fault reasons"
                );
            }
        }

        BigDecimal refundAmount = calculateRefundAmount(so, payment, includeShipping);
        LocalDateTime now = LocalDateTime.now(APP_ZONE);

        int paymentUpdated = paymentRepository.markRefundedIfPaid(so.getId(), now);
        if (paymentUpdated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PAYMENT_NOT_PAID",
                "Payment is not in PAID status or has already been refunded"
            );
        }

        int returnUpdated = returnRequestRepository.markRefundedIfReceived(
            returnId,
            includeShipping,
            refundAmount,
            request != null ? trimToNull(request.getRefundReference()) : null,
            request != null ? trimToNull(request.getNote()) : null,
            adminUserId,
            now
        );
        if (returnUpdated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Return request could not be marked as REFUNDED from its current status"
            );
        }

        return ReturnRequestResponse.from(findReturnWithDetails(returnId), true);
    }

    private ReturnRequestResponse executeReceiveReturn(
        ReturnRequest r,
        Long actorUserId,
        ReceiveReturnRequest request,
        boolean includeBankDetails
    ) {
        if (r.getStatus() != ReturnRequestStatus.RETURN_SHIPPED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Return request must be in RETURN_SHIPPED status before confirming receipt"
            );
        }

        boolean restock = Boolean.TRUE.equals(request.getRestock());
        int updated = returnRequestRepository.markReturnReceivedIfShipped(
            r.getId(),
            restock,
            actorUserId,
            LocalDateTime.now(APP_ZONE)
        );
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_RETURN_STATE",
                "Return request has already been received or changed status"
            );
        }

        if (restock) {
            List<OrderItem> items = orderItemRepository.findBySellerOrderIdOrderByIdAsc(r.getSellerOrder().getId());
            items.sort(Comparator.comparing(item -> item.getVariant().getId()));
            for (OrderItem item : items) {
                variantRepository.incrementStock(item.getVariant().getId(), item.getQuantity());
            }
        }

        return ReturnRequestResponse.from(findReturnWithDetails(r.getId()), includeBankDetails);
    }

    private BigDecimal calculateRefundAmount(SellerOrder so, Payment payment, boolean includeShippingFee) {
        BigDecimal base = so.getSubtotal().subtract(so.getDiscountAmount()).max(BigDecimal.ZERO);
        BigDecimal raw = includeShippingFee ? base.add(so.getShippingFee()) : base;
        BigDecimal cap = payment != null ? payment.getAmount() : so.getTotalAmount();
        return raw.min(cap).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private ReturnRequest findReturnWithDetails(Long returnId) {
        return returnRequestRepository.findWithDetailsById(returnId)
            .orElseThrow(() -> new ResourceNotFoundException("RETURN_NOT_FOUND", "Return request not found"));
    }

    private Store resolveSellerStore(Long sellerUserId) {
        return storeRepository.findByUserId(sellerUserId)
            .filter(s -> s.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found for current seller"));
    }

    private ReturnRequest findOwnedSellerReturn(Long returnId, Long storeId) {
        ReturnRequest r = findReturnWithDetails(returnId);
        if (!r.getStore().getId().equals(storeId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to access this return request"
            );
        }
        return r;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
