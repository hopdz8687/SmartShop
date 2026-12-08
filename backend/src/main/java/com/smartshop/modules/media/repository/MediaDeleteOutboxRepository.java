package com.smartshop.modules.media.repository;

import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MediaDeleteOutboxRepository extends JpaRepository<MediaDeleteOutbox, Long> {

    Optional<MediaDeleteOutbox> findByMediaId(Long mediaId);

    boolean existsByMediaId(Long mediaId);

    @Query("""
        SELECT o.id FROM MediaDeleteOutbox o
        WHERE o.status = :status AND o.nextRetryAt <= :now
        ORDER BY o.nextRetryAt ASC, o.id ASC
        """)
    List<Long> findReadyIdsByStatus(
        @Param("status") MediaDeleteOutboxStatus status,
        @Param("now") LocalDateTime now,
        Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_delete_outbox
        SET status = 'DONE',
            last_error = NULL,
            updated_at = :now
        WHERE id = :id
          AND status = 'PENDING'
        """, nativeQuery = true)
    int markDoneIfPending(
        @Param("id") Long id,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_delete_outbox
        SET next_retry_at = :nextRetryAt,
            last_error = :lastError,
            updated_at = :now
        WHERE id = :id
          AND status = 'PENDING'
        """, nativeQuery = true)
    int recordFailureIfPending(
        @Param("id") Long id,
        @Param("nextRetryAt") LocalDateTime nextRetryAt,
        @Param("lastError") String lastError,
        @Param("now") LocalDateTime now
    );
    @Query("""
        SELECT o.id FROM MediaDeleteOutbox o
        WHERE o.status = 'PROCESSING'
          AND o.lockedUntil IS NOT NULL
          AND o.lockedUntil < :now
        ORDER BY o.lockedUntil ASC, o.id ASC
        """)
    List<Long> findExpiredProcessingIds(
        @Param("now") LocalDateTime now,
        Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_delete_outbox
        SET status = 'PROCESSING',
            claim_token = :claimToken,
            locked_until = :lockedUntil,
            locked_by = :lockedBy,
            updated_at = :now
        WHERE id = :id
          AND (
            (status = 'PENDING' AND next_retry_at <= :now)
            OR (status = 'PROCESSING' AND locked_until IS NOT NULL AND locked_until < :now)
          )
        """, nativeQuery = true)
    int claimForProcessing(
        @Param("id") Long id,
        @Param("claimToken") String claimToken,
        @Param("lockedUntil") LocalDateTime lockedUntil,
        @Param("lockedBy") String lockedBy,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_delete_outbox
        SET status = 'DONE',
            claim_token = NULL,
            locked_until = NULL,
            locked_by = NULL,
            last_error = NULL,
            updated_at = :now
        WHERE id = :id
          AND status = 'PROCESSING'
          AND claim_token = :claimToken
        """, nativeQuery = true)
    int markDoneIfClaimed(
        @Param("id") Long id,
        @Param("claimToken") String claimToken,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_delete_outbox
        SET status = 'PENDING',
            retry_count = :retryCount,
            next_retry_at = :nextRetryAt,
            claim_token = NULL,
            locked_until = NULL,
            locked_by = NULL,
            last_error = :lastError,
            updated_at = :now
        WHERE id = :id
          AND status = 'PROCESSING'
          AND claim_token = :claimToken
        """, nativeQuery = true)
    int releaseForRetryIfClaimed(
        @Param("id") Long id,
        @Param("claimToken") String claimToken,
        @Param("retryCount") int retryCount,
        @Param("nextRetryAt") LocalDateTime nextRetryAt,
        @Param("lastError") String lastError,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        DELETE FROM media_delete_outbox
        WHERE media_id = :mediaId
          AND status = 'PENDING'
        """, nativeQuery = true)
    int deletePendingByMediaId(@Param("mediaId") Long mediaId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_delete_outbox
        SET status = 'FAILED',
            retry_count = :retryCount,
            claim_token = NULL,
            locked_until = NULL,
            locked_by = NULL,
            last_error = :lastError,
            updated_at = :now
        WHERE id = :id
          AND status = 'PROCESSING'
          AND claim_token = :claimToken
        """, nativeQuery = true)
    int markFailedIfClaimed(
        @Param("id") Long id,
        @Param("claimToken") String claimToken,
        @Param("retryCount") int retryCount,
        @Param("lastError") String lastError,
        @Param("now") LocalDateTime now
    );

    @Query("""
        SELECT o.status AS status, COUNT(o) AS entryCount
        FROM MediaDeleteOutbox o
        GROUP BY o.status
        """)
    List<OutboxStatusCountProjection> aggregateCountsByStatus();

    @EntityGraph(attributePaths = {"media"})
    @Query(
        value = """
            SELECT o FROM MediaDeleteOutbox o
            WHERE (:status IS NULL OR o.status = :status)
              AND (:mediaId IS NULL OR o.media.id = :mediaId)
              AND (:outboxId IS NULL OR o.id = :outboxId)
            """,
        countQuery = """
            SELECT COUNT(o) FROM MediaDeleteOutbox o
            WHERE (:status IS NULL OR o.status = :status)
              AND (:mediaId IS NULL OR o.media.id = :mediaId)
              AND (:outboxId IS NULL OR o.id = :outboxId)
            """
    )
    Page<MediaDeleteOutbox> findForAdmin(
        @Param("status") MediaDeleteOutboxStatus status,
        @Param("mediaId") Long mediaId,
        @Param("outboxId") Long outboxId,
        Pageable pageable
    );

    @Query("SELECT o FROM MediaDeleteOutbox o JOIN FETCH o.media WHERE o.id = :id")
    Optional<MediaDeleteOutbox> findWithMediaById(@Param("id") Long id);

    @Query(value = "SELECT * FROM media_delete_outbox WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<MediaDeleteOutbox> lockByIdForUpdate(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
        UPDATE media_delete_outbox
        SET status = 'PENDING',
            retry_count = 0,
            next_retry_at = :now,
            claim_token = NULL,
            locked_until = NULL,
            locked_by = NULL,
            last_error = NULL,
            updated_at = :now
        WHERE id = :id
          AND status = 'FAILED'
        """, nativeQuery = true)
    int requeueFailedIfFailed(
        @Param("id") Long id,
        @Param("now") LocalDateTime now
    );

    interface OutboxStatusCountProjection {
        MediaDeleteOutboxStatus getStatus();
        long getEntryCount();
    }
}
