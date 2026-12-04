package com.smartshop.modules.social.repository;

import com.smartshop.modules.social.entity.SocialPostReaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SocialPostReactionRepository extends JpaRepository<SocialPostReaction, Long> {

    Optional<SocialPostReaction> findByPostIdAndUserId(Long postId, Long userId);

    @Query("""
        SELECT r.reactionType, COUNT(r)
        FROM SocialPostReaction r
        WHERE r.post.id = :postId
        GROUP BY r.reactionType
        """)
    List<Object[]> countBreakdownByPostId(@Param("postId") Long postId);

    @Query("""
        SELECT r.post.id, r.reactionType, COUNT(r)
        FROM SocialPostReaction r
        WHERE r.post.id IN :postIds
        GROUP BY r.post.id, r.reactionType
        """)
    List<Object[]> countBreakdownByPostIds(@Param("postIds") Collection<Long> postIds);

    @Query("""
        SELECT r.post.id, r.reactionType
        FROM SocialPostReaction r
        WHERE r.user.id = :userId
          AND r.post.id IN :postIds
        """)
    List<Object[]> findUserReactionsByUserIdAndPostIdIn(
        @Param("userId") Long userId,
        @Param("postIds") Collection<Long> postIds
    );
}
