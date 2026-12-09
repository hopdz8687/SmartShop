package com.smartshop.modules.video.repository;

import com.smartshop.modules.video.entity.Video;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

public interface VideoRepository extends JpaRepository<Video, Long> {

    @Query(value = "SELECT * FROM videos WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Video> lockByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"user", "product", "product.store", "product.category"})
    Optional<Video> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"user", "product", "product.store", "product.category"})
    @Query("""
        SELECT v FROM Video v
        ORDER BY
          CASE WHEN v.pinned = true AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN 1 ELSE 0 END DESC,
          CASE WHEN v.priorityLevel > 0 AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN v.priorityLevel ELSE 0 END DESC,
          v.createdAt DESC,
          v.id DESC
        """)
    List<Video> findFeedFirstPage(@Param("now") LocalDateTime now, Pageable pageable);

    default List<Video> findFeedFirstPage(Pageable pageable) {
        return findFeedFirstPage(LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")), pageable);
    }

    default List<Video> findFeedAfterCursor(LocalDateTime cursorCreatedAt, Long cursorId, Pageable pageable) {
        return findFeedAfterCursorV2(0, 0, cursorCreatedAt, cursorId, LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh")), pageable);
    }

    @EntityGraph(attributePaths = {"user", "product", "product.store", "product.category"})
    @Query("""
        SELECT v FROM Video v
        WHERE (
            (CASE WHEN v.pinned = true AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN 1 ELSE 0 END) < :cursorPinned
            OR (
                (CASE WHEN v.pinned = true AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN 1 ELSE 0 END) = :cursorPinned
                AND (CASE WHEN v.priorityLevel > 0 AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN v.priorityLevel ELSE 0 END) < :cursorPriority
            )
            OR (
                (CASE WHEN v.pinned = true AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN 1 ELSE 0 END) = :cursorPinned
                AND (CASE WHEN v.priorityLevel > 0 AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN v.priorityLevel ELSE 0 END) = :cursorPriority
                AND v.createdAt < :cursorCreatedAt
            )
            OR (
                (CASE WHEN v.pinned = true AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN 1 ELSE 0 END) = :cursorPinned
                AND (CASE WHEN v.priorityLevel > 0 AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN v.priorityLevel ELSE 0 END) = :cursorPriority
                AND v.createdAt = :cursorCreatedAt
                AND v.id < :cursorId
            )
        )
        ORDER BY
          CASE WHEN v.pinned = true AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN 1 ELSE 0 END DESC,
          CASE WHEN v.priorityLevel > 0 AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN v.priorityLevel ELSE 0 END DESC,
          v.createdAt DESC,
          v.id DESC
        """)
    List<Video> findFeedAfterCursorV2(
        @Param("cursorPinned") int cursorPinned,
        @Param("cursorPriority") int cursorPriority,
        @Param("cursorCreatedAt") LocalDateTime cursorCreatedAt,
        @Param("cursorId") Long cursorId,
        @Param("now") LocalDateTime now,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "product", "product.store", "product.category"})
    @Query("""
        SELECT v FROM Video v
        JOIN v.user u
        LEFT JOIN v.product p
        WHERE (:userId IS NULL OR u.id = :userId)
          AND (:productId IS NULL OR p.id = :productId)
          AND (:pinnedOnly IS NULL
               OR (:pinnedOnly = true AND (v.pinned = true OR v.priorityLevel > 0) AND (v.priorityUntil IS NULL OR v.priorityUntil > :now))
               OR (:pinnedOnly = false AND NOT ((v.pinned = true OR v.priorityLevel > 0) AND (v.priorityUntil IS NULL OR v.priorityUntil > :now))))
          AND (:keyword IS NULL
               OR LOWER(COALESCE(v.caption, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(u.fullName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(u.email, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(p.name, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
        """)
    Page<Video> findAllForAdmin(
        @Param("keyword") String keyword,
        @Param("userId") Long userId,
        @Param("productId") Long productId,
        @Param("pinnedOnly") Boolean pinnedOnly,
        @Param("now") LocalDateTime now,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "product", "product.store", "product.category"})
    @Query("""
        SELECT v FROM Video v
        JOIN v.user u
        LEFT JOIN v.product p
        WHERE (:userId IS NULL OR u.id = :userId)
          AND (:productId IS NULL OR p.id = :productId)
          AND (:pinnedOnly IS NULL
               OR (:pinnedOnly = true AND (v.pinned = true OR v.priorityLevel > 0) AND (v.priorityUntil IS NULL OR v.priorityUntil > :now))
               OR (:pinnedOnly = false AND NOT ((v.pinned = true OR v.priorityLevel > 0) AND (v.priorityUntil IS NULL OR v.priorityUntil > :now))))
          AND (:keyword IS NULL
               OR LOWER(COALESCE(v.caption, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(u.fullName, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(u.email, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(COALESCE(p.name, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY
          CASE WHEN v.pinned = true AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN 1 ELSE 0 END DESC,
          CASE WHEN v.priorityLevel > 0 AND (v.priorityUntil IS NULL OR v.priorityUntil > :now) THEN v.priorityLevel ELSE 0 END DESC,
          v.createdAt DESC,
          v.id DESC
        """)
    Page<Video> findAllForAdminOrderByPriority(
        @Param("keyword") String keyword,
        @Param("userId") Long userId,
        @Param("productId") Long productId,
        @Param("pinnedOnly") Boolean pinnedOnly,
        @Param("now") LocalDateTime now,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "product", "product.store", "product.category"})
    Page<Video> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    long countByUserId(Long userId);
}
