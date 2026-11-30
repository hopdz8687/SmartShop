package com.smartshop.modules.payment.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.PaymentRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.payment.config.VnPayProperties;
import com.smartshop.modules.payment.dto.VnPayCreatePaymentRequest;
import com.smartshop.modules.payment.dto.VnPayCreatePaymentResponse;
import com.smartshop.modules.payment.dto.VnPayIpnResponse;
import com.smartshop.modules.payment.dto.VnPayReturnVerifyResponse;
import com.smartshop.modules.payment.entity.PaymentProvider;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class VnPayService {

    private static final Logger log = LoggerFactory.getLogger(VnPayService.class);
    public static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter VNP_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final VnPayProperties vnPayProperties;
    private final VnPaySigner vnPaySigner;
    private final OrderRepository orderRepository;
    private final SellerOrderRepository sellerOrderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final PaymentTransactionItemRepository transactionItemRepository;
    private final UserRepository userRepository;

    public VnPayService(
        VnPayProperties vnPayProperties,
        VnPaySigner vnPaySigner,
        OrderRepository orderRepository,
        SellerOrderRepository sellerOrderRepository,
        PaymentRepository paymentRepository,
        PaymentTransactionRepository transactionRepository,
        PaymentTransactionItemRepository transactionItemRepository,
        UserRepository userRepository
    ) {
        this.vnPayProperties = vnPayProperties;
        this.vnPaySigner = vnPaySigner;
        this.orderRepository = orderRepository;
        this.sellerOrderRepository = sellerOrderRepository;
        this.paymentRepository = paymentRepository;
        this.transactionRepository = transactionRepository;
        this.transactionItemRepository = transactionItemRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public VnPayCreatePaymentResponse createPayment(
        Long customerId,
        VnPayCreatePaymentRequest request,
        String clientIp
    ) {
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        Long orderId = request.getOrderId();
        Order order = validateAndLockOrderForInitiation(customerId, orderId, now);

        if (transactionRepository.existsByOrderIdAndStatus(orderId, PaymentTransactionStatus.PENDING)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PAYMENT_TRANSACTION_PENDING",
                "An active VNPay payment transaction is already pending for this order"
            );
        }

        List<EligibleAllocation> allocations = buildEligibleAllocations(orderId);
        return createAndSignTransaction(orderId, order.getOrderCode(), customerId, allocations, clientIp, now);
    }

    @Transactional
    public VnPayCreatePaymentResponse retryPayment(
        Long customerId,
        VnPayCreatePaymentRequest request,
        String clientIp
    ) {
        LocalDateTime now = LocalDateTime.now(APP_ZONE);
        Long orderId = request.getOrderId();
        Order order = validateAndLockOrderForInitiation(customerId, orderId, now);
        String orderCode = order.getOrderCode();

        // Lock and safely close any existing PENDING transactions before recalculating allocations
        List<PaymentTransaction> pendingTxs = transactionRepository.findLockedPendingByOrderId(orderId);
        for (PaymentTransaction oldTx : pendingTxs) {
            PaymentTransactionStatus targetStatus = oldTx.getExpiresAt().isAfter(now)
                ? PaymentTransactionStatus.CANCELLED
                : PaymentTransactionStatus.EXPIRED;
            int closed = transactionRepository.closePendingTransaction(oldTx.getId(), targetStatus, now);
            if (closed != 1) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_TRANSACTION_STATE_CHANGED",
                    "Existing payment transaction state changed concurrently; please refresh and retry"
                );
            }
        }

        List<EligibleAllocation> allocations = buildEligibleAllocations(orderId);
        return createAndSignTransaction(orderId, orderCode, customerId, allocations, clientIp, now);
    }

    private Order validateAndLockOrderForInitiation(Long customerId, Long orderId, LocalDateTime now) {
        if (!vnPayProperties.isConfigured()) {
            throw new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "VNPAY_NOT_CONFIGURED",
                "VNPay payment gateway is not configured"
            );
        }

        // Lock Order first (standard lock order: Order -> PaymentTransaction -> SellerOrder/Payment)
        orderRepository.lockByIdForUpdate(orderId)
            .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));

        Order order = orderRepository.findById(orderId)
            .orElseThrow(() -> new ResourceNotFoundException("ORDER_NOT_FOUND", "Order not found"));

        if (!order.getUser().getId().equals(customerId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to pay for this order"
            );
        }

        if (order.getOrderStatus() == OrderStatus.CANCELLED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "ORDER_CANCELLED",
                "Cannot initiate payment for a cancelled order"
            );
        }

        LocalDateTime orderDeadline = order.getCreatedAt().plusMinutes(vnPayProperties.getOrderExpireMinutes());
        if (now.isAfter(orderDeadline)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "ORDER_PAYMENT_EXPIRED",
                "Order payment window has expired"
            );
        }

        if (transactionRepository.existsByOrderIdAndStatusIn(
            orderId,
            EnumSet.of(PaymentTransactionStatus.SUCCEEDED, PaymentTransactionStatus.RECONCILIATION_REQUIRED)
        ) || transactionRepository.existsByOrderIdAndStatusAndReconciliationOutcome(
            orderId,
            PaymentTransactionStatus.RECONCILED,
            ReconciliationOutcome.SETTLED_MANUALLY
        )) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PAYMENT_ALREADY_CONFIRMED",
                "Order payment has already been confirmed or requires reconciliation"
            );
        }

        return order;
    }

    private List<EligibleAllocation> buildEligibleAllocations(Long orderId) {
        List<SellerOrder> sellerOrders = sellerOrderRepository.findByOrderId(orderId);
        if (sellerOrders.isEmpty()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "NO_PAYABLE_AMOUNT",
                "Order has no seller orders to pay"
            );
        }

        List<Long> soIds = sellerOrders.stream().map(SellerOrder::getId).toList();
        List<Payment> allPayments = paymentRepository.findBySellerOrderIdIn(soIds);
        Map<Long, Payment> paymentBySellerOrderId = new HashMap<>();
        for (Payment p : allPayments) {
            paymentBySellerOrderId.put(p.getSellerOrder().getId(), p);
        }

        List<EligibleAllocation> allocations = new ArrayList<>();
        BigDecimal totalPayable = BigDecimal.ZERO;
        for (SellerOrder so : sellerOrders) {
            if (so.getStatus() == SellerOrderStatus.CANCELLED) {
                continue;
            }
            Payment payment = paymentBySellerOrderId.get(so.getId());
            if (payment == null) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_RECORD_MISSING",
                    "Missing payment record for active seller order: " + so.getSellerOrderCode()
                );
            }
            if (payment.getPaymentMethod() != PaymentMethod.VNPAY) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INVALID_PAYMENT_METHOD",
                    "All active seller orders must use VNPAY payment method"
                );
            }
            if (payment.getPaymentStatus() != PaymentStatus.PENDING) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INVALID_PAYMENT_STATE",
                    "All active seller order payments must be in PENDING status"
                );
            }
            BigDecimal paymentAmount = payment.getAmount().setScale(2, RoundingMode.HALF_UP);
            BigDecimal sellerOrderTotal = so.getTotalAmount().setScale(2, RoundingMode.HALF_UP);
            if (paymentAmount.compareTo(sellerOrderTotal) != 0) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "PAYMENT_AMOUNT_MISMATCH",
                    "Payment amount does not match seller order total for: " + so.getSellerOrderCode()
                );
            }
            if (paymentAmount.compareTo(BigDecimal.ZERO) > 0) {
                allocations.add(new EligibleAllocation(so, payment, paymentAmount));
                totalPayable = totalPayable.add(paymentAmount);
            }
        }

        if (allocations.isEmpty() || totalPayable.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "NO_PAYABLE_AMOUNT",
                "No pending payable amount remains for this order"
            );
        }

        return allocations;
    }

    private VnPayCreatePaymentResponse createAndSignTransaction(
        Long orderId,
        String orderCode,
        Long customerId,
        List<EligibleAllocation> allocations,
        String clientIp,
        LocalDateTime now
    ) {
        String validClientIp = validateClientIp(clientIp);

        BigDecimal totalPayable = allocations.stream()
            .map(EligibleAllocation::amount)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);
        long vnpAmount = vnPaySigner.toVnpAmount(totalPayable);

        LocalDateTime expiresAt = now.plusMinutes(vnPayProperties.getTransactionExpireMinutes());
        String txnRef = generateUniqueTxnRef(orderId, now);
        Order orderRef = orderRepository.getReferenceById(orderId);
        User customerRef = userRepository.getReferenceById(customerId);

        PaymentTransaction tx = transactionRepository.saveAndFlush(PaymentTransaction.builder()
            .order(orderRef)
            .user(customerRef)
            .txnRef(txnRef)
            .provider(PaymentProvider.VNPAY)
            .amount(totalPayable)
            .status(PaymentTransactionStatus.PENDING)
            .reconciliationOutcome(ReconciliationOutcome.NONE)
            .expiresAt(expiresAt)
            .build());

        for (EligibleAllocation alloc : allocations) {
            SellerOrder soRef = sellerOrderRepository.getReferenceById(alloc.sellerOrder().getId());
            Payment paymentRef = paymentRepository.getReferenceById(alloc.payment().getId());
            transactionItemRepository.saveAndFlush(PaymentTransactionItem.builder()
                .transaction(tx)
                .sellerOrder(soRef)
                .payment(paymentRef)
                .allocatedAmount(alloc.amount())
                .build());
        }

        Map<String, String> vnpParams = new HashMap<>();
        vnpParams.put("vnp_Version", vnPayProperties.getVersion());
        vnpParams.put("vnp_Command", vnPayProperties.getCommand());
        vnpParams.put("vnp_TmnCode", vnPayProperties.getTmnCode());
        vnpParams.put("vnp_Amount", String.valueOf(vnpAmount));
        vnpParams.put("vnp_CurrCode", vnPayProperties.getCurrCode());
        vnpParams.put("vnp_TxnRef", txnRef);
        vnpParams.put("vnp_OrderInfo", "Thanh toan don hang " + orderCode);
        vnpParams.put("vnp_OrderType", vnPayProperties.getOrderType());
        vnpParams.put("vnp_Locale", vnPayProperties.getLocale());
        vnpParams.put("vnp_ReturnUrl", vnPayProperties.getReturnUrl());
        vnpParams.put("vnp_IpAddr", validClientIp);
        vnpParams.put("vnp_CreateDate", VNP_DATE_FORMAT.format(now));
        vnpParams.put("vnp_ExpireDate", VNP_DATE_FORMAT.format(expiresAt));

        String paymentUrl = vnPaySigner.buildPaymentUrl(
            vnPayProperties.getPayUrl(),
            vnpParams,
            vnPayProperties.getHashSecret()
        );

        return VnPayCreatePaymentResponse.builder()
            .transactionId(tx.getId())
            .txnRef(txnRef)
            .paymentUrl(paymentUrl)
            .amount(totalPayable)
            .expiresAt(expiresAt)
            .build();
    }

    @Transactional
    public VnPayIpnResponse handleIpn(Map<String, String> params) {
        if (!vnPayProperties.isConfigured()) {
            return new VnPayIpnResponse("99", "VNPay is not configured");
        }
        if (params == null || params.isEmpty()) {
            return new VnPayIpnResponse("99", "Missing Parameters");
        }

        String receivedHash = params.get("vnp_SecureHash");
        if (!vnPaySigner.verifySignature(params, receivedHash, vnPayProperties.getHashSecret())) {
            log.warn("VNPay IPN invalid checksum for txnRef={}", trimToNull(params.get("vnp_TxnRef")));
            return new VnPayIpnResponse("97", "Invalid Checksum");
        }

        String txnRef = trimToNull(params.get("vnp_TxnRef"));
        String tmnCode = trimToNull(params.get("vnp_TmnCode"));
        String amountStr = trimToNull(params.get("vnp_Amount"));
        String bankCode = trimToNull(params.get("vnp_BankCode"));
        String orderInfo = trimToNull(params.get("vnp_OrderInfo"));
        String transactionNo = trimToNull(params.get("vnp_TransactionNo"));
        String responseCode = trimToNull(params.get("vnp_ResponseCode"));
        String transactionStatus = trimToNull(params.get("vnp_TransactionStatus"));

        if (txnRef == null
            || tmnCode == null
            || amountStr == null
            || bankCode == null
            || orderInfo == null
            || transactionNo == null
            || responseCode == null
            || transactionStatus == null) {
            return new VnPayIpnResponse("99", "Missing Required Parameters");
        }
        if (!vnPayProperties.getTmnCode().equals(tmnCode)) {
            log.warn("VNPay IPN merchant mismatch for txnRef={}", txnRef);
            return new VnPayIpnResponse("99", "Invalid Merchant");
        }
        if (!transactionNo.matches("^\\d{1,15}$")) {
            log.warn("VNPay IPN invalid vnp_TransactionNo format for txnRef={}", txnRef);
            return new VnPayIpnResponse("99", "Invalid TransactionNo");
        }
        if (!bankCode.matches("^[A-Za-z0-9]{3,20}$")) {
            log.warn("VNPay IPN invalid vnp_BankCode format for txnRef={}", txnRef);
            return new VnPayIpnResponse("99", "Invalid BankCode");
        }
        if (orderInfo.length() > 255) {
            log.warn("VNPay IPN invalid vnp_OrderInfo length for txnRef={}", txnRef);
            return new VnPayIpnResponse("99", "Invalid OrderInfo");
        }

        String currCode = trimToNull(params.get("vnp_CurrCode"));
        if (currCode != null && !vnPayProperties.getCurrCode().equalsIgnoreCase(currCode)) {
            log.warn("VNPay IPN currency mismatch for txnRef={}", txnRef);
            return new VnPayIpnResponse("99", "Invalid Currency");
        }

        if (!amountStr.matches("^\\d+$")) {
            return new VnPayIpnResponse("04", "Invalid Amount");
        }
        long receivedVnpAmount;
        try {
            receivedVnpAmount = Long.parseLong(amountStr);
        } catch (NumberFormatException ex) {
            return new VnPayIpnResponse("04", "Invalid Amount");
        }
        if (receivedVnpAmount <= 0) {
            return new VnPayIpnResponse("04", "Invalid Amount");
        }

        List<Object[]> refRows = transactionRepository.findIdAndOrderIdByTxnRef(txnRef);
        if (refRows.isEmpty()) {
            return new VnPayIpnResponse("01", "Order not Found");
        }

        Long txId = (Long) refRows.get(0)[0];
        Long orderId = (Long) refRows.get(0)[1];
        if (orderRepository.lockByIdForUpdate(orderId).isEmpty()) {
            return new VnPayIpnResponse("01", "Order not Found");
        }
        PaymentTransaction tx = transactionRepository.findLockedById(txId).orElse(null);
        if (tx == null || !tx.getOrder().getId().equals(orderId) || tx.getProvider() != PaymentProvider.VNPAY) {
            return new VnPayIpnResponse("01", "Order not Found");
        }

        long expectedVnpAmount = vnPaySigner.toVnpAmount(tx.getAmount());
        if (receivedVnpAmount != expectedVnpAmount) {
            log.warn("VNPay IPN amount mismatch for txnRef={}, expected={}, actual={}",
                txnRef, expectedVnpAmount, receivedVnpAmount);
            return new VnPayIpnResponse("04", "Invalid Amount");
        }

        String gatewayTxNo = truncate(transactionNo, 100);
        String gatewayRespCode = truncate(responseCode, 20);
        String payDate = truncate(trimToNull(params.get("vnp_PayDate")), 20);
        boolean gatewaySuccess = "00".equals(responseCode) && "00".equals(transactionStatus);
        LocalDateTime now = LocalDateTime.now(APP_ZONE);

        PaymentTransactionStatus currentStatus = tx.getStatus();
        if (currentStatus == PaymentTransactionStatus.SUCCEEDED
            || currentStatus == PaymentTransactionStatus.RECONCILIATION_REQUIRED
            || currentStatus == PaymentTransactionStatus.RECONCILED) {
            if (currentStatus == PaymentTransactionStatus.SUCCEEDED && !gatewaySuccess) {
                log.warn("Conflicting failed VNPay IPN ignored for already SUCCEEDED txnRef={}", txnRef);
            }
            return new VnPayIpnResponse("02", "Order already confirmed");
        }

        if (currentStatus == PaymentTransactionStatus.FAILED) {
            if (!gatewaySuccess) {
                return new VnPayIpnResponse("02", "Order already confirmed");
            }
            String note = "Conflicting VNPay success IPN received after transaction was FAILED";
            int updated = transactionRepository.markReconciliationRequiredIfStatusIn(
                tx.getId(),
                EnumSet.of(PaymentTransactionStatus.FAILED),
                gatewayTxNo,
                gatewayRespCode,
                bankCode,
                payDate,
                truncate(note, 1000),
                now
            );
            if (updated != 1) {
                throw new IllegalStateException("Concurrent state change moving FAILED transaction to RECONCILIATION_REQUIRED: " + tx.getId());
            }
            log.warn("Moved FAILED txnRef={} to RECONCILIATION_REQUIRED due to conflicting success IPN", txnRef);
            return new VnPayIpnResponse("00", "Confirm Success");
        }

        if (currentStatus == PaymentTransactionStatus.EXPIRED || currentStatus == PaymentTransactionStatus.CANCELLED) {
            if (!gatewaySuccess) {
                return new VnPayIpnResponse("02", "Order already confirmed");
            }
            String note = "Late VNPay success IPN received after transaction was " + currentStatus.name();
            int updated = transactionRepository.markReconciliationRequiredIfStatusIn(
                tx.getId(),
                EnumSet.of(PaymentTransactionStatus.EXPIRED, PaymentTransactionStatus.CANCELLED),
                gatewayTxNo,
                gatewayRespCode,
                bankCode,
                payDate,
                truncate(note, 1000),
                now
            );
            if (updated != 1) {
                throw new IllegalStateException("Concurrent state change moving " + currentStatus + " transaction to RECONCILIATION_REQUIRED: " + tx.getId());
            }
            log.warn("Moved {} txnRef={} to RECONCILIATION_REQUIRED due to late success IPN", currentStatus, txnRef);
            return new VnPayIpnResponse("00", "Confirm Success");
        }

        // currentStatus == PENDING
        if (!gatewaySuccess) {
            int updated = transactionRepository.markFailedIfPending(
                tx.getId(),
                gatewayTxNo,
                gatewayRespCode,
                bankCode,
                payDate,
                now
            );
            if (updated != 1) {
                throw new IllegalStateException("Concurrent state change marking transaction FAILED: " + tx.getId());
            }
            return new VnPayIpnResponse("00", "Confirm Success");
        }

        if (!tx.getExpiresAt().isAfter(now)) {
            String note = "Late VNPay success IPN received after expiresAt=" + tx.getExpiresAt();
            int updated = transactionRepository.markReconciliationRequiredIfStatusIn(
                tx.getId(),
                EnumSet.of(PaymentTransactionStatus.PENDING),
                gatewayTxNo,
                gatewayRespCode,
                bankCode,
                payDate,
                truncate(note, 1000),
                now
            );
            if (updated != 1) {
                throw new IllegalStateException("Concurrent state change moving expired PENDING transaction to RECONCILIATION_REQUIRED: " + tx.getId());
            }
            log.warn("Moved expired PENDING txnRef={} to RECONCILIATION_REQUIRED", txnRef);
            return new VnPayIpnResponse("00", "Confirm Success");
        }

        AllocationValidationResult validation = validateTransactionAllocations(tx, orderId);
        if (!validation.valid()) {
            int updated = transactionRepository.markReconciliationRequiredIfStatusIn(
                tx.getId(),
                EnumSet.of(PaymentTransactionStatus.PENDING),
                gatewayTxNo,
                gatewayRespCode,
                bankCode,
                payDate,
                truncate(validation.reason(), 1000),
                now
            );
            if (updated != 1) {
                throw new IllegalStateException("Concurrent state change moving invalid allocation transaction to RECONCILIATION_REQUIRED: " + tx.getId());
            }
            log.warn("Moved txnRef={} to RECONCILIATION_REQUIRED: {}", txnRef, validation.reason());
            return new VnPayIpnResponse("00", "Confirm Success");
        }

        int txUpdated = transactionRepository.markSucceededIfPending(
            tx.getId(),
            gatewayTxNo,
            gatewayRespCode,
            bankCode,
            payDate,
            now,
            now
        );
        if (txUpdated != 1) {
            throw new IllegalStateException("Concurrent state change marking transaction SUCCEEDED: " + tx.getId());
        }

        String paymentNote = truncate(
            "VNPay IPN confirmed (txnRef=" + txnRef
                + (gatewayTxNo != null ? ", vnp_TransactionNo=" + gatewayTxNo : "")
                + ")",
            1000
        );
        List<Long> sortedPaymentIds = validation.paymentIds().stream()
            .sorted(Comparator.naturalOrder())
            .toList();
        for (Long paymentId : sortedPaymentIds) {
            int pUpdated = paymentRepository.markVnPayPaidIfPending(paymentId, now, "VNPAY", paymentNote);
            if (pUpdated != 1) {
                throw new IllegalStateException(
                    "Failed to mark Payment " + paymentId + " as PAID for txnRef=" + txnRef + "; rolling back"
                );
            }
        }

        log.info("VNPay IPN confirmed txnRef={} for orderId={} ({} payments marked PAID)",
            txnRef, orderId, sortedPaymentIds.size());
        return new VnPayIpnResponse("00", "Confirm Success");
    }

    @Transactional(readOnly = true)
    public VnPayReturnVerifyResponse verifyReturn(Long userId, Map<String, String> params) {
        if (!vnPayProperties.isConfigured()) {
            throw new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "VNPAY_NOT_CONFIGURED",
                "VNPay payment gateway is not configured"
            );
        }
        if (params == null || params.isEmpty()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VNPAY_RETURN",
                "Missing VNPay return parameters"
            );
        }

        String receivedHash = params.get("vnp_SecureHash");
        if (!vnPaySigner.verifySignature(params, receivedHash, vnPayProperties.getHashSecret())) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VNPAY_SIGNATURE",
                "Invalid VNPay return signature"
            );
        }

        String txnRef = trimToNull(params.get("vnp_TxnRef"));
        String tmnCode = trimToNull(params.get("vnp_TmnCode"));
        String amountStr = trimToNull(params.get("vnp_Amount"));
        if (txnRef == null || tmnCode == null || amountStr == null) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VNPAY_RETURN",
                "Missing required VNPay return parameters"
            );
        }
        if (!vnPayProperties.getTmnCode().equals(tmnCode)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VNPAY_MERCHANT",
                "VNPay merchant code mismatch"
            );
        }

        String currCode = trimToNull(params.get("vnp_CurrCode"));
        if (currCode != null && !vnPayProperties.getCurrCode().equalsIgnoreCase(currCode)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VNPAY_CURRENCY",
                "VNPay currency mismatch"
            );
        }

        long receivedVnpAmount;
        try {
            receivedVnpAmount = Long.parseLong(amountStr);
        } catch (NumberFormatException ex) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VNPAY_AMOUNT",
                "Invalid VNPay return amount"
            );
        }
        if (receivedVnpAmount <= 0) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VNPAY_AMOUNT",
                "Invalid VNPay return amount"
            );
        }

        PaymentTransaction tx = transactionRepository.findWithOrderAndUserByTxnRef(txnRef)
            .orElseThrow(() -> new ResourceNotFoundException(
                "PAYMENT_TRANSACTION_NOT_FOUND",
                "Payment transaction not found"
            ));

        if (!tx.getUser().getId().equals(userId)) {
            throw new AccessDeniedException("You do not have permission to view this payment transaction");
        }

        long expectedVnpAmount = vnPaySigner.toVnpAmount(tx.getAmount());
        if (receivedVnpAmount != expectedVnpAmount) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_VNPAY_AMOUNT",
                "VNPay return amount does not match transaction amount"
            );
        }

        PaymentTransactionStatus status = tx.getStatus();
        boolean confirmed = status == PaymentTransactionStatus.SUCCEEDED;
        boolean pending = status == PaymentTransactionStatus.PENDING;

        String statusMessage = switch (status) {
            case SUCCEEDED -> "Payment confirmed";
            case PENDING -> "Payment is pending confirmation from VNPay IPN";
            case FAILED -> "Payment failed";
            case EXPIRED -> "Payment transaction expired";
            case CANCELLED -> "Payment transaction was cancelled";
            case RECONCILIATION_REQUIRED -> "Payment requires manual reconciliation";
            case RECONCILED -> "Payment was reconciled";
        };

        return new VnPayReturnVerifyResponse(
            tx.getId(),
            tx.getOrder().getId(),
            tx.getOrder().getOrderCode(),
            tx.getTxnRef(),
            tx.getAmount(),
            status,
            tx.getOrder().getOrderStatus(),
            confirmed,
            pending,
            tx.getGatewayResponseCode(),
            tx.getPaidAt(),
            tx.getExpiresAt(),
            statusMessage
        );
    }

    private AllocationValidationResult validateTransactionAllocations(PaymentTransaction tx, Long orderId) {
        List<PaymentTransactionItem> items = transactionItemRepository.findByTransactionIdOrderByIdAsc(tx.getId());
        if (items.isEmpty()) {
            return AllocationValidationResult.invalid("Transaction has no allocation items");
        }

        Set<Long> seenSellerOrders = new HashSet<>();
        Set<Long> seenPayments = new HashSet<>();
        List<Long> paymentIds = new ArrayList<>(items.size());
        BigDecimal totalAllocated = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (PaymentTransactionItem item : items) {
            Long sellerOrderId = item.getSellerOrder().getId();
            Long paymentId = item.getPayment().getId();
            if (!seenSellerOrders.add(sellerOrderId) || !seenPayments.add(paymentId)) {
                return AllocationValidationResult.invalid("Duplicate SellerOrder or Payment in transaction allocations");
            }

            SellerOrder sellerOrder = sellerOrderRepository.findById(sellerOrderId).orElse(null);
            Payment payment = paymentRepository.findById(paymentId).orElse(null);
            if (sellerOrder == null || payment == null) {
                return AllocationValidationResult.invalid("Missing SellerOrder or Payment for allocation item");
            }
            if (!sellerOrder.getOrder().getId().equals(orderId)) {
                return AllocationValidationResult.invalid("SellerOrder " + sellerOrderId + " does not belong to order " + orderId);
            }
            if (!payment.getSellerOrder().getId().equals(sellerOrderId)) {
                return AllocationValidationResult.invalid("Payment " + paymentId + " does not match SellerOrder " + sellerOrderId);
            }
            if (sellerOrder.getStatus() == SellerOrderStatus.CANCELLED) {
                return AllocationValidationResult.invalid("SellerOrder " + sellerOrderId + " was already CANCELLED");
            }
            if (payment.getPaymentMethod() != PaymentMethod.VNPAY) {
                return AllocationValidationResult.invalid("Payment " + paymentId + " is not VNPAY");
            }
            if (payment.getPaymentStatus() != PaymentStatus.PENDING) {
                return AllocationValidationResult.invalid("Payment " + paymentId + " is no longer PENDING (status=" + payment.getPaymentStatus() + ")");
            }
            if (item.getAllocatedAmount() == null
                || item.getAllocatedAmount().compareTo(payment.getAmount()) != 0
                || payment.getAmount().compareTo(sellerOrder.getTotalAmount()) != 0) {
                return AllocationValidationResult.invalid("Allocated amount mismatch on SellerOrder " + sellerOrderId);
            }

            totalAllocated = totalAllocated.add(item.getAllocatedAmount());
            paymentIds.add(paymentId);
        }

        if (totalAllocated.compareTo(tx.getAmount()) != 0) {
            return AllocationValidationResult.invalid(
                "Total allocated amount " + totalAllocated + " does not match transaction amount " + tx.getAmount()
            );
        }

        return AllocationValidationResult.valid(paymentIds);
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

    private record AllocationValidationResult(boolean valid, String reason, List<Long> paymentIds) {
        static AllocationValidationResult valid(List<Long> paymentIds) {
            return new AllocationValidationResult(true, null, paymentIds);
        }

        static AllocationValidationResult invalid(String reason) {
            return new AllocationValidationResult(false, reason, List.of());
        }
    }

    private String generateUniqueTxnRef(Long orderId, LocalDateTime now) {
        String ts = VNP_DATE_FORMAT.format(now);
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return "VNP" + ts + "O" + orderId + suffix;
    }

    private String validateClientIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_CLIENT_IP",
                "Client IP address is required for VNPay payment"
            );
        }
        String trimmed = clientIp.trim();
        if (trimmed.length() > 45 || !isValidIpLiteral(trimmed)) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_CLIENT_IP",
                "Client IP address format is invalid for VNPay"
            );
        }
        return trimmed;
    }

    private boolean isValidIpLiteral(String ip) {
        boolean looksLikeIpv4 = ip.matches("^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$");
        if (looksLikeIpv4) {
            return true;
        }
        if (!ip.contains(":")) {
            return false;
        }
        // Only allow hex digits, colons, and dots (IPv4-mapped IPv6) so InetAddress.getByName never triggers DNS
        if (!ip.matches("^[0-9a-fA-F:.]+$")) {
            return false;
        }
        try {
            java.net.InetAddress.getByName(ip);
            return true;
        } catch (java.net.UnknownHostException ex) {
            return false;
        }
    }

    private record EligibleAllocation(SellerOrder sellerOrder, Payment payment, BigDecimal amount) {}
}
