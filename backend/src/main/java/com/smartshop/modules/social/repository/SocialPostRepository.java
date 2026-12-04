package com.smartshop.modules.social.repository;

import com.smartshop.modules.social.entity.SocialPost;
import com.smartshop.modules.social.entity.SocialPostStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SocialPostRepository extends JpaRepository<SocialPost, Long> {

    @EntityGraph(attributePaths = {"authorUser"})
    Optional<SocialPost> findByIdAndStatus(Long id, SocialPostStatus status);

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
    Page<SocialPost> findByAuthorUserIdAndStatusInOrderByCreatedAtDescIdDesc(
        Long authorUserId,
        Collection<SocialPostStatus> statuses,
        Pageable pageable
    );
}
