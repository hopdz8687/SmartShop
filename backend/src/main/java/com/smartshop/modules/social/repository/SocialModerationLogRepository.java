package com.smartshop.modules.social.repository;

import com.smartshop.modules.social.entity.SocialModerationLog;
import com.smartshop.modules.social.entity.SocialTargetType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SocialModerationLogRepository extends JpaRepository<SocialModerationLog, Long> {

    @Query("""
        SELECT l FROM SocialModerationLog l
        WHERE (:targetType IS NULL OR l.targetType = :targetType)
          AND (:targetId IS NULL OR l.targetId = :targetId)
          AND (:actorUserId IS NULL OR l.actorUser.id = :actorUserId)
        ORDER BY l.createdAt DESC, l.id DESC
        """)
    Page<SocialModerationLog> findFiltered(
        @Param("targetType") SocialTargetType targetType,
        @Param("targetId") Long targetId,
        @Param("actorUserId") Long actorUserId,
        Pageable pageable
    );
}
