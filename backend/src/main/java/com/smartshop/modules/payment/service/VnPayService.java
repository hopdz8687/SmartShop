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
import com.smartshop.modules.payment.entity.PaymentProvider;
import com.smartshop.modules.payment.entity.PaymentTransaction;
import com.smartshop.modules.payment.entity.PaymentTransactionItem;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;
import com.smartshop.modules.payment.repository.PaymentTransactionItemRepository;
import com.smartshop.modules.payment.repository.PaymentTransactionRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class VnPayService {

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
        if (!vnPayProperties.isConfigured()) {
            throw new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "VNPAY_NOT_CONFIGURED",
                "VNPay payment gateway is not configured"
            );
        }

        Long orderId = request.getOrderId();
        // Lock Order first (standard lock order: Order -> PaymentTransaction)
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

        LocalDateTime now = LocalDateTime.now(APP_ZONE);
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
                "Order payment has already been confirmed"
            );
        }

        if (transactionRepository.existsByOrderIdAndStatus(orderId, PaymentTransactionStatus.PENDING)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PAYMENT_TRANSACTION_PENDING",
                "An active VNPay payment transaction is already pending for this order"
            );
        }

        List<SellerOrder> sellerOrders = sellerOrderRepository.findByOrderId(orderId);
        if (sellerOrders.isEmpty()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "NO_PAYABLE_AMOUNT",
                "Order has no seller orders to pay"
            );
        }

        List<Long> soIds = sellerOrders.stream().map(SellerOrder::getId).toList();
        Map<Long, Payment> paymentBySellerOrderId = new HashMap<>();
        for (Payment p : paymentRepository.findBySellerOrderIdIn(soIds)) {
            paymentBySellerOrderId.put(p.getSellerOrder().getId(), p);
        }

        boolean hasVnPayPayment = paymentBySellerOrderId.values().stream()
            .anyMatch(p -> p.getPaymentMethod() == PaymentMethod.VNPAY);
        if (!hasVnPayPayment) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_PAYMENT_METHOD",
                "This order does not use VNPay payment method"
            );
        }

        List<EligibleAllocation> allocations = new ArrayList<>();
        BigDecimal totalPayable = BigDecimal.ZERO;
        for (SellerOrder so : sellerOrders) {
            if (so.getStatus() == SellerOrderStatus.CANCELLED) {
                continue;
            }
            Payment payment = paymentBySellerOrderId.get(so.getId());
            if (payment == null) {
                continue;
            }
            if (payment.getPaymentMethod() == PaymentMethod.VNPAY
                && payment.getPaymentStatus() == PaymentStatus.PENDING) {
                BigDecimal amount = payment.getAmount().setScale(2, RoundingMode.HALF_UP);
                if (amount.compareTo(BigDecimal.ZERO) > 0) {
                    allocations.add(new EligibleAllocation(so, payment, amount));
                    totalPayable = totalPayable.add(amount);
                }
            }
        }

        if (allocations.isEmpty() || totalPayable.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "NO_PAYABLE_AMOUNT",
                "No pending payable amount remains for this order"
            );
        }

        totalPayable = totalPayable.setScale(2, RoundingMode.HALF_UP);
        long vnpAmount = vnPaySigner.toVnpAmount(totalPayable);

        LocalDateTime expiresAt = now.plusMinutes(vnPayProperties.getTransactionExpireMinutes());
        String txnRef = generateUniqueTxnRef(orderId, now);
        User customerRef = userRepository.getReferenceById(customerId);

        PaymentTransaction tx = transactionRepository.saveAndFlush(PaymentTransaction.builder()
            .order(order)
            .user(customerRef)
            .txnRef(txnRef)
            .provider(PaymentProvider.VNPAY)
            .amount(totalPayable)
            .status(PaymentTransactionStatus.PENDING)
            .reconciliationOutcome(ReconciliationOutcome.NONE)
            .expiresAt(expiresAt)
            .build());

        for (EligibleAllocation alloc : allocations) {
            transactionItemRepository.saveAndFlush(PaymentTransactionItem.builder()
                .transaction(tx)
                .sellerOrder(alloc.sellerOrder())
                .payment(alloc.payment())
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
        vnpParams.put("vnp_OrderInfo", "Thanh toan don hang " + order.getOrderCode());
        vnpParams.put("vnp_OrderType", vnPayProperties.getOrderType());
        vnpParams.put("vnp_Locale", vnPayProperties.getLocale());
        vnpParams.put("vnp_ReturnUrl", vnPayProperties.getReturnUrl());
        vnpParams.put("vnp_IpAddr", sanitizeIp(clientIp));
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

    private String generateUniqueTxnRef(Long orderId, LocalDateTime now) {
        String ts = VNP_DATE_FORMAT.format(now);
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return "VNP" + ts + "O" + orderId + suffix;
    }

    private String sanitizeIp(String clientIp) {
        if (clientIp == null || clientIp.isBlank()) {
            return "127.0.0.1";
        }
        String first = clientIp.split(",")[0].trim();
        if (first.contains(":")) {
            return "127.0.0.1";
        }
        return first.length() > 45 ? first.substring(0, 45) : first;
    }

    private record EligibleAllocation(SellerOrder sellerOrder, Payment payment, BigDecimal amount) {}
}
