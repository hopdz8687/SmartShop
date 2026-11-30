package com.smartshop.modules.payment.repository;

import com.smartshop.modules.payment.entity.PaymentTransaction;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    Optional<PaymentTransaction> findByTxnRef(String txnRef);

    boolean existsByOrderIdAndStatus(Long orderId, PaymentTransactionStatus status);

    boolean existsByOrderIdAndStatusIn(Long orderId, Collection<PaymentTransactionStatus> statuses);

    boolean existsByOrderIdAndStatusAndReconciliationOutcome(
        Long orderId,
        PaymentTransactionStatus status,
        ReconciliationOutcome outcome
    );

    List<PaymentTransaction> findByOrderIdOrderByCreatedAtDescIdDesc(Long orderId);
}
