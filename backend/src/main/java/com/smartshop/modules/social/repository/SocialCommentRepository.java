package com.smartshop.modules.social.repository;

import com.smartshop.modules.social.entity.SocialComment;
import com.smartshop.modules.social.entity.SocialCommentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SocialCommentRepository extends JpaRepository<SocialComment, Long> {

    @EntityGraph(attributePaths = {"post"})
    Optional<SocialComment> findWithPostById(Long id);

    @Query(value = "SELECT * FROM social_comments WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<SocialComment> lockByIdForUpdate(@Param("id") Long id);

    Page<SocialComment> findByPostIdAndParentCommentIdIsNullAndStatusOrderByCreatedAtAscIdAsc(
        Long postId,
        SocialCommentStatus status,
        Pageable pageable
    );

    Page<SocialComment> findByPostIdAndParentCommentIdIsNullOrderByCreatedAtAscIdAsc(
        Long postId,
        Pageable pageable
    );

    List<SocialComment> findByPostIdAndRootCommentIdInOrderByDepthAscCreatedAtAscIdAsc(
        Long postId,
        Collection<Long> rootCommentIds
    );

    Page<SocialComment> findByParentCommentIdAndStatusOrderByCreatedAtAscIdAsc(
        Long parentCommentId,
        SocialCommentStatus status,
        Pageable pageable
    );

    @Query("""
        SELECT c.parentCommentId, COUNT(c)
        FROM SocialComment c
        WHERE c.parentCommentId IN :parentIds
          AND c.status = :status
        GROUP BY c.parentCommentId
        """)
    List<Object[]> countDirectRepliesByParentIds(
        @Param("parentIds") Collection<Long> parentIds,
        @Param("status") SocialCommentStatus status
    );

    @Query(
        value = """
            SELECT id, post_id, root_comment_id, parent_comment_id, depth, author_user_id,
                   content, status, hidden_by_log_id, edited_at, deleted_at, created_at, updated_at
            FROM (
                SELECT c.*,
                       ROW_NUMBER() OVER (
                           PARTITION BY c.parent_comment_id
                           ORDER BY c.created_at ASC, c.id ASC
                       ) AS rn
                FROM social_comments c
                WHERE c.parent_comment_id IN (:rootIds)
                  AND c.status = 'VISIBLE'
            ) ranked
            WHERE ranked.rn <= :replyLimit
            ORDER BY ranked.parent_comment_id ASC, ranked.created_at ASC, ranked.id ASC
            """,
        nativeQuery = true
    )
    List<SocialComment> findPreviewRepliesForRoots(
        @Param("rootIds") Collection<Long> rootIds,
        @Param("replyLimit") int replyLimit
    );

    List<SocialComment> findByRootCommentIdAndStatusOrderByIdAsc(
        Long rootCommentId,
        SocialCommentStatus status
    );

    @Query(
        value = "SELECT * FROM social_comments WHERE root_comment_id = :rootCommentId ORDER BY id ASC FOR UPDATE",
        nativeQuery = true
    )
    List<SocialComment> lockByRootCommentIdOrderByIdAsc(
        @Param("rootCommentId") Long rootCommentId
    );

    @EntityGraph(attributePaths = {"authorUser"})
    List<SocialComment> findAllWithAuthorByIdIn(Collection<Long> ids);

    @Query(
        value = "SELECT * FROM social_comments WHERE id = :rootId OR root_comment_id = :rootId ORDER BY id ASC FOR UPDATE",
        nativeQuery = true
    )
    List<SocialComment> lockRootTreeByIdAsc(@Param("rootId") Long rootId);

    @Query(
        value = "SELECT id FROM social_comments WHERE post_id = :postId ORDER BY id ASC FOR UPDATE",
        nativeQuery = true
    )
    List<Long> lockIdsByPostIdOrderByIdAsc(@Param("postId") Long postId);

    @Query("""
        SELECT c.id AS id,
               c.post.id AS postId,
               c.rootCommentId AS rootCommentId,
               c.authorUser.id AS authorUserId
        FROM SocialComment c
        WHERE c.id = :id
        """)
    Optional<SocialCommentTargetProjection> findTargetInfoById(@Param("id") Long id);

    interface SocialCommentTargetProjection {
        Long getId();
        Long getPostId();
        Long getRootCommentId();
        Long getAuthorUserId();
    }
}
