package com.smartshop.modules.media.repository;

import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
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
}
