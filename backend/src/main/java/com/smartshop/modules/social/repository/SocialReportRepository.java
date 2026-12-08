package com.smartshop.modules.social.repository;

import com.smartshop.modules.social.entity.SocialReport;
import com.smartshop.modules.social.entity.SocialReportStatus;
import com.smartshop.modules.social.entity.SocialTargetType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SocialReportRepository extends JpaRepository<SocialReport, Long> {

    boolean existsByTargetTypeAndTargetIdAndReporterUserId(
        SocialTargetType targetType,
        Long targetId,
        Long reporterUserId
    );

    @Query(
        value = "SELECT id FROM social_reports WHERE target_type = :targetType AND target_id = :targetId AND reporter_user_id = :reporterUserId LIMIT 1 FOR UPDATE",
        nativeQuery = true
    )
    Optional<Long> lockExistingReportId(
        @Param("targetType") String targetType,
        @Param("targetId") Long targetId,
        @Param("reporterUserId") Long reporterUserId
    );

    @Query(value = "SELECT * FROM social_reports WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<SocialReport> lockByIdForUpdate(@Param("id") Long id);

    @Query("SELECT r.id AS id, r.targetType AS targetType, r.targetId AS targetId, r.status AS status FROM SocialReport r WHERE r.id = :id")
    Optional<SocialReportTargetProjection> findTargetInfoById(@Param("id") Long id);

    @EntityGraph(attributePaths = {"reporterUser", "handledByUser"})
    Page<SocialReport> findByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"reporterUser", "handledByUser"})
    Page<SocialReport> findByStatusOrderByCreatedAtDescIdDesc(SocialReportStatus status, Pageable pageable);

    long countByTargetTypeAndTargetIdAndStatus(
        SocialTargetType targetType,
        Long targetId,
        SocialReportStatus status
    );

    long countByTargetTypeAndTargetId(SocialTargetType targetType, Long targetId);

    @Query("""
        SELECT r.targetId, COUNT(r)
        FROM SocialReport r
        WHERE r.targetType = :targetType
          AND r.status = :status
          AND r.targetId IN :targetIds
        GROUP BY r.targetId
        """)
    List<Object[]> countByTargetTypeAndStatusAndTargetIdIn(
        @Param("targetType") SocialTargetType targetType,
        @Param("status") SocialReportStatus status,
        @Param("targetIds") Collection<Long> targetIds
    );

    interface SocialReportTargetProjection {
        Long getId();
        SocialTargetType getTargetType();
        Long getTargetId();
        SocialReportStatus getStatus();
    }
}
