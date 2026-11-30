package com.smartshop.modules.payment.repository;

import com.smartshop.modules.payment.entity.PaymentTransactionItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentTransactionItemRepository extends JpaRepository<PaymentTransactionItem, Long> {

    List<PaymentTransactionItem> findByTransactionIdOrderByIdAsc(Long transactionId);
}
