package com.smartshop.modules.order.repository;

import com.smartshop.modules.order.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findBySellerOrderId(Long sellerOrderId);

    java.util.List<Payment> findBySellerOrderIdIn(java.util.List<Long> sellerOrderIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Payment p
        SET p.paymentStatus = 'CANCELLED', p.updatedAt = :now
        WHERE p.sellerOrder.id = :sellerOrderId
          AND p.paymentStatus = 'PENDING'
        """)
    int cancelPendingPayment(@Param("sellerOrderId") Long sellerOrderId, @Param("now") LocalDateTime now);
}
