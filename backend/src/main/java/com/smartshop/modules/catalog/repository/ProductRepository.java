package com.smartshop.modules.catalog.repository;

import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

public interface ProductRepository extends JpaRepository<Product, Long> {

    boolean existsByStoreIdAndSlug(Long storeId, String slug);

    @EntityGraph(attributePaths = {"store", "category"})
    Optional<Product> findWithDetailsByIdAndDeletedAtIsNull(Long id);

    @EntityGraph(attributePaths = {"store", "store.user", "category", "priorityUpdatedBy"})
    Optional<Product> findWithDetailsById(Long id);

    @Query(value = "SELECT * FROM products WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Product> lockByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"store", "category"})
    @Query("""
        SELECT p FROM Product p
        WHERE p.id = :id
          AND p.deletedAt IS NULL
          AND p.status = 'ACTIVE'
          AND p.store.deletedAt IS NULL
          AND p.store.status = 'ACTIVE'
          AND p.store.user.deletedAt IS NULL
          AND p.store.user.status = 'ACTIVE'
          AND p.category.status = 'ACTIVE'
        """)
    Optional<Product> findActivePublicById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"store", "category"})
    Page<Product> findByStoreIdAndDeletedAtIsNullOrderByCreatedAtDesc(Long storeId, Pageable pageable);

    @EntityGraph(attributePaths = {"store", "store.user", "category"})
    @Query("""
        SELECT p FROM Product p
        WHERE ((:deletedOnly = true AND p.deletedAt IS NOT NULL)
               OR (:deletedOnly = false AND (:includeDeleted = true OR p.deletedAt IS NULL)))
          AND (:status IS NULL OR p.status = :status)
          AND (:storeId IS NULL OR p.store.id = :storeId)
          AND (:categoryId IS NULL OR p.category.id = :categoryId)
          AND (:pinnedOnly IS NULL
               OR (:pinnedOnly = true AND (p.pinned = true OR p.priorityLevel > 0) AND (p.priorityUntil IS NULL OR p.priorityUntil > :now) AND p.deletedAt IS NULL)
               OR (:pinnedOnly = false AND NOT ((p.pinned = true OR p.priorityLevel > 0) AND (p.priorityUntil IS NULL OR p.priorityUntil > :now) AND p.deletedAt IS NULL)))
          AND (:keyword IS NULL
               OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR (p.brand IS NOT NULL AND LOWER(p.brand) LIKE LOWER(CONCAT('%', :keyword, '%')))
               OR LOWER(p.store.storeName) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR EXISTS (
                   SELECT 1 FROM ProductVariant pv
                   WHERE pv.product = p
                     AND LOWER(pv.sku) LIKE LOWER(CONCAT('%', :keyword, '%'))
               ))
        """)
    Page<Product> findAllForAdminFiltered(
        @Param("status") ProductStatus status,
        @Param("storeId") Long storeId,
        @Param("categoryId") Long categoryId,
        @Param("keyword") String keyword,
        @Param("includeDeleted") boolean includeDeleted,
        @Param("deletedOnly") boolean deletedOnly,
        @Param("pinnedOnly") Boolean pinnedOnly,
        @Param("now") LocalDateTime now,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"store", "store.user", "category"})
    @Query("""
        SELECT p FROM Product p
        WHERE ((:deletedOnly = true AND p.deletedAt IS NOT NULL)
               OR (:deletedOnly = false AND (:includeDeleted = true OR p.deletedAt IS NULL)))
          AND (:status IS NULL OR p.status = :status)
          AND (:storeId IS NULL OR p.store.id = :storeId)
          AND (:categoryId IS NULL OR p.category.id = :categoryId)
          AND (:pinnedOnly IS NULL
               OR (:pinnedOnly = true AND (p.pinned = true OR p.priorityLevel > 0) AND (p.priorityUntil IS NULL OR p.priorityUntil > :now) AND p.deletedAt IS NULL)
               OR (:pinnedOnly = false AND NOT ((p.pinned = true OR p.priorityLevel > 0) AND (p.priorityUntil IS NULL OR p.priorityUntil > :now) AND p.deletedAt IS NULL)))
          AND (:keyword IS NULL
               OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR (p.brand IS NOT NULL AND LOWER(p.brand) LIKE LOWER(CONCAT('%', :keyword, '%')))
               OR LOWER(p.store.storeName) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR EXISTS (
                   SELECT 1 FROM ProductVariant pv
                   WHERE pv.product = p
                     AND LOWER(pv.sku) LIKE LOWER(CONCAT('%', :keyword, '%'))
               ))
        ORDER BY
          CASE WHEN p.deletedAt IS NULL AND p.pinned = true AND (p.priorityUntil IS NULL OR p.priorityUntil > :now) THEN 1 ELSE 0 END DESC,
          CASE WHEN p.deletedAt IS NULL AND p.priorityLevel > 0 AND (p.priorityUntil IS NULL OR p.priorityUntil > :now) THEN p.priorityLevel ELSE 0 END DESC,
          p.createdAt DESC,
          p.id DESC
        """)
    Page<Product> findAllForAdminFilteredOrderByPriority(
        @Param("status") ProductStatus status,
        @Param("storeId") Long storeId,
        @Param("categoryId") Long categoryId,
        @Param("keyword") String keyword,
        @Param("includeDeleted") boolean includeDeleted,
        @Param("deletedOnly") boolean deletedOnly,
        @Param("pinnedOnly") Boolean pinnedOnly,
        @Param("now") LocalDateTime now,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"store", "category"})
    @Query("""
        SELECT p FROM Product p
        WHERE p.deletedAt IS NULL
          AND (:status IS NULL OR p.status = :status)
          AND (:storeId IS NULL OR p.store.id = :storeId)
          AND (:categoryId IS NULL OR p.category.id = :categoryId)
        ORDER BY p.createdAt DESC
        """)
    Page<Product> findAllForAdmin(
        @Param("status") ProductStatus status,
        @Param("storeId") Long storeId,
        @Param("categoryId") Long categoryId,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"store", "category"})
    java.util.List<Product> findWithDetailsByIdIn(java.util.List<Long> ids);

    @Query(
        value = """
            SELECT p.id FROM Product p
            WHERE p.deletedAt IS NULL
              AND p.status = 'ACTIVE'
              AND p.store.deletedAt IS NULL
              AND p.store.status = 'ACTIVE'
              AND p.store.user.deletedAt IS NULL
              AND p.store.user.status = 'ACTIVE'
              AND p.category.status = 'ACTIVE'
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
              AND (:storeId IS NULL OR p.store.id = :storeId)
              AND (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR (p.brand IS NOT NULL AND LOWER(p.brand) LIKE LOWER(CONCAT('%', :keyword, '%'))))
              AND ((:minPrice IS NULL AND :maxPrice IS NULL) OR EXISTS (
                  SELECT 1 FROM ProductVariant vp
                  WHERE vp.product = p
                    AND vp.status = 'ACTIVE'
                    AND (:minPrice IS NULL OR vp.price >= :minPrice)
                    AND (:maxPrice IS NULL OR vp.price <= :maxPrice)
              ))
            ORDER BY
              CASE WHEN p.pinned = true AND (p.priorityUntil IS NULL OR p.priorityUntil > :now) THEN 1 ELSE 0 END DESC,
              CASE WHEN p.priorityLevel > 0 AND (p.priorityUntil IS NULL OR p.priorityUntil > :now) THEN p.priorityLevel ELSE 0 END DESC,
              p.createdAt DESC,
              p.id DESC
            """,
        countQuery = """
            SELECT COUNT(p.id) FROM Product p
            WHERE p.deletedAt IS NULL
              AND p.status = 'ACTIVE'
              AND p.store.deletedAt IS NULL
              AND p.store.status = 'ACTIVE'
              AND p.store.user.deletedAt IS NULL
              AND p.store.user.status = 'ACTIVE'
              AND p.category.status = 'ACTIVE'
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
              AND (:storeId IS NULL OR p.store.id = :storeId)
              AND (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR (p.brand IS NOT NULL AND LOWER(p.brand) LIKE LOWER(CONCAT('%', :keyword, '%'))))
              AND ((:minPrice IS NULL AND :maxPrice IS NULL) OR EXISTS (
                  SELECT 1 FROM ProductVariant vp
                  WHERE vp.product = p
                    AND vp.status = 'ACTIVE'
                    AND (:minPrice IS NULL OR vp.price >= :minPrice)
                    AND (:maxPrice IS NULL OR vp.price <= :maxPrice)
              ))
            """
    )
    Page<Long> searchPublicProductIdsNewest(
        @Param("keyword") String keyword,
        @Param("categoryId") Long categoryId,
        @Param("storeId") Long storeId,
        @Param("minPrice") BigDecimal minPrice,
        @Param("maxPrice") BigDecimal maxPrice,
        @Param("now") LocalDateTime now,
        Pageable pageable
    );

    default Page<Long> searchPublicProductIdsNewest(
        String keyword,
        Long categoryId,
        Long storeId,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        Pageable pageable
    ) {
        return searchPublicProductIdsNewest(
            keyword,
            categoryId,
            storeId,
            minPrice,
            maxPrice,
            LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")),
            pageable
        );
    }

    @Query(
        value = """
            SELECT p.id FROM Product p
            JOIN ProductVariant v ON v.product = p AND v.status = 'ACTIVE'
            WHERE p.deletedAt IS NULL
              AND p.status = 'ACTIVE'
              AND p.store.deletedAt IS NULL
              AND p.store.status = 'ACTIVE'
              AND p.store.user.deletedAt IS NULL
              AND p.store.user.status = 'ACTIVE'
              AND p.category.status = 'ACTIVE'
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
              AND (:storeId IS NULL OR p.store.id = :storeId)
              AND (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR (p.brand IS NOT NULL AND LOWER(p.brand) LIKE LOWER(CONCAT('%', :keyword, '%'))))
              AND ((:minPrice IS NULL AND :maxPrice IS NULL) OR EXISTS (
                  SELECT 1 FROM ProductVariant vp
                  WHERE vp.product = p
                    AND vp.status = 'ACTIVE'
                    AND (:minPrice IS NULL OR vp.price >= :minPrice)
                    AND (:maxPrice IS NULL OR vp.price <= :maxPrice)
              ))
            GROUP BY p.id, p.createdAt
            ORDER BY MIN(v.price) ASC, p.createdAt DESC
            """,
        countQuery = """
            SELECT COUNT(DISTINCT p.id) FROM Product p
            JOIN ProductVariant v ON v.product = p AND v.status = 'ACTIVE'
            WHERE p.deletedAt IS NULL
              AND p.status = 'ACTIVE'
              AND p.store.deletedAt IS NULL
              AND p.store.status = 'ACTIVE'
              AND p.store.user.deletedAt IS NULL
              AND p.store.user.status = 'ACTIVE'
              AND p.category.status = 'ACTIVE'
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
              AND (:storeId IS NULL OR p.store.id = :storeId)
              AND (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR (p.brand IS NOT NULL AND LOWER(p.brand) LIKE LOWER(CONCAT('%', :keyword, '%'))))
              AND ((:minPrice IS NULL AND :maxPrice IS NULL) OR EXISTS (
                  SELECT 1 FROM ProductVariant vp
                  WHERE vp.product = p
                    AND vp.status = 'ACTIVE'
                    AND (:minPrice IS NULL OR vp.price >= :minPrice)
                    AND (:maxPrice IS NULL OR vp.price <= :maxPrice)
              ))
            """
    )
    Page<Long> searchPublicProductIdsPriceAsc(
        @Param("keyword") String keyword,
        @Param("categoryId") Long categoryId,
        @Param("storeId") Long storeId,
        @Param("minPrice") BigDecimal minPrice,
        @Param("maxPrice") BigDecimal maxPrice,
        Pageable pageable
    );

    @Query(
        value = """
            SELECT p.id FROM Product p
            JOIN ProductVariant v ON v.product = p AND v.status = 'ACTIVE'
            WHERE p.deletedAt IS NULL
              AND p.status = 'ACTIVE'
              AND p.store.deletedAt IS NULL
              AND p.store.status = 'ACTIVE'
              AND p.store.user.deletedAt IS NULL
              AND p.store.user.status = 'ACTIVE'
              AND p.category.status = 'ACTIVE'
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
              AND (:storeId IS NULL OR p.store.id = :storeId)
              AND (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR (p.brand IS NOT NULL AND LOWER(p.brand) LIKE LOWER(CONCAT('%', :keyword, '%'))))
              AND ((:minPrice IS NULL AND :maxPrice IS NULL) OR EXISTS (
                  SELECT 1 FROM ProductVariant vp
                  WHERE vp.product = p
                    AND vp.status = 'ACTIVE'
                    AND (:minPrice IS NULL OR vp.price >= :minPrice)
                    AND (:maxPrice IS NULL OR vp.price <= :maxPrice)
              ))
            GROUP BY p.id, p.createdAt
            ORDER BY MIN(v.price) DESC, p.createdAt DESC
            """,
        countQuery = """
            SELECT COUNT(DISTINCT p.id) FROM Product p
            JOIN ProductVariant v ON v.product = p AND v.status = 'ACTIVE'
            WHERE p.deletedAt IS NULL
              AND p.status = 'ACTIVE'
              AND p.store.deletedAt IS NULL
              AND p.store.status = 'ACTIVE'
              AND p.store.user.deletedAt IS NULL
              AND p.store.user.status = 'ACTIVE'
              AND p.category.status = 'ACTIVE'
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
              AND (:storeId IS NULL OR p.store.id = :storeId)
              AND (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR (p.brand IS NOT NULL AND LOWER(p.brand) LIKE LOWER(CONCAT('%', :keyword, '%'))))
              AND ((:minPrice IS NULL AND :maxPrice IS NULL) OR EXISTS (
                  SELECT 1 FROM ProductVariant vp
                  WHERE vp.product = p
                    AND vp.status = 'ACTIVE'
                    AND (:minPrice IS NULL OR vp.price >= :minPrice)
                    AND (:maxPrice IS NULL OR vp.price <= :maxPrice)
              ))
            """
    )
    Page<Long> searchPublicProductIdsPriceDesc(
        @Param("keyword") String keyword,
        @Param("categoryId") Long categoryId,
        @Param("storeId") Long storeId,
        @Param("minPrice") BigDecimal minPrice,
        @Param("maxPrice") BigDecimal maxPrice,
        Pageable pageable
    );

    @Query(
        value = """
            SELECT p.id FROM Product p
            WHERE p.deletedAt IS NULL
              AND p.status = 'ACTIVE'
              AND p.store.deletedAt IS NULL
              AND p.store.status = 'ACTIVE'
              AND p.store.user.deletedAt IS NULL
              AND p.store.user.status = 'ACTIVE'
              AND p.category.status = 'ACTIVE'
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
              AND (:storeId IS NULL OR p.store.id = :storeId)
              AND (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR (p.brand IS NOT NULL AND LOWER(p.brand) LIKE LOWER(CONCAT('%', :keyword, '%'))))
              AND ((:minPrice IS NULL AND :maxPrice IS NULL) OR EXISTS (
                  SELECT 1 FROM ProductVariant vp
                  WHERE vp.product = p
                    AND vp.status = 'ACTIVE'
                    AND (:minPrice IS NULL OR vp.price >= :minPrice)
                    AND (:maxPrice IS NULL OR vp.price <= :maxPrice)
              ))
            ORDER BY COALESCE((
                SELECT SUM(oi.quantity) FROM OrderItem oi
                WHERE oi.variant.product = p
                  AND oi.sellerOrder.status = com.smartshop.modules.order.entity.SellerOrderStatus.DELIVERED
                  AND NOT EXISTS (
                      SELECT 1 FROM ReturnRequest rr
                      WHERE rr.sellerOrder.id = oi.sellerOrder.id
                        AND rr.status = com.smartshop.modules.returns.entity.ReturnRequestStatus.REFUNDED
                  )
            ), 0) DESC, p.createdAt DESC, p.id DESC
            """,
        countQuery = """
            SELECT COUNT(p.id) FROM Product p
            WHERE p.deletedAt IS NULL
              AND p.status = 'ACTIVE'
              AND p.store.deletedAt IS NULL
              AND p.store.status = 'ACTIVE'
              AND p.store.user.deletedAt IS NULL
              AND p.store.user.status = 'ACTIVE'
              AND p.category.status = 'ACTIVE'
              AND (:categoryId IS NULL OR p.category.id = :categoryId)
              AND (:storeId IS NULL OR p.store.id = :storeId)
              AND (:keyword IS NULL OR LOWER(p.name) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR (p.brand IS NOT NULL AND LOWER(p.brand) LIKE LOWER(CONCAT('%', :keyword, '%'))))
              AND ((:minPrice IS NULL AND :maxPrice IS NULL) OR EXISTS (
                  SELECT 1 FROM ProductVariant vp
                  WHERE vp.product = p
                    AND vp.status = 'ACTIVE'
                    AND (:minPrice IS NULL OR vp.price >= :minPrice)
                    AND (:maxPrice IS NULL OR vp.price <= :maxPrice)
              ))
            """
    )
    Page<Long> searchPublicProductIdsBestSelling(
        @Param("keyword") String keyword,
        @Param("categoryId") Long categoryId,
        @Param("storeId") Long storeId,
        @Param("minPrice") BigDecimal minPrice,
        @Param("maxPrice") BigDecimal maxPrice,
        Pageable pageable
    );
}
