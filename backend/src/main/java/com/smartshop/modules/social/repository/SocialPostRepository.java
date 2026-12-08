package com.smartshop.modules.social.repository;

import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SocialPostRepository extends JpaRepository<SocialPost, Long> {

    @EntityGraph(attributePaths = {"authorUser"})
    Optional<SocialPost> findByIdAndStatus(Long id, SocialPostStatus status);

    @EntityGraph(attributePaths = {"authorUser"})
    Optional<SocialPost> findWithAuthorById(Long id);

    @EntityGraph(attributePaths = {"authorUser"})
    @Query("""
        SELECT sp FROM SocialPost sp
        JOIN sp.authorUser u
        WHERE (:status IS NULL OR sp.status = :status)
          AND (:authorUserId IS NULL OR u.id = :authorUserId)
          AND (:keyword IS NULL
               OR LOWER(COALESCE(sp.content, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(u.fullName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(u.email, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(u.username, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
          AND (:hasMedia IS NULL
               OR (:hasMedia = true AND EXISTS (
                   SELECT 1 FROM MediaLink ml
                   WHERE ml.entityType = com.smartshop.modules.media.entity.MediaEntityType.SOCIAL_POST
                     AND ml.entityId = sp.id
                     AND ml.media.visibility = com.smartshop.modules.media.entity.MediaVisibility.PUBLIC
                     AND ml.media.purpose = com.smartshop.modules.media.entity.MediaPurpose.SOCIAL_POST
                     AND ml.media.status = com.smartshop.modules.media.entity.MediaStatus.ATTACHED
               ))
               OR (:hasMedia = false AND NOT EXISTS (
                   SELECT 1 FROM MediaLink ml
                   WHERE ml.entityType = com.smartshop.modules.media.entity.MediaEntityType.SOCIAL_POST
                     AND ml.entityId = sp.id
                     AND ml.media.visibility = com.smartshop.modules.media.entity.MediaVisibility.PUBLIC
                     AND ml.media.purpose = com.smartshop.modules.media.entity.MediaPurpose.SOCIAL_POST
                     AND ml.media.status = com.smartshop.modules.media.entity.MediaStatus.ATTACHED
               )))
        """)
    Page<SocialPost> findAllForAdmin(
        @Param("status") SocialPostStatus status,
        @Param("authorUserId") Long authorUserId,
        @Param("keyword") String keyword,
        @Param("hasMedia") Boolean hasMedia,
        Pageable pageable
    );

    @Query(value = "SELECT * FROM social_posts WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<SocialPost> lockByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"authorUser"})
    List<SocialPost> findAllWithAuthorByIdIn(Collection<Long> ids);

    @Query("SELECT p.id AS id, p.authorUser.id AS authorUserId FROM SocialPost p WHERE p.id = :id")
    Optional<SocialPostTargetProjection> findTargetInfoById(@Param("id") Long id);

    interface SocialPostTargetProjection {
        Long getId();
        Long getAuthorUserId();
    }

    @EntityGraph(attributePaths = {"authorUser"})
    Page<SocialPost> findByStatusOrderByCreatedAtDescIdDesc(SocialPostStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"authorUser"})
    @Query("""
        SELECT sp FROM SocialPost sp
        WHERE sp.status = :status
          AND sp.deletedAt IS NULL
          AND (:authorUserId IS NULL OR sp.authorUser.id = :authorUserId)
        ORDER BY sp.createdAt DESC, sp.id DESC
        """)
    Page<SocialPost> findLatestFeed(
        @Param("status") SocialPostStatus status,
        @Param("authorUserId") Long authorUserId,
        Pageable pageable
    );

    @Query(
        value = """
            SELECT sp.id
            FROM social_posts sp
            WHERE sp.status = 'PUBLISHED'
              AND sp.deleted_at IS NULL
              AND sp.created_at >= :cutoff
              AND (:authorUserId IS NULL OR sp.author_user_id = :authorUserId)
            ORDER BY
              (1.0 + (:wReaction * COALESCE(sp.reaction_count, 0))
                   + (:wComment * COALESCE(sp.comment_count, 0))
                   + (:wShare * COALESCE(sp.share_count, 0)))
              / POWER(GREATEST(0.0, TIMESTAMPDIFF(SECOND, sp.created_at, :now) / 3600.0) + 2.0, :alpha) DESC,
              sp.created_at DESC,
              sp.id DESC
            LIMIT :limit OFFSET :offset
            """,
        nativeQuery = true
    )
    List<Long> findRankedPostIds(
        @Param("cutoff") LocalDateTime cutoff,
        @Param("now") LocalDateTime now,
        @Param("authorUserId") Long authorUserId,
        @Param("wReaction") double wReaction,
        @Param("wComment") double wComment,
        @Param("wShare") double wShare,
        @Param("alpha") double alpha,
        @Param("limit") int limit,
        @Param("offset") long offset
    );

    @Query(
        value = """
            SELECT COUNT(*)
            FROM social_posts sp
            WHERE sp.status = 'PUBLISHED'
              AND sp.deleted_at IS NULL
              AND sp.created_at >= :cutoff
              AND (:authorUserId IS NULL OR sp.author_user_id = :authorUserId)
            """,
        nativeQuery = true
    )
    long countRankedPosts(
        @Param("cutoff") LocalDateTime cutoff,
        @Param("authorUserId") Long authorUserId
    );

    @EntityGraph(attributePaths = {"authorUser"})
    Page<SocialPost> findByAuthorUserIdAndStatusInOrderByCreatedAtDescIdDesc(
        Long authorUserId,
        Collection<SocialPostStatus> statuses,
        Pageable pageable
    );

    long countByAuthorUserIdAndStatusAndDeletedAtIsNull(Long authorUserId, SocialPostStatus status);
}
