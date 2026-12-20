package com.smartshop.modules.review.repository;

import com.smartshop.modules.review.entity.ReviewReport;
import com.smartshop.modules.review.entity.ReviewReportStatus;
import com.smartshop.modules.review.entity.ReviewType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReviewReportRepository extends JpaRepository<ReviewReport, Long> {

    interface ReviewTargetProjection {
        ReviewType getReviewType();
        Long getReviewId();
    }

    @Query("SELECT rp.reviewType AS reviewType, rp.reviewId AS reviewId FROM ReviewReport rp WHERE rp.id = :id")
    Optional<ReviewTargetProjection> findTargetById(@Param("id") Long id);

    @Query(value = "SELECT * FROM review_reports WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<ReviewReport> lockByIdForUpdate(@Param("id") Long id);

    @Query(
        value = "SELECT * FROM review_reports WHERE review_type = :reviewType AND review_id = :reviewId AND status = 'PENDING' ORDER BY id ASC FOR UPDATE",
        nativeQuery = true
    )
    List<ReviewReport> lockPendingByTargetOrderByIdAsc(
        @Param("reviewType") String reviewType,
        @Param("reviewId") Long reviewId
    );

    @Query("""
        SELECT rp.reviewId, COUNT(rp)
        FROM ReviewReport rp
        WHERE rp.reviewType = :reviewType
          AND rp.reviewId IN :reviewIds
          AND rp.status = :status
        GROUP BY rp.reviewId
        """)
    List<Object[]> countByTargetIdsAndStatus(
        @Param("reviewType") ReviewType reviewType,
        @Param("reviewIds") Collection<Long> reviewIds,
        @Param("status") ReviewReportStatus status
    );

    boolean existsByReviewTypeAndReviewIdAndReporterUserId(
        ReviewType reviewType,
        Long reviewId,
        Long reporterUserId
    );

    @EntityGraph(attributePaths = {"reporterUser", "handledByUser"})
    Page<ReviewReport> findByStatusOrderByCreatedAtDescIdDesc(ReviewReportStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"reporterUser", "handledByUser"})
    Page<ReviewReport> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ReviewReport rp WHERE rp.reviewType = :reviewType AND rp.reviewId = :reviewId")
    int deleteByReviewTypeAndReviewId(
        @Param("reviewType") ReviewType reviewType,
        @Param("reviewId") Long reviewId
    );
}
