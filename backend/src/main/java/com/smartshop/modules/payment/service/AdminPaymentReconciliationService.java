package com.smartshop.modules.payment.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.PaymentRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.payment.dto.AdminReconcileTransactionRequest;
import com.smartshop.modules.payment.dto.AdminReconciliationAllocationResponse;
import com.smartshop.modules.payment.dto.AdminReconciliationDetailResponse;
import com.smartshop.modules.payment.dto.AdminReconciliationSummaryResponse;
import com.smartshop.modules.payment.entity.PaymentTransaction;
import com.smartshop.modules.payment.entity.PaymentTransactionItem;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;
import com.smartshop.modules.payment.repository.PaymentTransactionItemRepository;
import com.smartshop.modules.payment.repository.PaymentTransactionRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class AdminPaymentReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(AdminPaymentReconciliationService.class);

    private final PaymentTransactionRepository transactionRepository;
    private final PaymentTransactionItemRepository transactionItemRepository;
    private final OrderRepository orderRepository;
    private final SellerOrderRepository sellerOrderRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public AdminPaymentReconciliationService(
        PaymentTransactionRepository transactionRepository,
        PaymentTransactionItemRepository transactionItemRepository,
        OrderRepository orderRepository,
        SellerOrderRepository sellerOrderRepository,
        PaymentRepository paymentRepository,
        UserRepository userRepository,
        Clock vnpayClock
    ) {
        this.transactionRepository = transactionRepository;
        this.transactionItemRepository = transactionItemRepository;
        this.orderRepository = orderRepository;
        this.sellerOrderRepository = sellerOrderRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.clock = vnpayClock;
    }

    @Transactional(readOnly = true)
    public Page<AdminReconciliationSummaryResponse> listTransactions(
        PaymentTransactionStatus status,
        Long orderId,
        String keyword,
        Pageable pageable
    ) {
        PaymentTransactionStatus effectiveStatus = status != null
            ? status
            : PaymentTransactionStatus.RECONCILIATION_REQUIRED;

        Pageable effectivePageable = pageable.getSort().isUnsorted()
            ? PageRequest.of(
                pageable.getPageNumber(),
                pageable.getPageSize(),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))
            )
            : pageable;

        String cleanKeyword = trimToNull(keyword);
        return transactionRepository.findForAdminReconciliation(effectiveStatus, orderId, cleanKeyword, effectivePageable)
            .map(this::toSummaryResponse);
    }

    @Transactional(readOnly = true)
    public AdminReconciliationDetailResponse getTransactionDetail(Long transactionId) {
        PaymentTransaction tx = transactionRepository.findDetailedById(transactionId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "PAYMENT_TRANSACTION_NOT_FOUND",
                "Payment transaction not found"
            ));
        List<PaymentTransactionItem> items = transactionItemRepository.findDetailedByTransactionId(transactionId);
        return toDetailResponse(tx, items);
    }

    @Transactional
    public AdminReconciliationDetailResponse reconcileTransaction(
        Long transactionId,
        Long adminUserId,
        AdminReconcileTransactionRequest request
    ) {
        ReconciliationOutcome outcome = request.getOutcome();
        if (outcome == null || outcome == ReconciliationOutcome.NONE) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_RECONCILIATION_OUTCOME",
                "Reconciliation outcome must be SETTLED_MANUALLY, REFUNDED_TO_CUSTOMER, or DUPLICATE_OR_INVALID"
            );
        }

        String note = trimToNull(request.getReconciliationNote());
        if (note == null) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_RECONCILIATION_REQUEST",
                "Reconciliation note is required"
            );
        }
        String reference = trimToNull(request.getReconciliationReference());
        BigDecimal refundAmount = request.getRefundAmount();

        validateOutcomeInputs(outcome, reference, refundAmount);

        Long orderId = transactionRepository.findOrderIdById(transactionId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "PAYMENT_TRANSACTION_NOT_FOUND",
                "Payment transaction not found"
            ));

        // Lock Order first, then PaymentTransaction (Order -> PaymentTransaction -> SellerOrder/Payment)
        orderRepository.lockByIdForUpdate(orderId)
            .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));

        PaymentTransaction tx = transactionRepository.findLockedById(transactionId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "PAYMENT_TRANSACTION_NOT_FOUND",
                "Payment transaction not found"
            ));

        if (tx.getStatus() != PaymentTransactionStatus.RECONCILIATION_REQUIRED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_TRANSACTION_STATE",
                "Transaction must be in RECONCILIATION_REQUIRED status to reconcile (current=" + tx.getStatus() + ")"
            );
        }

        LocalDateTime now = LocalDateTime.now(clock);
        User adminRef = userRepository.getReferenceById(adminUserId);
        String txnRef = tx.getTxnRef();

        if (outcome == ReconciliationOutcome.REFUNDED_TO_CUSTOMER) {
            BigDecimal normalizedRefund = refundAmount.setScale(2, RoundingMode.HALF_UP);
            if (normalizedRefund.compareTo(tx.getAmount()) > 0) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REFUND_AMOUNT",
                    "Refund amount cannot exceed transaction amount"
                );
            }
            int updated = transactionRepository.reconcileIfReconciliationRequired(
                transactionId,
                outcome,
                normalizedRefund,
                reference,
                note,
                now,
                adminRef,
                now
            );
            if (updated != 1) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INVALID_TRANSACTION_STATE",
                    "Transaction was already reconciled concurrently"
                );
            }
            log.info("Admin {} reconciled txnRef={} as REFUNDED_TO_CUSTOMER (refund={})",
                adminUserId, txnRef, normalizedRefund);
            return getTransactionDetail(transactionId);
        }

        if (outcome == ReconciliationOutcome.DUPLICATE_OR_INVALID) {
            int updated = transactionRepository.reconcileIfReconciliationRequired(
                transactionId,
                outcome,
                null,
                reference,
                note,
                now,
                adminRef,
                now
            );
            if (updated != 1) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INVALID_TRANSACTION_STATE",
                    "Transaction was already reconciled concurrently"
                );
            }
            log.info("Admin {} reconciled txnRef={} as DUPLICATE_OR_INVALID", adminUserId, txnRef);
            return getTransactionDetail(transactionId);
        }

        // SETTLED_MANUALLY
        List<Long> paymentIds = validateSettlementAllocations(tx, orderId);
        int updated = transactionRepository.reconcileIfReconciliationRequired(
            transactionId,
            ReconciliationOutcome.SETTLED_MANUALLY,
            null,
            reference,
            note,
            now,
            adminRef,
            now
        );
        if (updated != 1) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_TRANSACTION_STATE",
                "Transaction was already reconciled concurrently"
            );
        }

        String paymentNote = truncate(
            "VNPay manually reconciled (txnRef=" + txnRef + ", ref=" + reference + ")",
            1000
        );
        List<Long> sortedPaymentIds = paymentIds.stream().sorted(Comparator.naturalOrder()).toList();
        for (Long paymentId : sortedPaymentIds) {
            int pUpdated = paymentRepository.markVnPayPaidIfPending(paymentId, now, "VNPAY", paymentNote);
            if (pUpdated != 1) {
                throw new IllegalStateException(
                    "Failed to mark Payment " + paymentId + " as PAID during manual reconciliation; rolling back"
                );
            }
        }

        log.info("Admin {} reconciled txnRef={} as SETTLED_MANUALLY ({} payments marked PAID)",
            adminUserId, txnRef, sortedPaymentIds.size());
        return getTransactionDetail(transactionId);
    }

    private void validateOutcomeInputs(
        ReconciliationOutcome outcome,
        String reference,
        BigDecimal refundAmount
    ) {
        if (outcome == ReconciliationOutcome.SETTLED_MANUALLY) {
            if (reference == null) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_RECONCILIATION_REQUEST",
                    "Reconciliation reference is required for SETTLED_MANUALLY"
                );
            }
            if (refundAmount != null && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REFUND_AMOUNT",
                    "Refund amount is not applicable for SETTLED_MANUALLY"
                );
            }
        } else if (outcome == ReconciliationOutcome.REFUNDED_TO_CUSTOMER) {
            if (refundAmount == null || refundAmount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REFUND_AMOUNT",
                    "Refund amount must be greater than zero for REFUNDED_TO_CUSTOMER"
                );
            }
            if (reference == null) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_RECONCILIATION_REQUEST",
                    "Reconciliation reference is required for REFUNDED_TO_CUSTOMER"
                );
            }
        } else if (outcome == ReconciliationOutcome.DUPLICATE_OR_INVALID) {
            if (refundAmount != null && refundAmount.compareTo(BigDecimal.ZERO) > 0) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_REFUND_AMOUNT",
                    "Refund amount is not applicable for DUPLICATE_OR_INVALID"
                );
            }
        }
    }

    private List<Long> validateSettlementAllocations(PaymentTransaction tx, Long orderId) {
        List<PaymentTransactionItem> items = transactionItemRepository.findByTransactionIdOrderByIdAsc(tx.getId());
        if (items.isEmpty()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "RECONCILIATION_SETTLEMENT_INELIGIBLE",
                "Transaction has no allocation items to settle"
            );
        }

        Set<Long> seenSellerOrders = new HashSet<>();
        Set<Long> seenPayments = new HashSet<>();
        List<Long> paymentIds = new ArrayList<>(items.size());
        BigDecimal totalAllocated = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (PaymentTransactionItem item : items) {
            Long sellerOrderId = item.getSellerOrder().getId();
            Long paymentId = item.getPayment().getId();
            if (!seenSellerOrders.add(sellerOrderId) || !seenPayments.add(paymentId)) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "RECONCILIATION_SETTLEMENT_INELIGIBLE",
                    "Duplicate SellerOrder or Payment in transaction allocations"
                );
            }

            SellerOrder sellerOrder = sellerOrderRepository.findById(sellerOrderId).orElse(null);
            Payment payment = paymentRepository.findById(paymentId).orElse(null);
            if (sellerOrder == null || payment == null) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "RECONCILIATION_SETTLEMENT_INELIGIBLE",
                    "Missing SellerOrder or Payment in transaction allocations"
                );
            }
            if (!sellerOrder.getOrder().getId().equals(orderId)) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "RECONCILIATION_SETTLEMENT_INELIGIBLE",
                    "Allocation SellerOrder does not belong to the transaction Order"
                );
            }
            if (sellerOrder.getStatus() != SellerOrderStatus.PENDING) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "RECONCILIATION_SETTLEMENT_INELIGIBLE",
                    "All allocated SellerOrders must be in PENDING status (found " + sellerOrder.getStatus() + ")"
                );
            }
            if (!payment.getSellerOrder().getId().equals(sellerOrderId)
                || payment.getPaymentMethod() != PaymentMethod.VNPAY
                || payment.getPaymentStatus() != PaymentStatus.PENDING) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "RECONCILIATION_SETTLEMENT_INELIGIBLE",
                    "All allocated Payments must be VNPAY in PENDING status"
                );
            }
            if (item.getAllocatedAmount() == null
                || item.getAllocatedAmount().compareTo(payment.getAmount()) != 0
                || payment.getAmount().compareTo(sellerOrder.getTotalAmount()) != 0) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "RECONCILIATION_SETTLEMENT_INELIGIBLE",
                    "Allocation amount mismatch on SellerOrder " + sellerOrder.getSellerOrderCode()
                );
            }

            totalAllocated = totalAllocated.add(item.getAllocatedAmount());
            paymentIds.add(paymentId);
        }

        if (totalAllocated.compareTo(tx.getAmount()) != 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "RECONCILIATION_SETTLEMENT_INELIGIBLE",
                "Total allocated amount does not match transaction amount"
            );
        }

        return paymentIds;
    }

    private AdminReconciliationSummaryResponse toSummaryResponse(PaymentTransaction tx) {
        Order order = tx.getOrder();
        User customer = tx.getUser();
        return new AdminReconciliationSummaryResponse(
            tx.getId(),
            tx.getTxnRef(),
            tx.getProvider(),
            tx.getAmount(),
            tx.getStatus(),
            tx.getReconciliationOutcome(),
            order.getId(),
            order.getOrderCode(),
            order.getOrderStatus(),
            customer.getId(),
            customer.getEmail(),
            tx.getGatewayTransactionNo(),
            tx.getGatewayResponseCode(),
            tx.getBankCode(),
            tx.getPayDate(),
            tx.getExpiresAt(),
            tx.getReconciledAt(),
            tx.getCreatedAt()
        );
    }

    private AdminReconciliationDetailResponse toDetailResponse(
        PaymentTransaction tx,
        List<PaymentTransactionItem> items
    ) {
        Order order = tx.getOrder();
        User customer = tx.getUser();
        User reconciledBy = tx.getReconciledByUser();

        List<AdminReconciliationAllocationResponse> allocations = items.stream()
            .map(item -> {
                SellerOrder so = item.getSellerOrder();
                Payment p = item.getPayment();
                return new AdminReconciliationAllocationResponse(
                    item.getId(),
                    so.getId(),
                    so.getSellerOrderCode(),
                    so.getStatus(),
                    so.getStore().getId(),
                    so.getStore().getStoreName(),
                    p.getId(),
                    p.getPaymentMethod(),
                    p.getPaymentStatus(),
                    p.getAmount(),
                    item.getAllocatedAmount()
                );
            })
            .toList();

        return new AdminReconciliationDetailResponse(
            tx.getId(),
            tx.getTxnRef(),
            tx.getProvider(),
            tx.getAmount(),
            tx.getStatus(),
            order.getId(),
            order.getOrderCode(),
            order.getOrderStatus(),
            customer.getId(),
            customer.getEmail(),
            customer.getFullName(),
            tx.getGatewayTransactionNo(),
            tx.getGatewayResponseCode(),
            tx.getBankCode(),
            tx.getPayDate(),
            tx.getPaidAt(),
            tx.getExpiresAt(),
            tx.getReconciliationOutcome(),
            tx.getReconciledRefundAmount(),
            tx.getReconciliationReference(),
            tx.getReconciliationNote(),
            tx.getReconciledAt(),
            reconciledBy != null ? reconciledBy.getId() : null,
            reconciledBy != null ? reconciledBy.getEmail() : null,
            tx.getCreatedAt(),
            tx.getUpdatedAt(),
            allocations
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
