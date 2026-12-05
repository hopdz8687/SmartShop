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

    @Query("SELECT vc.id FROM VideoComment vc WHERE vc.video.id = :videoId ORDER BY vc.id ASC")
    List<Long> findIdsByVideoIdOrderByIdAsc(@Param("videoId") Long videoId);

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
