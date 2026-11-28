package com.smartshop.modules.order.repository;

import com.smartshop.modules.order.entity.Payment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findBySellerOrderId(Long sellerOrderId);

    @EntityGraph(attributePaths = {"sellerOrder"})
    Optional<Payment> findWithSellerOrderById(Long id);

    java.util.List<Payment> findBySellerOrderIdIn(java.util.List<Long> sellerOrderIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Payment p
        SET p.paymentStatus = 'CANCELLED', p.updatedAt = :now
        WHERE p.sellerOrder.id = :sellerOrderId
          AND p.paymentStatus = 'PENDING'
        """)
    int cancelPendingPayment(@Param("sellerOrderId") Long sellerOrderId, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Payment p
        SET p.paymentStatus = 'PAID',
            p.paidAt = :now,
            p.collectedBy = :collectedBy,
            p.note = :note,
            p.updatedAt = :now
        WHERE p.id = :id
          AND p.paymentStatus = 'PENDING'
        """)
    int markPaidIfPendingAndDelivered(
        @Param("id") Long id,
        @Param("now") LocalDateTime now,
        @Param("collectedBy") String collectedBy,
        @Param("note") String note
    );
}
