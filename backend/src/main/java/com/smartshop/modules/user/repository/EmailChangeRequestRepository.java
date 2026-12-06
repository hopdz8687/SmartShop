package com.smartshop.modules.user.repository;

import com.smartshop.modules.user.entity.EmailChangeRequest;
import com.smartshop.modules.user.entity.EmailChangeStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface EmailChangeRequestRepository extends JpaRepository<EmailChangeRequest, Long> {

    Optional<EmailChangeRequest> findByTokenHash(String tokenHash);

    @Query("SELECT r.user.id FROM EmailChangeRequest r WHERE r.tokenHash = :tokenHash")
    Optional<Long> findUserIdByTokenHash(@Param("tokenHash") String tokenHash);

    @Query(value = "SELECT * FROM email_change_requests WHERE token_hash = :tokenHash FOR UPDATE", nativeQuery = true)
    Optional<EmailChangeRequest> lockByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    Optional<EmailChangeRequest> findTopByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    Optional<EmailChangeRequest> findTopByUserIdAndStatusOrderByCreatedAtDescIdDesc(
        Long userId,
        EmailChangeStatus status
    );

    long countByUserIdAndCreatedAtAfter(Long userId, LocalDateTime since);

    long countByNewEmailAndCreatedAtAfter(String newEmail, LocalDateTime since);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE EmailChangeRequest r
        SET r.status = com.smartshop.modules.user.entity.EmailChangeStatus.CANCELLED,
            r.cancelledAt = :now,
            r.updatedAt = :now
        WHERE r.user.id = :userId
          AND r.status = com.smartshop.modules.user.entity.EmailChangeStatus.PENDING
        """)
    int cancelAllPendingByUserId(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE EmailChangeRequest r
        SET r.status = com.smartshop.modules.user.entity.EmailChangeStatus.FAILED,
            r.updatedAt = :now
        WHERE r.id = :requestId
          AND r.status = com.smartshop.modules.user.entity.EmailChangeStatus.PENDING
        """)
    int markRequestFailedIfPending(@Param("requestId") Long requestId, @Param("now") LocalDateTime now);
}
