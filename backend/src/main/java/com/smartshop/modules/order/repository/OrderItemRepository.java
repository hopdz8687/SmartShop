package com.smartshop.modules.order.repository;

import com.smartshop.modules.order.entity.OrderItem;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    List<OrderItem> findBySellerOrderIdOrderByIdAsc(Long sellerOrderId);

    List<OrderItem> findBySellerOrderIdInOrderByIdAsc(List<Long> sellerOrderIds);

    @EntityGraph(attributePaths = {"variant", "variant.product"})
    List<OrderItem> findWithVariantAndProductBySellerOrderIdInOrderByIdAsc(List<Long> sellerOrderIds);

    @EntityGraph(attributePaths = {
        "sellerOrder",
        "sellerOrder.order",
        "sellerOrder.order.user",
        "variant",
        "variant.product"
    })
    @Query("SELECT oi FROM OrderItem oi WHERE oi.id = :id")
    Optional<OrderItem> findWithOrderContextById(@Param("id") Long id);
}
