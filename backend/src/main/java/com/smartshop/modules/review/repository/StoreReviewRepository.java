package com.smartshop.modules.review.repository;

import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.StoreReview;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    @EntityGraph(attributePaths = {"user", "store"})
    @Query("""
        SELECT sr FROM StoreReview sr
        WHERE (:status IS NULL OR sr.status = :status)
          AND (:storeId IS NULL OR sr.store.id = :storeId)
          AND (:userId IS NULL OR sr.user.id = :userId)
          AND (:rating IS NULL OR sr.rating = :rating)
          AND (:keyword IS NULL
               OR LOWER(COALESCE(sr.comment, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(sr.user.fullName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(sr.store.storeName, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY sr.createdAt DESC, sr.id DESC
        """)
    Page<StoreReview> findAllForAdmin(
        @Param("status") ReviewStatus status,
        @Param("storeId") Long storeId,
        @Param("userId") Long userId,
        @Param("rating") Integer rating,
        @Param("keyword") String keyword,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"user"})
    @Query("""
        SELECT sr FROM StoreReview sr
        WHERE sr.store.id = :storeId
          AND sr.status = :visibleStatus
          AND (:rating IS NULL OR sr.rating = :rating)
          AND (:hasComment IS NULL
               OR (:hasComment = true AND sr.comment IS NOT NULL AND TRIM(sr.comment) <> '')
               OR (:hasComment = false AND (sr.comment IS NULL OR TRIM(sr.comment) = '')))
          AND (:mediaFilter = 'ALL'
               OR (:mediaFilter = 'IMAGE' AND EXISTS (
                   SELECT 1 FROM MediaLink ml
                   WHERE ml.entityType = :mediaEntityType
                     AND ml.entityId = sr.id
                     AND ml.media.purpose = :mediaPurpose
                     AND ml.media.status = :mediaStatus
                     AND ml.media.visibility = :mediaVisibility
                     AND ml.media.mediaType = :imageType
               ))
               OR (:mediaFilter = 'VIDEO' AND EXISTS (
                   SELECT 1 FROM MediaLink ml
                   WHERE ml.entityType = :mediaEntityType
                     AND ml.entityId = sr.id
                     AND ml.media.purpose = :mediaPurpose
                     AND ml.media.status = :mediaStatus
                     AND ml.media.visibility = :mediaVisibility
                     AND ml.media.mediaType = :videoType
               ))
               OR (:mediaFilter = 'IMAGE_AND_VIDEO'
                   AND EXISTS (
                       SELECT 1 FROM MediaLink ml
                       WHERE ml.entityType = :mediaEntityType
                         AND ml.entityId = sr.id
                         AND ml.media.purpose = :mediaPurpose
                         AND ml.media.status = :mediaStatus
                         AND ml.media.visibility = :mediaVisibility
                         AND ml.media.mediaType = :imageType
                   )
                   AND EXISTS (
                       SELECT 1 FROM MediaLink ml
                       WHERE ml.entityType = :mediaEntityType
                         AND ml.entityId = sr.id
                         AND ml.media.purpose = :mediaPurpose
                         AND ml.media.status = :mediaStatus
                         AND ml.media.visibility = :mediaVisibility
                         AND ml.media.mediaType = :videoType
                   )))
        ORDER BY sr.createdAt DESC, sr.id DESC
        """)
    Page<StoreReview> findPublicVisibleReviews(
        @Param("storeId") Long storeId,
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
        SELECT sr.rating, COUNT(sr)
        FROM StoreReview sr
        WHERE sr.store.id = :storeId
          AND sr.status = :visibleStatus
        GROUP BY sr.rating
        """)
    List<Object[]> findVisibleRatingCountsByStoreId(
        @Param("storeId") Long storeId,
        @Param("visibleStatus") ReviewStatus visibleStatus
    );

    @Query(
        value = """
            SELECT
                COALESCE(SUM(CASE WHEN EXISTS (
                    SELECT 1 FROM media_links ml
                    JOIN media_files mf ON mf.id = ml.media_id
                    WHERE ml.entity_type = 'STORE_REVIEW'
                      AND ml.entity_id = r.id
                      AND mf.purpose = 'STORE_REVIEW'
                      AND mf.status = 'ATTACHED'
                      AND mf.visibility = 'PUBLIC'
                      AND mf.media_type = 'IMAGE'
                ) THEN 1 ELSE 0 END), 0) AS withImageCount,
                COALESCE(SUM(CASE WHEN EXISTS (
                    SELECT 1 FROM media_links ml
                    JOIN media_files mf ON mf.id = ml.media_id
                    WHERE ml.entity_type = 'STORE_REVIEW'
                      AND ml.entity_id = r.id
                      AND mf.purpose = 'STORE_REVIEW'
                      AND mf.status = 'ATTACHED'
                      AND mf.visibility = 'PUBLIC'
                      AND mf.media_type = 'VIDEO'
                ) THEN 1 ELSE 0 END), 0) AS withVideoCount,
                COALESCE(SUM(CASE WHEN EXISTS (
                    SELECT 1 FROM media_links ml
                    JOIN media_files mf ON mf.id = ml.media_id
                    WHERE ml.entity_type = 'STORE_REVIEW'
                      AND ml.entity_id = r.id
                      AND mf.purpose = 'STORE_REVIEW'
                      AND mf.status = 'ATTACHED'
                      AND mf.visibility = 'PUBLIC'
                      AND mf.media_type = 'IMAGE'
                ) AND EXISTS (
                    SELECT 1 FROM media_links ml
                    JOIN media_files mf ON mf.id = ml.media_id
                    WHERE ml.entity_type = 'STORE_REVIEW'
                      AND ml.entity_id = r.id
                      AND mf.purpose = 'STORE_REVIEW'
                      AND mf.status = 'ATTACHED'
                      AND mf.visibility = 'PUBLIC'
                      AND mf.media_type = 'VIDEO'
                ) THEN 1 ELSE 0 END), 0) AS withImageAndVideoCount
            FROM store_reviews r
            WHERE r.store_id = :storeId
              AND r.status = 'VISIBLE'
            """,
        nativeQuery = true
    )
    List<Object[]> findVisibleMediaStatsByStoreId(@Param("storeId") Long storeId);
}
