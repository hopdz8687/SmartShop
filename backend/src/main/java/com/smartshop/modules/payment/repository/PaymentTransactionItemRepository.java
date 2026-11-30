package com.smartshop.modules.payment.repository;

import com.smartshop.modules.payment.entity.PaymentTransactionItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PaymentTransactionItemRepository extends JpaRepository<PaymentTransactionItem, Long> {

    List<PaymentTransactionItem> findByTransactionIdOrderByIdAsc(Long transactionId);

    @Query("""
        SELECT pti FROM PaymentTransactionItem pti
        JOIN FETCH pti.sellerOrder so
        JOIN FETCH so.store s
        JOIN FETCH pti.payment p
        WHERE pti.transaction.id = :transactionId
        ORDER BY pti.id ASC
        """)
    List<PaymentTransactionItem> findDetailedByTransactionId(@Param("transactionId") Long transactionId);
}
