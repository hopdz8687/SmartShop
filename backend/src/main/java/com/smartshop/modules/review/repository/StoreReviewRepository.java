package com.smartshop.modules.review.repository;

import com.smartshop.modules.review.entity.StoreReview;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StoreReviewRepository extends JpaRepository<StoreReview, Long> {

    @Query(value = "SELECT * FROM store_reviews WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<StoreReview> lockByIdForUpdate(@Param("id") Long id);

    boolean existsBySellerOrderId(Long sellerOrderId);

    Optional<StoreReview> findBySellerOrderId(Long sellerOrderId);

    List<StoreReview> findBySellerOrderIdIn(Collection<Long> sellerOrderIds);

    @EntityGraph(attributePaths = {
        "user",
        "store",
        "store.user",
        "sellerOrder"
    })
    Optional<StoreReview> findWithDetailsById(Long id);
}
