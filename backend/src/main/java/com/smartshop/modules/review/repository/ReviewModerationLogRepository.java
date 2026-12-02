package com.smartshop.modules.review.repository;

import com.smartshop.modules.review.entity.ReviewModerationLog;
import com.smartshop.modules.review.entity.ReviewType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
