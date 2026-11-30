package com.smartshop.modules.payment.job;

import com.smartshop.modules.order.repository.OrderRepository;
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
public class VnPayTransactionExpirationJob {

    private static final Logger log = LoggerFactory.getLogger(VnPayTransactionExpirationJob.class);

    private final PaymentTransactionRepository transactionRepository;
    private final OrderRepository orderRepository;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;
    private final int batchSize;

    public VnPayTransactionExpirationJob(
        PaymentTransactionRepository transactionRepository,
        OrderRepository orderRepository,
        TransactionTemplate transactionTemplate,
        Clock vnpayClock,
        @Value("${app.vnpay.expiration-job.batch-size:100}") int batchSize
    ) {
        this.transactionRepository = transactionRepository;
        this.orderRepository = orderRepository;
        this.transactionTemplate = transactionTemplate;
        this.clock = vnpayClock;
        this.batchSize = Math.max(1, batchSize);
    }

    @Scheduled(fixedDelayString = "${app.vnpay.expiration-job.fixed-delay-ms:60000}")
    public void runScheduledExpiration() {
        expirePendingTransactions(clock);
    }

    public int expirePendingTransactions() {
        return expirePendingTransactions(clock);
    }

    public int expirePendingTransactions(Clock targetClock) {
        LocalDateTime now = LocalDateTime.now(targetClock);
        List<Long> candidateOrderIds = transactionRepository.findDistinctOrderIdsWithExpiredPendingTransactions(
            now,
            PageRequest.of(0, batchSize)
        );
        if (candidateOrderIds.isEmpty()) {
            log.debug("VNPay expiration job scanned 0 candidate orders at {}", now);
            return 0;
        }

        int totalExpired = 0;
        for (Long orderId : candidateOrderIds) {
            try {
                Integer updated = transactionTemplate.execute(status -> {
                    if (orderRepository.lockByIdForUpdate(orderId).isEmpty()) {
                        return 0;
                    }
                    return transactionRepository.expirePendingByOrderId(orderId, now);
                });
                if (updated != null) {
                    totalExpired += updated;
                }
            } catch (RuntimeException ex) {
                log.error("VNPay expiration job failed for orderId={}", orderId, ex);
            }
        }

        log.info(
            "VNPay expiration job scanned {} candidate order(s) and expired {} pending transaction(s) at {}",
            candidateOrderIds.size(),
            totalExpired,
            now
        );
        return totalExpired;
    }
}
