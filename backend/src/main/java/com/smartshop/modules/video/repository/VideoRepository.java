package com.smartshop.modules.video.repository;

import com.smartshop.modules.video.entity.Video;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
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
        ORDER BY v.createdAt DESC, v.id DESC
        """)
    List<Video> findFeedFirstPage(Pageable pageable);

    @EntityGraph(attributePaths = {"user", "product", "product.store", "product.category"})
    @Query("""
        SELECT v FROM Video v
        WHERE v.createdAt < :cursorCreatedAt
           OR (v.createdAt = :cursorCreatedAt AND v.id < :cursorId)
        ORDER BY v.createdAt DESC, v.id DESC
        """)
    List<Video> findFeedAfterCursor(
        @Param("cursorCreatedAt") LocalDateTime cursorCreatedAt,
        @Param("cursorId") Long cursorId,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"user", "product", "product.store", "product.category"})
    Page<Video> findByUserIdOrderByCreatedAtDescIdDesc(Long userId, Pageable pageable);

    long countByUserId(Long userId);
}
