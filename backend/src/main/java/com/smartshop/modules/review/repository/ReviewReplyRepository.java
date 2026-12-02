package com.smartshop.modules.review.repository;

import com.smartshop.modules.review.entity.ReviewReply;
import com.smartshop.modules.review.entity.ReviewType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReviewReplyRepository extends JpaRepository<ReviewReply, Long> {

    Optional<ReviewReply> findByReviewTypeAndReviewId(ReviewType reviewType, Long reviewId);

    @Query(
        value = "SELECT * FROM review_replies WHERE review_type = :reviewType AND review_id = :reviewId FOR UPDATE",
        nativeQuery = true
    )
    Optional<ReviewReply> lockByReviewTypeAndReviewIdForUpdate(
        @Param("reviewType") String reviewType,
        @Param("reviewId") Long reviewId
    );

    List<ReviewReply> findByReviewTypeAndReviewIdIn(ReviewType reviewType, Collection<Long> reviewIds);

    @EntityGraph(attributePaths = {"store"})
    List<ReviewReply> findWithStoreByReviewTypeAndReviewIdIn(ReviewType reviewType, Collection<Long> reviewIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM ReviewReply rr WHERE rr.reviewType = :reviewType AND rr.reviewId = :reviewId")
    int deleteByReviewTypeAndReviewId(
        @Param("reviewType") ReviewType reviewType,
        @Param("reviewId") Long reviewId
    );
}
