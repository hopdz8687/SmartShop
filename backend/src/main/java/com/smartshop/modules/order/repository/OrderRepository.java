package com.smartshop.modules.order.repository;

import com.smartshop.modules.order.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByIdAndUserId(Long id, Long userId);

    Page<Order> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    boolean existsByOrderCode(String orderCode);

    @Query(value = "SELECT id FROM orders WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Long> lockByIdForUpdate(@Param("id") Long id);

    @Query("""
        SELECT DISTINCT o.id
        FROM Order o
        JOIN SellerOrder so ON so.order.id = o.id
        JOIN Payment p ON p.sellerOrder.id = so.id
        WHERE o.orderStatus <> com.smartshop.modules.order.entity.OrderStatus.CANCELLED
          AND o.createdAt < :cutoff
          AND so.status = com.smartshop.modules.order.entity.SellerOrderStatus.PENDING
          AND p.paymentMethod = com.smartshop.modules.order.entity.PaymentMethod.VNPAY
          AND p.paymentStatus = com.smartshop.modules.order.entity.PaymentStatus.PENDING
        ORDER BY o.id ASC
        """)
    List<Long> findExpiredVnPayOrderIds(@Param("cutoff") LocalDateTime cutoff, Pageable pageable);
}
