package com.smartshop.modules.video.repository;

import com.smartshop.modules.video.entity.VideoModerationAction;
import com.smartshop.modules.video.entity.VideoModerationLog;
import com.smartshop.modules.video.entity.VideoModerationTargetType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VideoModerationLogRepository extends JpaRepository<VideoModerationLog, Long> {

    @Query("""
        SELECT l FROM VideoModerationLog l
        WHERE (:targetType IS NULL OR l.targetType = :targetType)
          AND (:targetId IS NULL OR l.targetId = :targetId)
          AND (:actorUserId IS NULL OR l.actorUser.id = :actorUserId)
          AND (:action IS NULL OR l.action = :action)
        ORDER BY l.createdAt DESC, l.id DESC
        """)
    Page<VideoModerationLog> findFiltered(
        @Param("targetType") VideoModerationTargetType targetType,
        @Param("targetId") Long targetId,
        @Param("actorUserId") Long actorUserId,
        @Param("action") VideoModerationAction action,
        Pageable pageable
    );
}
