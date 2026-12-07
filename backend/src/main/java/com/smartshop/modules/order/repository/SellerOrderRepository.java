package com.smartshop.modules.order.repository;

import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface SellerOrderRepository extends JpaRepository<SellerOrder, Long> {

    @EntityGraph(attributePaths = {"store"})
    List<SellerOrder> findWithStoreByOrderIdOrderByIdAsc(Long orderId);

    @EntityGraph(attributePaths = {"store"})
    List<SellerOrder> findWithStoreByOrderIdInOrderByIdAsc(List<Long> orderIds);

    @EntityGraph(attributePaths = {"store", "order"})
    Page<SellerOrder> findByStoreIdOrderByCreatedAtDesc(Long storeId, Pageable pageable);

    @EntityGraph(attributePaths = {"store", "order"})
    Page<SellerOrder> findByStoreIdAndStatusInOrderByCreatedAtDesc(
        Long storeId,
        List<SellerOrderStatus> statuses,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"store", "order"})
    Optional<SellerOrder> findWithOrderAndStoreById(Long id);

    @EntityGraph(attributePaths = {"store", "order"})
    @Query(
        value = "SELECT so FROM SellerOrder so WHERE so.order.user.id = :userId ORDER BY so.order.createdAt DESC, so.id ASC",
        countQuery = "SELECT COUNT(so.id) FROM SellerOrder so WHERE so.order.user.id = :userId"
    )
    Page<SellerOrder> findCustomerHistoryAll(@Param("userId") Long userId, Pageable pageable);

    @EntityGraph(attributePaths = {"store", "order"})
    @Query(
        value = "SELECT so FROM SellerOrder so WHERE so.order.user.id = :userId AND so.status IN :statuses ORDER BY so.order.createdAt DESC, so.id ASC",
        countQuery = "SELECT COUNT(so.id) FROM SellerOrder so WHERE so.order.user.id = :userId AND so.status IN :statuses"
    )
    Page<SellerOrder> findCustomerHistoryByStatuses(
        @Param("userId") Long userId,
        @Param("statuses") List<SellerOrderStatus> statuses,
        Pageable pageable
    );

    @Query("""
        SELECT so.status, COUNT(so.id)
        FROM SellerOrder so
        WHERE so.order.user.id = :userId
        GROUP BY so.status
        """)
    List<Object[]> countByStatusForUser(@Param("userId") Long userId);

    @Query("""
        SELECT so.status, COUNT(so.id)
        FROM SellerOrder so
        WHERE so.store.id = :storeId
        GROUP BY so.status
        """)
    List<Object[]> countByStatusForStore(@Param("storeId") Long storeId);

    @Query("""
        SELECT so.order.id, COUNT(so.id)
        FROM SellerOrder so
        WHERE so.order.id IN :orderIds
        GROUP BY so.order.id
        """)
    List<Object[]> countByOrderIdIn(@Param("orderIds") List<Long> orderIds);

    @Query(value = "SELECT id FROM seller_orders WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Long> lockByIdForUpdate(@Param("id") Long id);

    List<SellerOrder> findByOrderId(Long orderId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE SellerOrder so
        SET so.status = :targetStatus, so.updatedAt = :now
        WHERE so.id = :id
          AND so.store.id = :storeId
          AND so.status = :expectedStatus
        """)
    int transitionStatusIfExpected(
        @Param("id") Long id,
        @Param("storeId") Long storeId,
        @Param("expectedStatus") SellerOrderStatus expectedStatus,
        @Param("targetStatus") SellerOrderStatus targetStatus,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE SellerOrder so
        SET so.status = 'CANCELLED',
            so.cancelledByUser = :cancelledBy,
            so.cancelledAt = :now,
            so.cancellationReason = :reason,
            so.updatedAt = :now
        WHERE so.id = :id
          AND so.status IN :allowedStatuses
        """)
    int cancelIfStatusIn(
        @Param("id") Long id,
        @Param("allowedStatuses") List<SellerOrderStatus> allowedStatuses,
        @Param("cancelledBy") User cancelledBy,
        @Param("now") LocalDateTime now,
        @Param("reason") String reason
    );

    boolean existsBySellerOrderCode(String sellerOrderCode);
}
