package com.smartshop.modules.order.repository;

import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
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

    @Query("""
        SELECT oi.variant.product.id, COALESCE(SUM(oi.quantity), 0)
        FROM OrderItem oi
        WHERE oi.variant.product.id IN :productIds
          AND oi.sellerOrder.status = :deliveredStatus
          AND NOT EXISTS (
              SELECT 1 FROM ReturnRequest rr
              WHERE rr.sellerOrder.id = oi.sellerOrder.id
                AND rr.status = :refundedStatus
          )
        GROUP BY oi.variant.product.id
        """)
    List<Object[]> findNetDeliveredSoldCountsByProductIdIn(
        @Param("productIds") Collection<Long> productIds,
        @Param("deliveredStatus") SellerOrderStatus deliveredStatus,
        @Param("refundedStatus") ReturnRequestStatus refundedStatus
    );

    @Query("""
        SELECT CASE WHEN COUNT(oi) > 0 THEN true ELSE false END
        FROM OrderItem oi
        WHERE (:publicUrl IS NOT NULL AND oi.productImage = :publicUrl)
           OR oi.productImage LIKE CONCAT('%/', :storageKey)
        """)
    boolean existsByProductImageReference(
        @Param("publicUrl") String publicUrl,
        @Param("storageKey") String storageKey
    );

    @Query("""
        SELECT DISTINCT oi.productImage
        FROM OrderItem oi
        WHERE oi.productImage IN :urls
        """)
    List<String> findReferencedProductImages(@Param("urls") Collection<String> urls);

    @Query("SELECT COUNT(oi) FROM OrderItem oi WHERE oi.variant.product.id = :productId")
    long countByProductId(@Param("productId") Long productId);
}
