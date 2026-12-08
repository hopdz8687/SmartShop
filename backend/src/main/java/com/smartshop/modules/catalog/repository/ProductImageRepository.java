package com.smartshop.modules.catalog.repository;

import com.smartshop.modules.catalog.entity.ProductImage;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    List<ProductImage> findByProductIdOrderByIsPrimaryDescDisplayOrderAscIdAsc(Long productId);

    List<ProductImage> findByProductIdInAndIsPrimaryTrue(List<Long> productIds);

    long countByProductId(Long productId);

    @EntityGraph(attributePaths = {"product", "product.store"})
    Optional<ProductImage> findWithProductById(Long id);

    @Query("""
        SELECT CASE WHEN COUNT(pi) > 0 THEN true ELSE false END
        FROM ProductImage pi
        WHERE (:publicUrl IS NOT NULL AND pi.imageUrl = :publicUrl)
           OR pi.imageUrl LIKE CONCAT('%/', :storageKey)
        """)
    boolean existsByImageUrlReference(
        @Param("publicUrl") String publicUrl,
        @Param("storageKey") String storageKey
    );

    @Query("""
        SELECT DISTINCT pi.imageUrl
        FROM ProductImage pi
        WHERE pi.imageUrl IN :urls
        """)
    List<String> findReferencedImageUrls(@Param("urls") Collection<String> urls);
}
