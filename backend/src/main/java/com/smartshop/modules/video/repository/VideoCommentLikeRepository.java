package com.smartshop.modules.video.repository;

import com.smartshop.modules.video.entity.VideoCommentLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface VideoCommentLikeRepository extends JpaRepository<VideoCommentLike, Long> {

    boolean existsByCommentIdAndUserId(Long commentId, Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        INSERT IGNORE INTO video_comment_likes (comment_id, user_id, created_at)
        VALUES (:commentId, :userId, :createdAt)
        """, nativeQuery = true)
    int insertIgnore(
        @Param("commentId") Long commentId,
        @Param("userId") Long userId,
        @Param("createdAt") LocalDateTime createdAt
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    int deleteByCommentIdAndUserId(Long commentId, Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM VideoCommentLike vcl WHERE vcl.comment.id IN :commentIds")
    int deleteByCommentIdIn(@Param("commentIds") Collection<Long> commentIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        DELETE FROM VideoCommentLike vcl
        WHERE vcl.comment.id IN (
            SELECT vc.id FROM VideoComment vc WHERE vc.video.id = :videoId
        )
        """)
    int deleteByVideoId(@Param("videoId") Long videoId);

    long countByCommentId(Long commentId);

    @Query("""
        SELECT vcl.comment.id, COUNT(vcl.id)
        FROM VideoCommentLike vcl
        WHERE vcl.comment.id IN :commentIds
        GROUP BY vcl.comment.id
        """)
    List<Object[]> countByCommentIdIn(@Param("commentIds") Collection<Long> commentIds);

    @Query("""
        SELECT vcl.comment.id
        FROM VideoCommentLike vcl
        WHERE vcl.user.id = :userId
          AND vcl.comment.id IN :commentIds
        """)
    List<Long> findLikedCommentIdsByUserIdAndCommentIdIn(
        @Param("userId") Long userId,
        @Param("commentIds") Collection<Long> commentIds
    );
}
