package com.smartshop.modules.shipment.repository;

import com.smartshop.modules.shipment.entity.Shipment;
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

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    @EntityGraph(attributePaths = {"sellerOrder", "sellerOrder.store", "sellerOrder.order", "provider"})
    Optional<Shipment> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"sellerOrder", "provider"})
    Optional<Shipment> findWithDetailsBySellerOrderId(Long sellerOrderId);

    boolean existsBySellerOrderId(Long sellerOrderId);

    @EntityGraph(attributePaths = {"provider"})
    List<Shipment> findBySellerOrderIdIn(List<Long> sellerOrderIds);

    @EntityGraph(attributePaths = {"sellerOrder", "sellerOrder.store", "sellerOrder.order", "provider"})
    @Query("""
        SELECT s FROM Shipment s
        WHERE s.shipmentStatus <> com.smartshop.modules.shipment.entity.ShipmentStatus.DELIVERED
          AND s.sellerOrder.status = com.smartshop.modules.order.entity.SellerOrderStatus.SHIPPED
          AND (:keyword IS NULL OR LOWER(s.sellerOrder.sellerOrderCode) LIKE LOWER(CONCAT('%', :keyword, '%')))
        """)
    Page<Shipment> findPendingDelivery(@Param("keyword") String keyword, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE Shipment s
        SET s.shipmentStatus = 'DELIVERED',
            s.deliveredAt = :now,
            s.updatedAt = :now
        WHERE s.id = :id
          AND s.shipmentStatus IN ('PENDING', 'PICKED_UP', 'IN_TRANSIT', 'OUT_FOR_DELIVERY')
        """)
    int markDeliveredIfInProgress(@Param("id") Long id, @Param("now") LocalDateTime now);
}
