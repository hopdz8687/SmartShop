package com.smartshop.modules.video.repository;

import com.smartshop.modules.video.entity.VideoComment;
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

public interface VideoCommentRepository extends JpaRepository<VideoComment, Long> {

    @Query(value = "SELECT * FROM video_comments WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<VideoComment> lockByIdForUpdate(@Param("id") Long id);

    @Query(
        value = "SELECT * FROM video_comments WHERE parent_comment_id = :parentCommentId ORDER BY id ASC FOR UPDATE",
        nativeQuery = true
    )
    List<VideoComment> lockByParentCommentIdOrderByIdAsc(@Param("parentCommentId") Long parentCommentId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM VideoComment vc WHERE vc.id IN :ids")
    int deleteByIdIn(@Param("ids") Collection<Long> ids);

    @EntityGraph(attributePaths = {"user"})
    Page<VideoComment> findByVideoIdOrderByCreatedAtAscIdAsc(Long videoId, Pageable pageable);

    @EntityGraph(attributePaths = {"user"})
    Page<VideoComment> findByVideoIdAndParentCommentIdIsNullOrderByCreatedAtAscIdAsc(Long videoId, Pageable pageable);

    @EntityGraph(attributePaths = {"user"})
    Page<VideoComment> findByParentCommentIdOrderByCreatedAtAscIdAsc(Long parentCommentId, Pageable pageable);

    @Query("""
        SELECT vc.parentCommentId, COUNT(vc.id)
        FROM VideoComment vc
        WHERE vc.parentCommentId IN :parentIds
        GROUP BY vc.parentCommentId
        """)
    List<Object[]> countDirectRepliesByParentIds(@Param("parentIds") Collection<Long> parentIds);

    @Query(
        value = """
            SELECT id, video_id, user_id, parent_comment_id, depth, content, created_at, updated_at
            FROM (
                SELECT vc.*,
                       ROW_NUMBER() OVER (
                           PARTITION BY vc.parent_comment_id
                           ORDER BY vc.created_at ASC, vc.id ASC
                       ) AS rn
                FROM video_comments vc
                WHERE vc.parent_comment_id IN (:rootIds)
            ) ranked
            WHERE ranked.rn <= :replyLimit
            ORDER BY ranked.parent_comment_id ASC, ranked.created_at ASC, ranked.id ASC
            """,
        nativeQuery = true
    )
    List<VideoComment> findPreviewRepliesForRoots(
        @Param("rootIds") Collection<Long> rootIds,
        @Param("replyLimit") int replyLimit
    );

    @EntityGraph(attributePaths = {"user"})
    List<VideoComment> findAllWithUserByIdIn(Collection<Long> ids);

    @Query("SELECT vc.id FROM VideoComment vc WHERE vc.video.id = :videoId ORDER BY vc.id ASC")
    List<Long> findIdsByVideoIdOrderByIdAsc(@Param("videoId") Long videoId);

    @Query(value = "SELECT id FROM video_comments WHERE video_id = :videoId ORDER BY id ASC FOR UPDATE", nativeQuery = true)
    List<Long> lockIdsByVideoIdOrderByIdAsc(@Param("videoId") Long videoId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM VideoComment vc WHERE vc.video.id = :videoId AND vc.parentCommentId IS NOT NULL")
    int deleteRepliesByVideoId(@Param("videoId") Long videoId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM VideoComment vc WHERE vc.video.id = :videoId")
    int deleteByVideoId(@Param("videoId") Long videoId);

    long countByVideoId(Long videoId);

    @Query("""
        SELECT vc.video.id, COUNT(vc.id)
        FROM VideoComment vc
        WHERE vc.video.id IN :videoIds
        GROUP BY vc.video.id
        """)
    List<Object[]> countByVideoIdIn(@Param("videoIds") Collection<Long> videoIds);
}
