package com.smartshop.modules.review.repository;

import com.smartshop.modules.review.entity.ProductReview;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductReviewRepository extends JpaRepository<ProductReview, Long> {

    @Query(value = "SELECT * FROM reviews WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<ProductReview> lockByIdForUpdate(@Param("id") Long id);

    boolean existsByOrderItemId(Long orderItemId);

    Optional<ProductReview> findByOrderItemId(Long orderItemId);

    List<ProductReview> findByOrderItemIdIn(Collection<Long> orderItemIds);

    @EntityGraph(attributePaths = {
        "user",
        "product",
        "product.store",
        "product.store.user",
        "orderItem",
        "orderItem.sellerOrder"
    })
    Optional<ProductReview> findWithDetailsById(Long id);
}
