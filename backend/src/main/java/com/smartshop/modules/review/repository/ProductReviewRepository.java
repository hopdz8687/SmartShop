package com.smartshop.modules.review.repository;

import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    @EntityGraph(attributePaths = {"user", "product", "product.store"})
    @Query("""
        SELECT pr FROM ProductReview pr
        WHERE (:status IS NULL OR pr.status = :status)
          AND (:productId IS NULL OR pr.product.id = :productId)
          AND (:userId IS NULL OR pr.user.id = :userId)
          AND (:rating IS NULL OR pr.rating = :rating)
          AND (:keyword IS NULL
               OR LOWER(COALESCE(pr.comment, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(pr.user.fullName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(pr.product.name, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY pr.createdAt DESC, pr.id DESC
        """)
    Page<ProductReview> findAllForAdmin(
        @Param("status") ReviewStatus status,
        @Param("productId") Long productId,
        @Param("userId") Long userId,
        @Param("rating") Integer rating,
        @Param("keyword") String keyword,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "orderItem"})
    @Query("""
        SELECT pr FROM ProductReview pr
        WHERE pr.product.id = :productId
          AND pr.status = :visibleStatus
          AND (:rating IS NULL OR pr.rating = :rating)
          AND (:hasComment IS NULL
               OR (:hasComment = true AND pr.comment IS NOT NULL AND TRIM(pr.comment) <> '')
               OR (:hasComment = false AND (pr.comment IS NULL OR TRIM(pr.comment) = '')))
          AND (:mediaFilter = 'ALL'
               OR (:mediaFilter = 'IMAGE' AND EXISTS (
                   SELECT 1 FROM MediaLink ml
                   WHERE ml.entityType = :mediaEntityType
                     AND ml.entityId = pr.id
                     AND ml.media.purpose = :mediaPurpose
                     AND ml.media.status = :mediaStatus
                     AND ml.media.visibility = :mediaVisibility
                     AND ml.media.mediaType = :imageType
               ))
               OR (:mediaFilter = 'VIDEO' AND EXISTS (
                   SELECT 1 FROM MediaLink ml
                   WHERE ml.entityType = :mediaEntityType
                     AND ml.entityId = pr.id
                     AND ml.media.purpose = :mediaPurpose
                     AND ml.media.status = :mediaStatus
                     AND ml.media.visibility = :mediaVisibility
                     AND ml.media.mediaType = :videoType
               ))
               OR (:mediaFilter = 'IMAGE_AND_VIDEO'
                   AND EXISTS (
                       SELECT 1 FROM MediaLink ml
                       WHERE ml.entityType = :mediaEntityType
                         AND ml.entityId = pr.id
                         AND ml.media.purpose = :mediaPurpose
                         AND ml.media.status = :mediaStatus
                         AND ml.media.visibility = :mediaVisibility
                         AND ml.media.mediaType = :imageType
                   )
                   AND EXISTS (
                       SELECT 1 FROM MediaLink ml
                       WHERE ml.entityType = :mediaEntityType
                         AND ml.entityId = pr.id
                         AND ml.media.purpose = :mediaPurpose
                         AND ml.media.status = :mediaStatus
                         AND ml.media.visibility = :mediaVisibility
                         AND ml.media.mediaType = :videoType
                   )))
        ORDER BY pr.createdAt DESC, pr.id DESC
        """)
    Page<ProductReview> findPublicVisibleReviews(
        @Param("productId") Long productId,
        @Param("visibleStatus") ReviewStatus visibleStatus,
        @Param("rating") Integer rating,
        @Param("hasComment") Boolean hasComment,
        @Param("mediaFilter") String mediaFilter,
        @Param("mediaEntityType") MediaEntityType mediaEntityType,
        @Param("mediaPurpose") MediaPurpose mediaPurpose,
        @Param("mediaStatus") MediaStatus mediaStatus,
        @Param("mediaVisibility") MediaVisibility mediaVisibility,
        @Param("imageType") MediaType imageType,
        @Param("videoType") MediaType videoType,
        Pageable pageable
    );

    @Query("""
        SELECT pr.product.id, COUNT(pr), COALESCE(SUM(pr.rating), 0)
        FROM ProductReview pr
        WHERE pr.product.id IN :productIds
          AND pr.status = :visibleStatus
        GROUP BY pr.product.id
        """)
    List<Object[]> findVisibleRatingStatsByProductIdIn(
        @Param("productIds") Collection<Long> productIds,
        @Param("visibleStatus") ReviewStatus visibleStatus
    );

    @Query("""
        SELECT pr.rating, COUNT(pr)
        FROM ProductReview pr
        WHERE pr.product.id = :productId
          AND pr.status = :visibleStatus
        GROUP BY pr.rating
        """)
    List<Object[]> findVisibleRatingCountsByProductId(
        @Param("productId") Long productId,
        @Param("visibleStatus") ReviewStatus visibleStatus
    );

    @Query(
        value = """
            SELECT
                COALESCE(SUM(CASE WHEN EXISTS (
                    SELECT 1 FROM media_links ml
                    JOIN media_files mf ON mf.id = ml.media_id
                    WHERE ml.entity_type = 'PRODUCT_REVIEW'
                      AND ml.entity_id = r.id
                      AND mf.purpose = 'PRODUCT_REVIEW'
                      AND mf.status = 'ATTACHED'
                      AND mf.visibility = 'PUBLIC'
                      AND mf.media_type = 'IMAGE'
                ) THEN 1 ELSE 0 END), 0) AS withImageCount,
                COALESCE(SUM(CASE WHEN EXISTS (
                    SELECT 1 FROM media_links ml
                    JOIN media_files mf ON mf.id = ml.media_id
                    WHERE ml.entity_type = 'PRODUCT_REVIEW'
                      AND ml.entity_id = r.id
                      AND mf.purpose = 'PRODUCT_REVIEW'
                      AND mf.status = 'ATTACHED'
                      AND mf.visibility = 'PUBLIC'
                      AND mf.media_type = 'VIDEO'
                ) THEN 1 ELSE 0 END), 0) AS withVideoCount,
                COALESCE(SUM(CASE WHEN EXISTS (
                    SELECT 1 FROM media_links ml
                    JOIN media_files mf ON mf.id = ml.media_id
                    WHERE ml.entity_type = 'PRODUCT_REVIEW'
                      AND ml.entity_id = r.id
                      AND mf.purpose = 'PRODUCT_REVIEW'
                      AND mf.status = 'ATTACHED'
                      AND mf.visibility = 'PUBLIC'
                      AND mf.media_type = 'IMAGE'
                ) AND EXISTS (
                    SELECT 1 FROM media_links ml
                    JOIN media_files mf ON mf.id = ml.media_id
                    WHERE ml.entity_type = 'PRODUCT_REVIEW'
                      AND ml.entity_id = r.id
                      AND mf.purpose = 'PRODUCT_REVIEW'
                      AND mf.status = 'ATTACHED'
                      AND mf.visibility = 'PUBLIC'
                      AND mf.media_type = 'VIDEO'
                ) THEN 1 ELSE 0 END), 0) AS withImageAndVideoCount
            FROM reviews r
            WHERE r.product_id = :productId
              AND r.status = 'VISIBLE'
            """,
        nativeQuery = true
    )
    List<Object[]> findVisibleMediaStatsByProductId(@Param("productId") Long productId);
}
