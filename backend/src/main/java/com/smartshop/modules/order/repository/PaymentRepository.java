package com.smartshop.modules.order.repository;

import com.smartshop.modules.order.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    @EntityGraph(attributePaths = {"sellerOrder", "sellerOrder.store", "sellerOrder.order"})
    @Query("""
        SELECT p FROM Payment p
        WHERE p.paymentMethod = com.smartshop.modules.order.entity.PaymentMethod.COD
          AND p.paymentStatus = com.smartshop.modules.order.entity.PaymentStatus.PENDING
          AND p.sellerOrder.status = com.smartshop.modules.order.entity.SellerOrderStatus.DELIVERED
          AND (:keyword IS NULL OR LOWER(p.sellerOrder.sellerOrderCode) LIKE LOWER(CONCAT('%', :keyword, '%')))
        """)
    Page<Payment> findPendingCodPayments(@Param("keyword") String keyword, Pageable pageable);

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
          AND p.paymentMethod = 'VNPAY'
        """)
    int markVnPayPaidIfPending(
        @Param("id") Long id,
        @Param("now") LocalDateTime now,
        @Param("collectedBy") String collectedBy,
        @Param("note") String note
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Payment p
        SET p.paymentStatus = 'REFUNDED',
            p.updatedAt = :now
        WHERE p.sellerOrder.id = :sellerOrderId
          AND p.paymentStatus = 'PAID'
        """)
    int markRefundedIfPaid(
        @Param("sellerOrderId") Long sellerOrderId,
        @Param("now") LocalDateTime now
    );
}
