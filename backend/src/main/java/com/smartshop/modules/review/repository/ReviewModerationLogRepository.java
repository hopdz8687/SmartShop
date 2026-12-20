package com.smartshop.modules.review.repository;

import com.smartshop.modules.review.entity.ReviewModerationAction;
import com.smartshop.modules.review.entity.ReviewModerationLog;
import com.smartshop.modules.review.entity.ReviewType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReviewModerationLogRepository extends JpaRepository<ReviewModerationLog, Long> {

    @EntityGraph(attributePaths = {"actorUser", "targetAuthorUser"})
    List<ReviewModerationLog> findByReviewTypeAndReviewIdOrderByCreatedAtDescIdDesc(
        ReviewType reviewType,
        Long reviewId
    );

    @EntityGraph(attributePaths = {"actorUser", "targetAuthorUser"})
    Page<ReviewModerationLog> findByTargetAuthorUserIdOrderByCreatedAtDescIdDesc(
        Long targetAuthorUserId,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"actorUser", "targetAuthorUser"})
    @Query("""
        SELECT l FROM ReviewModerationLog l
        WHERE (:reviewType IS NULL OR l.reviewType = :reviewType)
          AND (:reviewId IS NULL OR l.reviewId = :reviewId)
          AND (:actorUserId IS NULL OR l.actorUser.id = :actorUserId)
          AND (:targetAuthorUserId IS NULL OR l.targetAuthorUser.id = :targetAuthorUserId)
          AND (:action IS NULL OR l.action = :action)
        ORDER BY l.createdAt DESC, l.id DESC
        """)
    Page<ReviewModerationLog> findForAdmin(
        @Param("reviewType") ReviewType reviewType,
        @Param("reviewId") Long reviewId,
        @Param("actorUserId") Long actorUserId,
        @Param("targetAuthorUserId") Long targetAuthorUserId,
        @Param("action") ReviewModerationAction action,
        Pageable pageable
    );
}
