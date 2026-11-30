package com.smartshop.modules.payment.job;

import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.PaymentRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.order.service.OrderService;
import com.smartshop.modules.payment.config.VnPayProperties;
import com.smartshop.modules.payment.entity.PaymentTransaction;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;
import com.smartshop.modules.payment.repository.PaymentTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class VnPayOrderExpirationJob {

    private static final Logger log = LoggerFactory.getLogger(VnPayOrderExpirationJob.class);

    private final OrderRepository orderRepository;
    private final SellerOrderRepository sellerOrderRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentTransactionRepository transactionRepository;
    private final OrderService orderService;
    private final VnPayProperties vnPayProperties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final boolean enabled;
    private final int batchSize;

    public VnPayOrderExpirationJob(
        OrderRepository orderRepository,
        SellerOrderRepository sellerOrderRepository,
        PaymentRepository paymentRepository,
        PaymentTransactionRepository transactionRepository,
        OrderService orderService,
        VnPayProperties vnPayProperties,
        TransactionTemplate transactionTemplate,
        Clock vnpayClock,
        @Value("${app.vnpay.order-expiration-job.enabled:true}") boolean enabled,
        @Value("${app.vnpay.order-expiration-job.batch-size:100}") int batchSize
    ) {
        this.orderRepository = orderRepository;
        this.sellerOrderRepository = sellerOrderRepository;
        this.paymentRepository = paymentRepository;
        this.transactionRepository = transactionRepository;
        this.orderService = orderService;
        this.vnPayProperties = vnPayProperties;
        this.transactionTemplate = transactionTemplate;
        this.clock = vnpayClock;
        this.enabled = enabled;
        this.batchSize = Math.max(1, batchSize);
    }

    @Scheduled(fixedDelayString = "${app.vnpay.order-expiration-job.fixed-delay-ms:60000}")
    public void runScheduledOrderExpiration() {
        if (!enabled) {
            return;
        }
        expireUnpaidOrders(clock);
    }

    public int expireUnpaidOrders() {
        return expireUnpaidOrders(clock);
    }

    public int expireUnpaidOrders(Clock targetClock) {
        LocalDateTime now = LocalDateTime.now(targetClock);
        LocalDateTime cutoff = now.minusMinutes(vnPayProperties.getOrderExpireMinutes());

        List<Long> candidateOrderIds = orderRepository.findExpiredVnPayOrderIds(
            cutoff,
            PageRequest.of(0, batchSize)
        );
        if (candidateOrderIds.isEmpty()) {
            log.debug("VNPay order expiration job scanned 0 candidate orders at {}", now);
            return 0;
        }

        int totalCancelledSellerOrders = 0;
        for (Long orderId : candidateOrderIds) {
            try {
                Integer cancelled = transactionTemplate.execute(status -> processOrderExpiration(orderId, now));
                if (cancelled != null) {
                    totalCancelledSellerOrders += cancelled;
                }
            } catch (RuntimeException ex) {
                log.error("VNPay order expiration job failed for orderId={}", orderId, ex);
            }
        }

        log.info(
            "VNPay order expiration job scanned {} candidate order(s) and cancelled {} seller order(s) at {}",
            candidateOrderIds.size(),
            totalCancelledSellerOrders,
            now
        );
        return totalCancelledSellerOrders;
    }

    private int processOrderExpiration(Long orderId, LocalDateTime now) {
        // 1. Lock parent Order first (Order -> PaymentTransaction -> SellerOrder/Payment)
        if (orderRepository.lockByIdForUpdate(orderId).isEmpty()) {
            return 0;
        }

        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null || order.getOrderStatus() == OrderStatus.CANCELLED) {
            return 0;
        }

        LocalDateTime deadline = order.getCreatedAt().plusMinutes(vnPayProperties.getOrderExpireMinutes());
        if (!now.isAfter(deadline)) {
            return 0;
        }

        // 2. Close any expired PENDING transactions of this Order first
        transactionRepository.expirePendingByOrderId(orderId, now);

        // 3. Re-read all PaymentTransactions of this Order under the lock and check blocking rules
        List<PaymentTransaction> txs = transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(orderId);
        boolean hasReconciledNonSettled = false;
        for (PaymentTransaction tx : txs) {
            PaymentTransactionStatus txStatus = tx.getStatus();
            if (txStatus == PaymentTransactionStatus.PENDING
                || txStatus == PaymentTransactionStatus.SUCCEEDED
                || txStatus == PaymentTransactionStatus.RECONCILIATION_REQUIRED) {
                return 0;
            }
            if (txStatus == PaymentTransactionStatus.RECONCILED) {
                if (tx.getReconciliationOutcome() != ReconciliationOutcome.REFUNDED_TO_CUSTOMER
                    && tx.getReconciliationOutcome() != ReconciliationOutcome.DUPLICATE_OR_INVALID) {
                    return 0;
                }
                hasReconciledNonSettled = true;
            }
        }

        // 4. Verify all Payments of this Order are VNPAY and none is PAID
        List<SellerOrder> sellerOrders = sellerOrderRepository.findByOrderId(orderId);
        if (sellerOrders.isEmpty()) {
            return 0;
        }
        List<Long> soIds = sellerOrders.stream().map(SellerOrder::getId).toList();
        List<Payment> payments = paymentRepository.findBySellerOrderIdIn(soIds);
        for (Payment p : payments) {
            if (p.getPaymentMethod() != PaymentMethod.VNPAY || p.getPaymentStatus() == PaymentStatus.PAID) {
                return 0;
            }
        }

        String reason = hasReconciledNonSettled ? "Payment closed after reconciliation" : "Payment expired";
        return orderService.cancelExpiredUnpaidSellerOrders(orderId, now, reason);
    }
}
