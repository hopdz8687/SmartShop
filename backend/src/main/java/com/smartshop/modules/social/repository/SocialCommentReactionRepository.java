package com.smartshop.modules.social.repository;

import com.smartshop.modules.social.entity.SocialCommentReaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SocialCommentReactionRepository extends JpaRepository<SocialCommentReaction, Long> {

    Optional<SocialCommentReaction> findByCommentIdAndUserId(Long commentId, Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        value = """
            INSERT INTO social_comment_reactions (comment_id, user_id, reaction_type, created_at, updated_at)
            VALUES (:commentId, :userId, :reactionType, :now, :now)
            ON DUPLICATE KEY UPDATE
                reaction_type = VALUES(reaction_type),
                updated_at = VALUES(updated_at)
            """,
        nativeQuery = true
    )
    int upsertReaction(
        @Param("commentId") Long commentId,
        @Param("userId") Long userId,
        @Param("reactionType") String reactionType,
        @Param("now") LocalDateTime now
    );

    @Query("""
        SELECT r.reactionType, COUNT(r)
        FROM SocialCommentReaction r
        WHERE r.comment.id = :commentId
        GROUP BY r.reactionType
        """)
    List<Object[]> countBreakdownByCommentId(@Param("commentId") Long commentId);

    @Query("""
        SELECT r.comment.id, r.reactionType, COUNT(r)
        FROM SocialCommentReaction r
        WHERE r.comment.id IN :commentIds
        GROUP BY r.comment.id, r.reactionType
        """)
    List<Object[]> countBreakdownByCommentIds(@Param("commentIds") Collection<Long> commentIds);

    @Query("""
        SELECT r.comment.id, r.reactionType
        FROM SocialCommentReaction r
        WHERE r.user.id = :userId
          AND r.comment.id IN :commentIds
        """)
    List<Object[]> findUserReactionsByUserIdAndCommentIdIn(
        @Param("userId") Long userId,
        @Param("commentIds") Collection<Long> commentIds
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM SocialCommentReaction r WHERE r.comment.id IN :commentIds")
    int deleteByCommentIdIn(@Param("commentIds") Collection<Long> commentIds);
}
